package com.mediarenamer.rename;

import static com.mediarenamer.app.I18n.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Keep link and Symbolic link where the system does not allow creating links, or where creating one fails halfway. */
class LinkActionsTest {

    @TempDir
    Path dir;

    /** Stands for a link: a file with the path it points to. */
    private static void fakeLink(Path link, Path target) throws IOException {
        Files.writeString(link, "-> " + target);
    }

    private static void denied(Path link, Path target) throws IOException {
        throw new AccessDeniedException(link.toString(), null, "no privilege");
    }

    private List<String> names() throws IOException {
        try (var files = Files.list(dir)) {
            return files.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    @AfterEach
    void restoreLinks() {
        RenameAction.linker = Files::createSymbolicLink;
    }

    @Test
    void keepLinkMovesAndLeavesTheLink() throws IOException {
        Path source = Files.writeString(dir.resolve("old.mkv"), "video");
        Path target = dir.resolve("new.mkv");

        RenameAction.moveAndLink(source, target, LinkActionsTest::fakeLink);

        assertEquals("video", Files.readString(target));
        assertEquals("-> " + target.toAbsolutePath(), Files.readString(source));
        assertEquals(List.of("new.mkv", "old.mkv"), names(), "no leftovers");
    }

    @Test
    void keepLinkMovesNothingWhenLinksAreDenied() throws IOException {
        Path source = Files.writeString(dir.resolve("old.mkv"), "video");

        IOException ex = assertThrows(IOException.class,
                () -> RenameAction.moveAndLink(source, dir.resolve("folder/new.mkv"), LinkActionsTest::denied));

        assertEquals(tr("log.linkDenied", "no privilege"), ex.getMessage());
        assertEquals("video", Files.readString(source));
        assertEquals(List.of("old.mkv"), names());
    }

    @Test
    void keepLinkMovesTheFileBackWhenTheLinkFailsAfterMoving() throws IOException {
        Path source = Files.writeString(dir.resolve("old.mkv"), "video");

        assertThrows(AccessDeniedException.class, () -> RenameAction.moveAndLink(source, dir.resolve("new.mkv"), (link, target) -> {
            if (link.equals(source)) {
                denied(link, target);
            }
            fakeLink(link, target);
        }));

        assertEquals("video", Files.readString(source));
        assertEquals(List.of("old.mkv"), names());
    }

    @Test
    void movingBackNeverReplacesAFileThatAppearedAtTheSource() throws IOException {
        Path source = Files.writeString(dir.resolve("old.mkv"), "video");
        Path target = dir.resolve("new.mkv");

        RenameAction.MovedWithoutLinkException ex = assertThrows(RenameAction.MovedWithoutLinkException.class,
                () -> RenameAction.moveAndLink(source, target, (link, t) -> {
            if (link.equals(source)) {
                Files.writeString(source, "another file");
                denied(link, t);
            }
            fakeLink(link, t);
        }));

        assertEquals(tr("log.movedWithoutLink", target, "no privilege"), ex.getMessage(), "says where the file is");
        assertEquals("another file", Files.readString(source));
        assertEquals("video", Files.readString(target));
    }

    /** Where the case is ignored the old name still reaches the file: there is no room for a link, nor need of one. */
    @Test
    void keepLinkThatOnlyChangesTheCaseJustRenames() throws IOException {
        Path source = Files.writeString(dir.resolve("dark.mkv"), "video");
        Path target = dir.resolve("Dark.mkv");
        assumeTrue(Files.exists(target), "the file system tells the case apart");

        RenameAction.moveAndLink(source, target, LinkActionsTest::fakeLink);

        assertEquals(List.of("Dark.mkv"), names());
        assertEquals("video", Files.readString(target));
    }

    /** Two different files whose names differ only in case, as in WSL folders and Linux disks. */
    @Test
    void failedCaseOnlyRenameGoesBackToItsName() throws Exception {
        if (System.getProperty("os.name").startsWith("Windows")) {
            Process p = new ProcessBuilder("fsutil", "file", "setCaseSensitiveInfo", dir.toString(), "enable")
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            assumeTrue(p.waitFor(20, TimeUnit.SECONDS) && p.exitValue() == 0, "case sensitive folders not available");
        }
        Path source = Files.writeString(dir.resolve("dark.mkv"), "one");
        Files.writeString(dir.resolve("Dark.mkv"), "two");
        assumeTrue(names().size() == 2, "the file system ignores the case");

        assertThrows(IOException.class, () -> RenameAction.MOVE.rename(source.toFile(), dir.resolve("Dark.mkv").toFile()));

        assertEquals(List.of("Dark.mkv", "dark.mkv"), names());
        assertEquals("one", Files.readString(source));
    }

    /** The same file under another path (a mapped drive and its network path, a link to it) is never replaced by itself. */
    @Test
    void fileIsNeverReplacedByItselfUnderAnotherPath() throws IOException {
        Path file = Files.writeString(dir.resolve("same.mkv"), "video");
        File alias = new File(dir.toFile(), "." + File.separator + "same.mkv");
        for (RenameAction action : List.of(RenameAction.MOVE, RenameAction.COPY, RenameAction.KEEPLINK, RenameAction.SYMLINK)) {
            for (ConflictAction conflict : List.of(ConflictAction.OVERRIDE, ConflictAction.INDEX)) {
                RenameEngine.Result result = RenameEngine.execute(
                        List.of(new RenameEngine.Entry(alias, null, file.toFile(), null)), action, conflict, null);

                assertEquals(List.of(alias), result.skipped(), action + " " + conflict);
                assertEquals(List.of("same.mkv"), names());
                assertEquals("video", Files.readString(file));
            }
        }
    }

    @Test
    void missingSourceNeverRemovesTheExistingTarget() throws IOException {
        Path existing = Files.writeString(dir.resolve("new.mkv"), "existing");
        File missing = dir.resolve("gone.mkv").toFile();

        RenameEngine.Result result = replace(missing, existing.toFile(), RenameAction.MOVE);

        assertEquals(Set.of(missing), result.failed().keySet());
        assertEquals("existing", Files.readString(existing));
    }

    private RenameEngine.Result replace(File source, File existing, RenameAction action) {
        return RenameEngine.execute(List.of(new RenameEngine.Entry(source, null, existing, null)), action, ConflictAction.OVERRIDE, null);
    }

    @Test
    void deniedLinkLeavesEverythingInPlace() throws IOException {
        RenameAction.linker = LinkActionsTest::denied;
        Path source = Files.writeString(dir.resolve("old.mkv"), "video");
        for (RenameAction action : List.of(RenameAction.KEEPLINK, RenameAction.SYMLINK)) {
            RenameEngine.Result result = replace(source.toFile(), dir.resolve("new.mkv").toFile(), action);

            assertEquals(Set.of(source.toFile()), result.failed().keySet());
            assertEquals(List.of("old.mkv"), names(), action.name());
        }
    }

    @Test
    void deniedLinkNeverTrashesTheFileItWouldReplace() throws IOException {
        RenameAction.linker = LinkActionsTest::denied;
        Path source = Files.writeString(dir.resolve("old.mkv"), "video");
        Path existing = Files.writeString(dir.resolve("new.mkv"), "existing");
        for (RenameAction action : List.of(RenameAction.KEEPLINK, RenameAction.SYMLINK)) {
            RenameEngine.Result result = replace(source.toFile(), existing.toFile(), action);

            assertEquals(Set.of(source.toFile()), result.failed().keySet());
            assertTrue(Files.exists(existing), action.name());
            assertEquals("existing", Files.readString(existing));
            assertEquals("video", Files.readString(source));
        }
        assertFalse(names().stream().anyMatch(n -> n.startsWith(".")), "no leftovers");
    }

    @Test
    void fileMovedWithoutItsLinkFailsButCanBeReverted() throws IOException {
        Path source = Files.writeString(dir.resolve("old.mkv"), "video");
        Path target = dir.resolve("new.mkv");
        RenameAction.linker = (link, t) -> {
            if (link.equals(source)) {
                Files.writeString(source, "another file");
                denied(link, t);
            }
            fakeLink(link, t);
        };

        RenameEngine.Result result = replace(source.toFile(), target.toFile(), RenameAction.KEEPLINK);

        assertEquals(Set.of(source.toFile()), result.failed().keySet());
        List<History.Element> recorded = History.get().entries().stream().map(History.Entry::element)
                .filter(e -> e.target().equals(target.toFile())).toList();
        assertEquals(1, recorded.size());

        Files.delete(source);
        assertEquals(recorded, RenameEngine.revert(recorded).reverted());
        assertEquals("video", Files.readString(source));
        assertFalse(Files.exists(target));
    }

    @Test
    void caseOnlyKeepLinkGoesBack() throws IOException {
        Path source = Files.writeString(dir.resolve("dark.mkv"), "video");
        assumeTrue(Files.exists(dir.resolve("Dark.mkv")), "the file system tells the case apart");
        replace(source.toFile(), dir.resolve("Dark.mkv").toFile(), RenameAction.KEEPLINK);
        assertEquals(List.of("Dark.mkv"), names());

        List<History.Element> recorded = History.get().entries().stream().map(History.Entry::element)
                .filter(e -> e.dir().equals(dir.toString())).toList();
        assertEquals(recorded, RenameEngine.revert(recorded).reverted());

        assertEquals(List.of("dark.mkv"), names());
    }
}
