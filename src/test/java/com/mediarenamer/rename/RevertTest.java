package com.mediarenamer.rename;

import static com.mediarenamer.app.I18n.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.nio.file.ExtendedOpenOption;

class RevertTest {

    private static final String CONTENT = "video data";

    @TempDir
    Path dir;

    private final List<File> trashed = new ArrayList<>();

    /** A recycle bin that takes everything. */
    private final RenameEngine.Bin bin = f -> {
        trashed.add(f);
        return f.delete();
    };

    private Path write(String name) throws IOException {
        return Files.writeString(dir.resolve(name), CONTENT);
    }

    private History.Element element(String from, String to, RenameAction action) {
        return new History.Element(dir.toString(), from, to, action, -1, -1);
    }

    /** History entry of a copy, with the size and time the copy has now. */
    private History.Element copyElement(String from, String to) {
        File target = dir.resolve(to).toFile();
        return new History.Element(dir.toString(), from, to, RenameAction.COPY, target.length(), target.lastModified());
    }

    private void assumeSymlinks() {
        Path probe = dir.resolve("probe");
        boolean supported;
        try {
            Files.createSymbolicLink(probe, dir.resolve("nowhere"));
            Files.delete(probe);
            supported = true;
        } catch (IOException | UnsupportedOperationException e) {
            supported = false;
        }
        assumeTrue(supported, "symbolic links not allowed here");
    }

