package com.mediarenamer.rename;

import static com.mediarenamer.app.I18n.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.nio.file.ExtendedOpenOption;

/** "Replace": the existing file is only discarded once the new one is in its place. */
class ReplacementTest {

    @TempDir
    Path dir;

    private Path source;
    private Path existing;

    @BeforeEach
    void files() throws IOException {
        source = Files.writeString(dir.resolve("old.mkv"), "new video");
        existing = Files.writeString(dir.resolve("Movie.mkv"), "existing");
        RenameEngine.replacedBin = f -> {
            Files.delete(f.toPath());
            return true;
        };
    }

    @AfterEach
    void restoreLinks() {
        RenameAction.linker = Files::createSymbolicLink;
        RenameEngine.replacedBin = RecycleBin::move;
    }

    private RenameEngine.Result replace(RenameAction action) {
        return RenameEngine.execute(List.of(new RenameEngine.Entry(source.toFile(), null, existing.toFile(), null)), action,
                ConflictAction.OVERRIDE, null);
    }

    private List<String> names() throws IOException {
        try (var files = Files.list(dir)) {
            return files.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    private void assertNothingChanged() throws IOException {
        assertEquals(List.of("Movie.mkv", "old.mkv"), names());
        assertEquals("existing", Files.readString(existing));
        assertEquals("new video", Files.readString(source));
    }

    @Test
    void replacesAndLeavesNothingBehind() throws IOException {
        assertEquals(Set.of(source.toFile()), replace(RenameAction.MOVE).renamed().keySet());

        assertEquals(List.of("Movie.mkv"), names());
        assertEquals("new video", Files.readString(existing));
    }

    @Test
    void existingFileComesBackWhenTheSourceIsInUse() throws IOException {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"), "Windows only");
        for (RenameAction action : List.of(RenameAction.MOVE, RenameAction.KEEPLINK)) {
            RenameAction.linker = (link, target) -> Files.writeString(link, "link");
            try (FileChannel lock = FileChannel.open(source, StandardOpenOption.READ, ExtendedOpenOption.NOSHARE_DELETE)) {
                assertEquals(Set.of(source.toFile()), replace(action).failed().keySet());
            }
            assertNothingChanged();
        }
    }

    @Test
    void existingFileComesBackWhenTheLinkFails() throws IOException {
        for (RenameAction action : List.of(RenameAction.KEEPLINK, RenameAction.SYMLINK)) {
            RenameAction.linker = (link, target) -> {
                // the check passes, the real link does not
                if (!link.getFileName().toString().startsWith(".mediarenamer-")) {
                    throw new AccessDeniedException(link.toString(), null, "no privilege");
                }
                Files.writeString(link, "link");
            };
            assertEquals(Set.of(source.toFile()), replace(action).failed().keySet());
            assertNothingChanged();
        }
    }

    @Test
    void existingFileInUseStopsTheReplacement() throws IOException {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"), "Windows only");
        try (FileChannel lock = FileChannel.open(existing, StandardOpenOption.READ, ExtendedOpenOption.NOSHARE_DELETE)) {
            assertEquals(Set.of(source.toFile()), replace(RenameAction.MOVE).failed().keySet());
        }
        assertNothingChanged();
    }

    @Test
    void asideNameIsFreeAndKeepsTheExtension() throws IOException {
        Files.writeString(dir.resolve("Movie.old.mkv"), "something else");

        Replacement replaced = Replacement.setAside(existing.toFile());

        assertEquals(List.of("Movie.old (1).mkv", "Movie.old.mkv", "old.mkv"), names());
        assertEquals("something else", Files.readString(dir.resolve("Movie.old.mkv")));
        replaced.restore();
        assertEquals(List.of("Movie.mkv", "Movie.old.mkv", "old.mkv"), names());
        assertEquals("existing", Files.readString(existing));
    }

    /** Windows cannot send a path of 260 characters to the recycle bin: the other name must not go over the limit. */
    @Test
    void asideNameFitsWhereTheOriginalFits() throws IOException {
        Path folder = dir.toRealPath(LinkOption.NOFOLLOW_LINKS);
        while (folder.toString().length() < 150) {
            folder = Files.createDirectory(folder.resolve("subfolder"));
        }
        for (int length : List.of(254, 255, 256, 259)) {
            String name = "x".repeat(length - folder.toString().length() - 5) + ".mkv";
            Path file = Files.writeString(folder.resolve(name), "existing");
            assertEquals(length, file.toString().length());

            Replacement first = Replacement.setAside(file.toFile());
            Files.writeString(file, "another");
            Replacement second = Replacement.setAside(file.toFile());

            try (var files = Files.list(folder)) {
                List<Path> aside = files.toList();
                assertEquals(2, aside.size());
                for (Path p : aside) {
                    assertTrue(p.toString().length() <= 259, p + " has " + p.toString().length());
                    assertTrue(p.toString().endsWith(".mkv"));
                }
            }
            first.restore();
            assertEquals("existing", Files.readString(file));
            Files.delete(file);
            second.restore();
            Files.delete(file);
        }
    }

    @Test
    void folderIsNeverReplaced() throws IOException {
        Path folder = Files.createDirectory(dir.resolve("Dark.mkv"));
        Path inside = Files.writeString(folder.resolve("Dark.mkv"), "the only copy");
        RenameAction.linker = (link, target) -> Files.writeString(link, "link");
        for (RenameAction action : RenameAction.values()) {
            RenameEngine.Result result = RenameEngine.execute(
                    List.of(new RenameEngine.Entry(inside.toFile(), null, folder.toFile(), null)), action, ConflictAction.OVERRIDE, null);

            assertEquals(tr("log.targetExists", folder.toFile()), result.failed().get(inside.toFile()), action.name());
            assertEquals("the only copy", Files.readString(inside));
        }
    }

    @Test
    void replacedFileIsDiscardedWhenTheNewOneIsThereWithoutItsLink() throws IOException {
        RenameAction.linker = (link, target) -> {
            Files.writeString(link, "link");
            if (link.equals(source)) {
                throw new AccessDeniedException(link.toString(), null, "no privilege");
            }
        };

        assertEquals(Set.of(source.toFile()), replace(RenameAction.KEEPLINK).failed().keySet());

        assertEquals("new video", Files.readString(existing));
        assertEquals(List.of("Movie.mkv", "old.mkv"), names());
    }

    @Test
    void restoringNeverReplacesAnotherFileAndSaysWhereItIs() throws IOException {
        Replacement replaced = Replacement.setAside(existing.toFile());
        Files.writeString(existing, "appeared meanwhile");

        String problem = replaced.restore();

        assertEquals(tr("log.replacedKept", dir.toRealPath(LinkOption.NOFOLLOW_LINKS).resolve("Movie.old.mkv")), problem);
        assertEquals("appeared meanwhile", Files.readString(existing));
        assertEquals("existing", Files.readString(dir.resolve("Movie.old.mkv")));
    }

    @Test
    void existingFileThatCannotBeDiscardedIsKept() throws IOException {
        Replacement replaced = Replacement.setAside(existing.toFile());

        assertEquals(null, replaced.discard(f -> {
            throw new AccessDeniedException(f.toString());
        }), "it has a recycle bin: nothing to ask");

        assertTrue(Files.exists(dir.resolve("Movie.old.mkv")));
    }

    @Test
    void withoutRecycleBinTheReplacedFileIsKeptUntilTheUserSaysSo() throws IOException {
        RenameEngine.replacedBin = f -> false;

        RenameEngine.Result result = replace(RenameAction.MOVE);

        File kept = dir.toRealPath(LinkOption.NOFOLLOW_LINKS).resolve("Movie.old.mkv").toFile();
        assertEquals(Set.of(source.toFile()), result.renamed().keySet());
        assertEquals(List.of(kept), result.withoutTrash().stream().map(RenameEngine.KeptFile::file).toList());
        assertEquals("new video", Files.readString(existing));
        assertEquals("existing", Files.readString(kept.toPath()));

        RenameEngine.deleteReplaced(result.withoutTrash());
        assertEquals(List.of("Movie.mkv"), names());
    }

    /** The place of a kept file is taken: a later file of the run that goes there would be deleted by the user's yes. */
    @Test
    void aYesNeverDeletesAFileOfTheSameRun() throws IOException {
        RenameEngine.replacedBin = f -> false;
        Path other = Files.writeString(dir.resolve("other.mkv"), "another new video");

        RenameEngine.Result result = RenameEngine.execute(
                List.of(new RenameEngine.Entry(source.toFile(), null, existing.toFile(), null),
                        new RenameEngine.Entry(other.toFile(), null, dir.resolve("Movie.old.mkv").toFile(), null)),
                RenameAction.MOVE, ConflictAction.OVERRIDE, null);
        assertEquals(Set.of(other.toFile()), result.failed().keySet());

        RenameEngine.deleteReplaced(result.withoutTrash());
        assertEquals("new video", Files.readString(existing));
        assertEquals("another new video", Files.readString(other));
        assertEquals(List.of("Movie.mkv", "other.mkv"), names());
    }

    /** The kept file is known by its long path: its place is also taken for the short names of Windows. */
    @Test
    void aYesNeverDeletesAFileOfTheSameRunWithShortNames() throws Exception {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"), "Windows only");
        Process cmd = new ProcessBuilder("cmd", "/c", "for %I in (.) do @echo %~sfI").directory(dir.toFile()).start();
        Path folder = Path.of(new String(cmd.getInputStream().readAllBytes()).trim());
        assumeTrue(!folder.getFileName().equals(dir.getFileName()), "the drive has no short names");
        RenameEngine.replacedBin = f -> false;
        Files.writeString(dir.resolve("other.mkv"), "another new video");
        File other = folder.resolve("other.mkv").toFile();

        RenameEngine.Result result = RenameEngine.execute(
                List.of(new RenameEngine.Entry(folder.resolve("old.mkv").toFile(), null, folder.resolve("Movie.mkv").toFile(), null),
                        new RenameEngine.Entry(other, null, folder.resolve("Movie.old.mkv").toFile(), null)),
                RenameAction.MOVE, ConflictAction.OVERRIDE, null);

        assertEquals(Set.of(other), result.failed().keySet());
        assertEquals(List.of("Movie.mkv", "Movie.old.mkv", "other.mkv"), names());
    }

    @Test
    void aKeptFileThatChangedIsNotDeleted() throws IOException {
        RenameEngine.replacedBin = f -> false;
        RenameEngine.Result result = replace(RenameAction.MOVE);
        Path kept = dir.resolve("Movie.old.mkv");
        Files.writeString(kept, "something else, written while the question was open");

        assertEquals(1, RenameEngine.deleteReplaced(result.withoutTrash()).size());

        assertTrue(Files.exists(kept));
    }

    @Test
    void replacedFileOfANetworkFolderIsKept() throws IOException {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"), "Windows only");
        String path = dir.toAbsolutePath().toString();
        assumeTrue(path.charAt(1) == ':', "the temp folder has no drive letter");
        File share = new File("\\\\localhost\\" + path.charAt(0) + "$" + path.substring(2));
        assumeTrue(share.isDirectory(), "the administrative share is not reachable");
        RenameEngine.replacedBin = RecycleBin::move;

        RenameEngine.Result result = RenameEngine.execute(List.of(new RenameEngine.Entry(new File(share, "old.mkv"), null,
                new File(share, "Movie.mkv"), null)), RenameAction.MOVE, ConflictAction.OVERRIDE, null);

        assertEquals(1, result.withoutTrash().size());
        assertEquals(List.of("Movie.mkv", "Movie.old.mkv"), names());
        assertEquals("existing", Files.readString(dir.resolve("Movie.old.mkv")));
    }
}
