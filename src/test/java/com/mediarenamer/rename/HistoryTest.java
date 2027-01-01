package com.mediarenamer.rename;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** One row per renamed file (history window) and the CSV export. */
class HistoryTest {

    @Test
    void entriesAreOneRowPerFileMostRecentSequenceFirst(@TempDir Path dir) {
        History h = new History(dir.resolve("history.xml"));
        Map<File, File> first = new LinkedHashMap<>();
        first.put(new File(dir.toFile(), "a.mkv"), new File(dir.toFile(), "A (2001).mkv"));
        first.put(new File(dir.toFile(), "b.mkv"), new File(dir.toFile(), "B (2002).mkv"));
        h.add(first);
        h.add(Map.of(new File(dir.toFile(), "c.mkv"), new File(dir.toFile(), "C (2003).mkv")));

        List<History.Entry> e = h.entries();
        assertEquals(3, e.size());
        assertEquals("c.mkv", e.get(0).element().source().getName());
        assertEquals("a.mkv", e.get(1).element().source().getName());
        assertEquals("B (2002).mkv", e.get(2).element().target().getName());
        // it is stored: a new instance reads the same rows
        History again = new History(dir.resolve("history.xml"));
        again.load();
        assertEquals(3, again.entries().size());
    }

    @Test
    void csvQuotesOnlyWhenNeeded() throws IOException {
        OffsetDateTime date = OffsetDateTime.of(2026, 10, 24, 9, 5, 7, 0, ZoneOffset.UTC);
        List<History.Entry> entries = List.of(
                new History.Entry(date, new History.Element("C:/in", "Movie, The.mkv", "Z:/Movies/The \"Movie\" (2001).mkv"), 0),
                new History.Entry(date, new History.Element("C:/in", "plain.mkv", "plain (2002).mkv"), 0));
        StringWriter w = new StringWriter();
        History.writeCsv(entries, new String[] { "Date", "Source", "Target" }, w);
        String[] lines = w.toString().replace(File.separatorChar, '/').split("\r\n");
        assertEquals("Date,Source,Target", lines[0]);
        assertEquals("2026-10-24 09:05:07,\"C:/in/Movie, The.mkv\",\"Z:/Movies/The \"\"Movie\"\" (2001).mkv\"", lines[1]);
        assertEquals("2026-10-24 09:05:07,C:/in/plain.mkv,C:/in/plain (2002).mkv", lines[2]);
    }

    private static History.Element reloaded(Path file) {
        History h = new History(file);
        h.load();
        return h.entries().get(0).element();
    }

    @Test
    void actionSurvivesReload(@TempDir Path dir) {
        Path file = dir.resolve("history.xml");
        new History(file).add(Map.of(new File(dir.toFile(), "a.mkv"), new File(dir.toFile(), "b.mkv")), RenameAction.KEEPLINK);

        History.Element e = reloaded(file);
        assertEquals(RenameAction.KEEPLINK, e.action());
        assertEquals(-1, e.size());
        assertEquals(-1, e.modified());
    }

    @Test
    void copyRecordsSizeAndTime(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("history.xml");
        File target = Files.writeString(dir.resolve("b.mkv"), "12345").toFile();
        new History(file).add(Map.of(new File(dir.toFile(), "a.mkv"), target), RenameAction.COPY);

        History.Element e = reloaded(file);
        assertEquals(RenameAction.COPY, e.action());
        assertEquals(5, e.size());
        assertEquals(target.lastModified(), e.modified());
    }

    @Test
    void entriesOfEarlierVersionsHaveNoAction(@TempDir Path dir) throws IOException {
        Path file = writeHistory(dir, "<rename dir=\"C:/in\" from=\"a\" to=\"b\"/>");

        History.Element e = reloaded(file);
        assertNull(e.action());
        assertEquals(-1, e.size());
        assertEquals(-1, e.modified());
    }

    @Test
    void unknownActionIsTreatedAsNone(@TempDir Path dir) throws IOException {
        Path file = writeHistory(dir, "<rename dir=\"C:/in\" from=\"a\" to=\"b\" action=\"SHRED\" size=\"x\" modified=\"\"/>");

        History.Element e = reloaded(file);
        assertNull(e.action());
        assertEquals(-1, e.size());
        assertEquals(-1, e.modified());
    }

    private static Path writeHistory(Path dir, String rename) throws IOException {
        return Files.writeString(dir.resolve("history.xml"),
                "<history><sequence date=\"2026-01-01T10:00:00Z\">" + rename + "</sequence></history>");
    }

    @Test
    void removedActionsCopyInsteadOfMoving() {
        assertEquals(RenameAction.COPY, RenameAction.forName("HARDLINK"));
        assertEquals(RenameAction.COPY, RenameAction.forName("duplicate"));
        assertEquals(RenameAction.COPY, RenameAction.forName("Clone"));
        assertEquals(RenameAction.SYMLINK, RenameAction.forName("symlink"));
        assertEquals(List.of(RenameAction.MOVE, RenameAction.COPY, RenameAction.KEEPLINK, RenameAction.SYMLINK, RenameAction.TEST),
                List.of(RenameAction.values()));
    }
}