    private static void assumeWindows() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"), "Windows only");
    }

    private static boolean present(Path p) {
        return Files.exists(p, LinkOption.NOFOLLOW_LINKS);
    }

    private static void assertFailed(RenameEngine.RevertResult result, History.Element e, String reason) {
        assertEquals(Set.of(e), result.failed().keySet());
        assertEquals(reason, result.failed().get(e));
        assertEquals(List.of(), result.reverted());
        assertEquals(List.of(), result.withoutTrash());
    }

    @Test
    void moveGoesBack() throws IOException {
        write("new.mkv");
        History.Element e = element("old.mkv", "new.mkv", RenameAction.MOVE);

        RenameEngine.RevertResult result = RenameEngine.revert(List.of(e), bin);

        assertEquals(List.of(e), result.reverted());
        assertEquals(CONTENT, Files.readString(dir.resolve("old.mkv")));
        assertFalse(present(dir.resolve("new.mkv")));
    }

    @Test
    void entryWithoutActionGoesBackLikeMove() throws IOException {
        write("new.mkv");
        History.Element e = new History.Element(dir.toString(), "old.mkv", "new.mkv");

        RenameEngine.RevertResult result = RenameEngine.revert(List.of(e), bin);

        assertEquals(List.of(e), result.reverted());
        assertEquals(CONTENT, Files.readString(dir.resolve("old.mkv")));
        assertFalse(present(dir.resolve("new.mkv")));
    }

    @Test
    void entryWithoutActionNeverDeletes() throws IOException {
        write("old.mkv");
        write("new.mkv");
        History.Element e = new History.Element(dir.toString(), "old.mkv", "new.mkv");

        assertFailed(RenameEngine.revert(List.of(e), bin), e, tr("log.originalExists", dir.resolve("old.mkv").toFile()));

        assertTrue(present(dir.resolve("old.mkv")));
        assertTrue(present(dir.resolve("new.mkv")));
        assertEquals(List.of(), trashed);
    }

    @Test
    void copyGoesToTrash() throws IOException {
        write("old.mkv");
        write("copy.mkv");
        History.Element e = copyElement("old.mkv", "copy.mkv");

        RenameEngine.RevertResult result = RenameEngine.revert(List.of(e), bin);

        assertEquals(List.of(e), result.reverted());
        assertEquals(List.of(dir.resolve("copy.mkv").toFile()), trashed);
        assertEquals(CONTENT, Files.readString(dir.resolve("old.mkv")));
    }

    @Test
    void copyKeptWhenOriginalIsGone() throws IOException {
        write("copy.mkv");
        History.Element e = copyElement("old.mkv", "copy.mkv");

        assertFailed(RenameEngine.revert(List.of(e), bin), e, tr("history.revert.originalMissing"));

        assertEquals(List.of(), trashed);
        assertTrue(present(dir.resolve("copy.mkv")));
    }

    @Test
    void copyKeptWhenChanged() throws IOException {
        write("old.mkv");
        Path copy = write("copy.mkv");
        History.Element e = copyElement("old.mkv", "copy.mkv");
        Files.writeString(copy, "x", StandardOpenOption.APPEND);

        assertFailed(RenameEngine.revert(List.of(e), bin), e, tr("history.revert.copyChanged"));

        assertEquals(List.of(), trashed);
        assertTrue(present(copy));
    }

    @Test
    void copyKeptWhenSizeWasNotRecorded() throws IOException {
        write("old.mkv");
        Path copy = write("copy.mkv");
        History.Element e = element("old.mkv", "copy.mkv", RenameAction.COPY);

        assertFailed(RenameEngine.revert(List.of(e), bin), e, tr("history.revert.copyChanged"));

        assertEquals(List.of(), trashed);
        assertTrue(present(copy));
    }

    @Test
    void copyKeptWhenOriginalIsTheCopyItself() throws IOException {
        write("copy.mkv");
        History.Element e = copyElement("copy.mkv", "copy.mkv");

        assertFailed(RenameEngine.revert(List.of(e), bin), e, tr("history.revert.originalMissing"));

        assertEquals(List.of(), trashed);
    }

    @Test
    void copyKeptWhenOriginalIsAHardLinkToIt() throws IOException {
        Path copy = write("copy.mkv");
        Files.createLink(dir.resolve("old.mkv"), copy);
        History.Element e = copyElement("old.mkv", "copy.mkv");

        assertFailed(RenameEngine.revert(List.of(e), bin), e, tr("history.revert.originalMissing"));

        assertEquals(List.of(), trashed);
    }

    @Test
    void copyKeptWhenOriginalIsALinkToIt() throws IOException {
        assumeSymlinks();
        Path copy = write("copy.mkv");
        Files.createSymbolicLink(dir.resolve("old.mkv"), copy);
        History.Element e = copyElement("old.mkv", "copy.mkv");

        assertFailed(RenameEngine.revert(List.of(e), bin), e, tr("history.revert.originalMissing"));

        assertEquals(List.of(), trashed);
        assertEquals(CONTENT, Files.readString(copy));
    }

    @Test
    void copyWithoutTrashIsNotDeleted() throws IOException {
        write("old.mkv");
        Path copy = write("copy.mkv");
        History.Element e = copyElement("old.mkv", "copy.mkv");

        RenameEngine.RevertResult result = RenameEngine.revert(List.of(e), f -> false);

        assertEquals(List.of(e), result.withoutTrash());
        assertEquals(List.of(), result.reverted());
        assertTrue(result.failed().isEmpty());
        assertTrue(present(copy));

        RenameEngine.RevertResult deleted = RenameEngine.deleteCopies(result.withoutTrash());

        assertEquals(List.of(e), deleted.reverted());
        assertFalse(present(copy));
        assertTrue(present(dir.resolve("old.mkv")));
    }

    @Test
    void deleteCopiesChecksAgain() throws IOException {
        write("old.mkv");
        Path copy = write("copy.mkv");
        History.Element e = copyElement("old.mkv", "copy.mkv");
        RenameEngine.RevertResult result = RenameEngine.revert(List.of(e), f -> false);
        Files.writeString(copy, "x", StandardOpenOption.APPEND);

        assertFailed(RenameEngine.deleteCopies(result.withoutTrash()), e, tr("history.revert.copyChanged"));

        assertTrue(present(copy));
    }

    @Test
    void deleteCopiesOnlyDeletesCopies() throws IOException {
        write("old.mkv");
        Path target = write("new.mkv");
        File f = target.toFile();
        History.Element e = new History.Element(dir.toString(), "old.mkv", "new.mkv", RenameAction.MOVE, f.length(), f.lastModified());

        assertFailed(RenameEngine.deleteCopies(List.of(e)), e, tr("history.revert.copyChanged"));

        assertTrue(present(target));
    }

    @Test
    void keepLinkGoesBack() throws IOException {
        assumeSymlinks();
        Path source = write("old.mkv");
        Path target = dir.resolve("new.mkv");
        RenameAction.KEEPLINK.rename(source.toFile(), target.toFile());
        History.Element e = element("old.mkv", "new.mkv", RenameAction.KEEPLINK);

        RenameEngine.RevertResult result = RenameEngine.revert(List.of(e), bin);

        assertEquals(List.of(e), result.reverted());
        assertFalse(Files.isSymbolicLink(source));
        assertEquals(CONTENT, Files.readString(source));
        assertFalse(present(target));
    }

    @Test
    void keepLinkWithoutTheLinkGoesBack() throws IOException {
        write("new.mkv");
        History.Element e = element("old.mkv", "new.mkv", RenameAction.KEEPLINK);

        RenameEngine.RevertResult result = RenameEngine.revert(List.of(e), bin);

        assertEquals(List.of(e), result.reverted());
        assertEquals(CONTENT, Files.readString(dir.resolve("old.mkv")));
    }

    @Test
    void keepLinkWithRealFileAtSourceIsKept() throws IOException {
        Path source = Files.writeString(dir.resolve("old.mkv"), "another file");
        write("new.mkv");
        History.Element e = element("old.mkv", "new.mkv", RenameAction.KEEPLINK);

        assertFailed(RenameEngine.revert(List.of(e), bin), e, tr("log.originalExists", dir.resolve("old.mkv").toFile()));

        assertEquals("another file", Files.readString(source));
        assertTrue(present(dir.resolve("new.mkv")));
    }

    @Test
    void keepLinkIsRestoredWhenTheMoveFails() throws IOException {
        assumeSymlinks();
        assumeWindows();
        Path source = write("old.mkv");
        Path target = dir.resolve("new.mkv");
        RenameAction.KEEPLINK.rename(source.toFile(), target.toFile());
        History.Element e = element("old.mkv", "new.mkv", RenameAction.KEEPLINK);

        try (FileChannel lock = FileChannel.open(target, StandardOpenOption.READ, ExtendedOpenOption.NOSHARE_DELETE)) {
            RenameEngine.RevertResult result = RenameEngine.revert(List.of(e), bin);
            assertEquals(Set.of(e), result.failed().keySet());
            assertTrue(result.failed().get(e).contains("new.mkv"), result.failed().get(e));
        }

        assertTrue(Files.isSymbolicLink(source));
        assertEquals(CONTENT, Files.readString(source));
        assertTrue(present(target));
    }

    @Test
    void symlinkIsRemoved() throws IOException {
        assumeSymlinks();
        Path source = write("old.mkv");
        Path link = dir.resolve("link.mkv");
        RenameAction.SYMLINK.rename(source.toFile(), link.toFile());
        History.Element e = element("old.mkv", "link.mkv", RenameAction.SYMLINK);

        RenameEngine.RevertResult result = RenameEngine.revert(List.of(e), bin);

        assertEquals(List.of(e), result.reverted());
        assertFalse(present(link));
        assertEquals(CONTENT, Files.readString(source));
    }

    @Test
    void danglingSymlinkIsRemoved() throws IOException {
        assumeSymlinks();
        Path link = dir.resolve("link.mkv");
        Files.createSymbolicLink(link, dir.resolve("old.mkv"));
        History.Element e = element("old.mkv", "link.mkv", RenameAction.SYMLINK);

        RenameEngine.RevertResult result = RenameEngine.revert(List.of(e), bin);

        assertEquals(List.of(e), result.reverted());
        assertFalse(present(link));
    }

    @Test
    void symlinkToAnotherFileIsKept() throws IOException {
        assumeSymlinks();
        write("old.mkv");
        Path link = dir.resolve("link.mkv");
        Files.createSymbolicLink(link, write("other.mkv"));
        History.Element e = element("old.mkv", "link.mkv", RenameAction.SYMLINK);

        assertFailed(RenameEngine.revert(List.of(e), bin), e, tr("history.revert.linkChanged"));

        assertTrue(Files.isSymbolicLink(link));
    }

    @Test
    void realFileAtLinkPathIsKept() throws IOException {
        write("old.mkv");
        Path target = write("link.mkv");
        History.Element e = element("old.mkv", "link.mkv", RenameAction.SYMLINK);

        assertFailed(RenameEngine.revert(List.of(e), bin), e, tr("history.revert.linkChanged"));

        assertEquals(CONTENT, Files.readString(target));
        assertEquals(List.of(), trashed);
    }

    @Test
    void copyKeptWhenOnlyTheTimeChanged() throws IOException {
        write("old.mkv");
        Path copy = write("copy.mkv");
        History.Element e = copyElement("old.mkv", "copy.mkv");
        Files.setLastModifiedTime(copy, FileTime.fromMillis(e.modified() - 60_000));

        assertFailed(RenameEngine.revert(List.of(e), bin), e, tr("history.revert.copyChanged"));

        assertEquals(List.of(), trashed);
        assertTrue(present(copy));
    }

    @Test
    void copyKeptWhenAnotherFileHasTheNameOfTheOriginal() throws IOException {
        Files.writeString(dir.resolve("old.mkv"), "something else entirely");
        Path copy = write("copy.mkv");
        History.Element e = copyElement("old.mkv", "copy.mkv");

        assertFailed(RenameEngine.revert(List.of(e), bin), e, tr("history.revert.originalChanged"));

        assertEquals(List.of(), trashed);
        assertTrue(present(copy));
    }

    @Test
    void copyThatCannotBeMovedIsAFailureNotAMissingBin() throws IOException {
        write("old.mkv");
        Path copy = write("copy.mkv");
        History.Element e = copyElement("old.mkv", "copy.mkv");

        RenameEngine.RevertResult result = RenameEngine.revert(List.of(e), f -> {
            throw new IOException("in use");
        });

        assertFailed(result, e, "in use");
        assertTrue(present(copy));
    }

    @Test
    void failureReasonIsNeverEmptyNorABarePath() throws IOException {
        write("old.mkv");
        write("copy.mkv");
        History.Element e = copyElement("old.mkv", "copy.mkv");

        assertFailed(RenameEngine.revert(List.of(e), f -> {
            throw new AccessDeniedException("some/path");
        }), e, "AccessDeniedException: some/path");
        assertFailed(RenameEngine.revert(List.of(e), f -> {
            throw new IOException();
        }), e, "IOException");
    }

    @Test
    void entryWithoutActionWithADanglingLinkIsNotFound() throws IOException {
        assumeSymlinks();
        Path link = dir.resolve("new.mkv");
        Files.createSymbolicLink(link, dir.resolve("nowhere"));
        History.Element e = new History.Element(dir.toString(), "old.mkv", "new.mkv");

        assertFailed(RenameEngine.revert(List.of(e), bin), e, tr("log.notFound", link.toFile()));

        assertTrue(present(link));
    }

    @Test
    void recycleBinTakesAFileOfAFixedDrive() throws IOException {
        // leaves a file in the developer's recycle bin: only on request
        assumeTrue(Boolean.getBoolean("mediarenamer.test.recycleBin"), "enabled with -Dmediarenamer.test.recycleBin=true");
        assumeWindows();
        Path file = write("mediarenamer-recycle-test.txt");
        assumeTrue(RecycleBin.isFixedDrive(file), "the temp folder is not on a fixed drive");

        assertTrue(RecycleBin.move(file.toFile()));

        assertFalse(present(file));
    }

    @Test
    void recycleBinReportsAShellFailureInTheUserLanguage() {
        assumeWindows();
        // nothing is there, so the shell fails and the recycle bin is not touched
        File missing = dir.resolve("missing.mkv").toFile();
        assumeTrue(RecycleBin.isFixedDrive(missing.toPath()), "the temp folder is not on a fixed drive");

        IOException e = assertThrows(IOException.class, () -> RecycleBin.move(missing));

        String code = e.getMessage().replaceAll(".*(0x[0-9a-f]+).*", "$1");
        assertEquals(tr("history.revert.trashFailed", code), e.getMessage());
    }

    @Test
    void recycleBinLeavesNetworkFilesAlone() throws IOException {
        assumeWindows();
        Path file = write("network.txt").toAbsolutePath();
        String path = file.toString();
        assumeTrue(path.charAt(1) == ':', "the temp folder has no drive letter");
        File unc = new File("\\\\localhost\\" + path.charAt(0) + "$" + path.substring(2));
        assumeTrue(unc.isFile(), "the administrative share is not reachable");

        assertFalse(RecycleBin.move(unc));

        assertTrue(present(file));
    }

    @Test
    void oneFailureDoesNotStopTheRest() throws IOException {
        write("new.mkv");
        History.Element missing = element("a.mkv", "gone.mkv", RenameAction.MOVE);
        History.Element fine = element("old.mkv", "new.mkv", RenameAction.MOVE);

        RenameEngine.RevertResult result = RenameEngine.revert(List.of(missing, fine), bin);

        assertEquals(List.of(fine), result.reverted());
        assertEquals(Set.of(missing), result.failed().keySet());
    }

    @Test
    void caseOnlyRenameGoesBack() throws IOException {
        assumeWindows();
        write("Dark.mkv");
        History.Element e = element("dark.mkv", "Dark.mkv", RenameAction.MOVE);

        RenameEngine.RevertResult result = RenameEngine.revert(List.of(e), bin);

        assertEquals(List.of(e), result.reverted());
        try (var files = Files.list(dir)) {
            assertEquals(List.of("dark.mkv"), files.map(p -> p.getFileName().toString()).toList());
        }
        assertEquals(CONTENT, Files.readString(dir.resolve("dark.mkv")));
    }

    @Test
    void moveOntoAHardLinkOfItselfIsRefused() throws IOException {
        Path target = write("new.mkv");
        Files.createLink(dir.resolve("old.mkv"), target);
        History.Element e = element("old.mkv", "new.mkv", RenameAction.MOVE);

        assertFailed(RenameEngine.revert(List.of(e), bin), e, tr("log.originalExists", dir.resolve("old.mkv").toFile()));

        assertTrue(present(target));
        assertTrue(present(dir.resolve("old.mkv")));
    }

    /** The history entries of the files of this test's folder, in the order of the history window. */
    private List<History.Entry> historyOfThisFolder() {
        return History.get().entries().stream().filter(e -> e.element().dir().equals(dir.toString())).toList();
    }

    @Test
    void shiftedNamesOfOneRunGoBackAtOnce() throws IOException {
        Path first = Files.writeString(dir.resolve("E01.mkv"), "one");
        Path second = Files.writeString(dir.resolve("E02.mkv"), "two");
        Path third = dir.resolve("E03.mkv");
        RenameEngine.execute(List.of(new RenameEngine.Entry(second.toFile(), null, third.toFile(), null),
                new RenameEngine.Entry(first.toFile(), null, second.toFile(), null)), RenameAction.MOVE, ConflictAction.SKIP, null);
        // an earlier run is undone after the later one
        RenameEngine.execute(List.of(new RenameEngine.Entry(third.toFile(), null, dir.resolve("E04.mkv").toFile(), null)),
                RenameAction.MOVE, ConflictAction.SKIP, null);

        RenameEngine.RevertResult result = RenameEngine.revert(History.undoOrder(historyOfThisFolder()), bin);

        assertEquals(Map.of(), result.failed());
        assertEquals("one", Files.readString(first));
        assertEquals("two", Files.readString(second));
        assertFalse(present(third));
    }

    /** Two quick runs can have the same date, as it only moves with the clock of the system. */
    @Test
    void runsWithTheSameDateAreUndoneOneByOne() throws IOException {
        String run = "<sequence date=\"2027-01-01T10:00:00+01:00\"><rename dir=\"d\" from=\"%s\" to=\"%s\"/></sequence>";
        Path file = Files.writeString(dir.resolve("history.xml"),
                "<history>" + run.formatted("E02", "E03") + run.formatted("E03", "E04") + "</history>");
        History history = new History(file);
        history.load();

        assertEquals(List.of("E03", "E02"), History.undoOrder(history.entries()).stream().map(History.Element::from).toList());
    }

    @Test
    void copyChangedLaterInTheRunIsKept() throws IOException {
        File a = write("a.mkv").toFile();
        File b = write("b.mkv").toFile();
        Path copy = dir.resolve("a copy.mkv");

        RenameEngine.execute(
                List.of(new RenameEngine.Entry(a, null, copy.toFile(), null),
                        new RenameEngine.Entry(b, null, dir.resolve("b copy.mkv").toFile(), null)),
                RenameAction.COPY, ConflictAction.SKIP, null, (index, total, file) -> {
                    if (index == 2) {
                        try {
                            Files.writeString(copy, "x", StandardOpenOption.APPEND);
                        } catch (IOException e) {
                            throw new UncheckedIOException(e);
                        }
                    }
                }, null);
        History.Element changed = historyOfThisFolder().get(0).element();

        assertFailed(RenameEngine.revert(List.of(changed), bin), changed, tr("history.revert.copyChanged"));

        assertTrue(present(copy));
    }

    @Test
    void engineRecordsTheAction() throws IOException {
        File source = write("recorded.mkv").toFile();
        File target = dir.resolve("recorded copy.mkv").toFile();

        RenameEngine.execute(List.of(new RenameEngine.Entry(source, null, target, null)), RenameAction.COPY, ConflictAction.SKIP, null);

        List<History.Sequence> sequences = History.get().getSequences();
        History.Element recorded = sequences.get(sequences.size() - 1).elements().get(0);
        assertEquals(source, recorded.source());
        assertEquals(RenameAction.COPY, recorded.action());
        assertEquals(target.length(), recorded.size());
    }
}
