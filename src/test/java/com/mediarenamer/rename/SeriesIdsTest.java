package com.mediarenamer.rename;

import com.mediarenamer.rename.match.SeriesIds;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class SeriesIdsTest {

    @TempDir
    Path dir;

    private static Integer tvdb(File f) {
        return new SeriesIds("TheTVDB").find(f);
    }

    private static Integer tmdb(File f) {
        return new SeriesIds("TheMovieDB::TV").find(f);
    }

    /** A file below the temporary folder (only its folders matter, it is not created). */
    private File video(String path) {
        return dir.resolve(path).toFile();
    }

    private Path nfo(String folder, String content) throws IOException {
        Path p = Files.createDirectories(dir.resolve(folder)).resolve("tvshow.nfo");
        return Files.writeString(p, content, StandardCharsets.UTF_8);
    }

    @Test
    void idInFileName() {
        for (String tag : new String[] { "{tvdb-305288}", "[tvdbid-305288]", "[tvdbid=305288]", "TVDB-305288" }) {
            File f = new File("Dark.S01E01." + tag + ".mkv");
            assertEquals(305288, tvdb(f), tag);
            assertNull(tmdb(f), tag);
        }
    }

    @Test
    void bothIdsInOneName() {
        File f = new File("Dark {tvdb-305288} {tmdb-70523}.mkv");
        assertEquals(305288, tvdb(f));
        assertEquals(70523, tmdb(f));
    }

    @Test
    void notAnId() {
        for (String name : new String[] { "tvdb-", "xtvdb-12", "tvdb-0", "tvdb-1234567890" }) {
            assertNull(tvdb(video("Dark/" + name + ".mkv")), name);
        }
    }

    @Test
    void idInSeriesFolder() {
        assertEquals(305288, tvdb(video("Dark {tvdb-305288}/Season 1/01.mkv")));
    }

    @Test
    void doesNotLookAboveTheSeriesFolder() throws IOException {
        nfo("Other {tvdb-1}", "<tvshow><tvdbid>2</tvdbid></tvshow>");
        assertNull(tvdb(video("Other {tvdb-1}/Dark/Season 1/01.mkv")));
    }

    @Test
    void fileNameWinsOverFolder() {
        assertEquals(2, tvdb(video("Dark {tvdb-1}/Season 1/01 {tvdb-2}.mkv")));
    }

    @Test
    void nfoUniqueId() throws IOException {
        nfo("Dark", "<tvshow><tvdbid>1</tvdbid><tmdbid>2</tmdbid>"
                + "<uniqueid type=\"tmdb\"> 70523 </uniqueid><uniqueid type=\"tvdb\">305288</uniqueid></tvshow>");
        assertEquals(305288, tvdb(video("Dark/01.mkv")));
        assertEquals(70523, tmdb(video("Dark/01.mkv")));
    }

    @Test
    void nfoTvdbidElement() throws IOException {
        nfo("Dark", "<tvshow><uniqueid type=\"tvdb\">0</uniqueid><tvdbid>\n 305288 \n</tvdbid></tvshow>");
        assertEquals(305288, tvdb(video("Dark/01.mkv")));
        assertNull(tmdb(video("Dark/01.mkv")));
    }

    @Test
    void nfoValuesThatAreNotIdsAreIgnored() throws IOException {
        int i = 0;
        for (String value : new String[] { "", "0", "-5", "+5", "12a", "1234567890" }) {
            String folder = "Dark" + i++;
            nfo(folder, "<tvshow><tvdbid>" + value + "</tvdbid></tvshow>");
            assertNull(tvdb(video(folder + "/01.mkv")), value);
        }
        nfo("Movie", "<movie><tvdbid>5</tvdbid></movie>");
        assertNull(tvdb(video("Movie/01.mkv")));
    }

    @Test
    void nfoFoundFromSeasonFolder() throws IOException {
        nfo("Dark", "<tvshow><tvdbid>305288</tvdbid></tvshow>");
        assertEquals(305288, tvdb(video("Dark/Season 1/Extras/01.mkv")));
    }

    @Test
    void folderNameWinsOverNfo() throws IOException {
        nfo("Dark {tvdb-1}", "<tvshow><tvdbid>2</tvdbid></tvshow>");
        assertEquals(1, tvdb(video("Dark {tvdb-1}/Season 1/01.mkv")));
    }

    @Test
    void nfoIsReadOncePerRun() throws IOException {
        Path p = nfo("Dark", "<tvshow><tvdbid>1</tvdbid></tvshow>");
        SeriesIds ids = new SeriesIds("TheTVDB");
        assertEquals(1, ids.find(video("Dark/01.mkv")));
        Files.delete(p);
        assertEquals(1, ids.find(video("Dark/02.mkv")));
    }

    @Test
    void genericNameDirectlyAboveASeasonFolderIsASeriesFolder() throws IOException {
        nfo("Complete Savages", "<tvshow><tvdbid>305288</tvdbid></tvshow>");
        assertEquals(305288, tvdb(video("Complete Savages/Season 1/01.mkv")));
    }

    @Test
    void genericFolderElsewhereIsNotRead() throws IOException {
        nfo("Downloads", "<tvshow><tvdbid>305288</tvdbid></tvshow>");
        assertNull(tvdb(video("Downloads/01.mkv")));
    }

    @Test
    void genericFolderAboveASeasonWithoutIdKeepsWalking() throws IOException {
        nfo("Dark", "<tvshow><tvdbid>305288</tvdbid></tvshow>");
        assertEquals(305288, tvdb(video("Dark/Extras/Season 1/01.mkv")));
        assertEquals(305288, tvdb(video("Dark {tvdb-305288}/Specials/01.mkv")));
    }

    @Test
    void entityExpansionNfoIsIgnoredQuickly() throws IOException {
        StringBuilder dtd = new StringBuilder("<!DOCTYPE tvshow [<!ENTITY l0 \"lol\">");
        for (int i = 1; i <= 9; i++) {
            dtd.append("<!ENTITY l").append(i).append(" \"").append(("&l" + (i - 1) + ";").repeat(10)).append("\">");
        }
        nfo("Laughs", dtd + "]><tvshow><tmdbid>&l9;</tmdbid></tvshow>");
        // attributes are always expanded: the JDK limit stops the parser
        nfo("Attribute", dtd + "]><tvshow a=\"&l9;\"><tmdbid>70523</tmdbid></tvshow>");
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            assertNull(tmdb(video("Laughs/01.mkv")));
            assertNull(tmdb(video("Attribute/01.mkv")));
        });
    }

    @Test
    void actorIdsAreIgnored() throws IOException {
        nfo("A", "<tvshow><actor><tmdbid>99</tmdbid></actor><tmdbid>70523</tmdbid></tvshow>");
        nfo("B", "<tvshow><actor><tmdbid>99</tmdbid><uniqueid type=\"tmdb\">99</uniqueid></actor></tvshow>");
        assertEquals(70523, tmdb(video("A/01.mkv")));
        assertNull(tmdb(video("B/01.mkv")));
    }

    @Test
    void brokenHugeOrHostileNfoIsIgnored() throws IOException {
        nfo("Broken", "<tvshow><tmdbid>70523</tmdbid>");
        assertNull(tmdb(video("Broken/01.mkv")));

        String start = "<tvshow><tmdbid>70523</tmdbid><!--";
        String end = "--></tvshow>";
        int padding = 1_000_000 - start.length() - end.length();
        nfo("Largest", start + "x".repeat(padding - 1) + end);
        assertEquals(70523, tmdb(video("Largest/01.mkv")));
        nfo("Limit", start + "x".repeat(padding) + end);
        assertNull(tmdb(video("Limit/01.mkv")));
        Path huge = nfo("Huge", start + "x".repeat(padding + 1) + end);
        assertEquals(1_000_001, Files.size(huge));
        assertNull(tmdb(video("Huge/01.mkv")));

        Path secret = Files.writeString(dir.resolve("secret.txt"), "70523");
        nfo("Xxe", "<!DOCTYPE tvshow [<!ENTITY x SYSTEM \"" + secret.toUri() + "\">]><tvshow><tmdbid>&x;</tmdbid></tvshow>");
        assertNull(tmdb(video("Xxe/01.mkv")));

        nfo("Deep", "<tvshow><tmdbid>" + "<a>".repeat(100_000) + "</a>".repeat(100_000) + "</tmdbid></tvshow>");
        assertNull(tmdb(video("Deep/01.mkv")));

        Files.createDirectories(dir.resolve("Folder/tvshow.nfo"));
        assertNull(tmdb(video("Folder/01.mkv")));
    }

    @Test
    void rootFolderOrNoParentDoesNotFail() {
        assertNull(tvdb(new File("01.mkv")));
        assertNull(tvdb(new File(File.listRoots()[0], "01.mkv")));
        assertNull(tvdb(File.listRoots()[0]));
    }

    /** "-rename ." or "-rename Season 1" give relative paths: the folders above must still be seen. */
    @Test
    void relativePathsSeeTheSeriesFolder() throws IOException {
        Path base = Files.createTempDirectory(Path.of("target"), "series-ids");
        Path named = base.resolve("Dark {tvdb-305288}");
        Path plain = base.resolve("Dark");
        Path nfo = plain.resolve("tvshow.nfo");
        try {
            Files.createDirectories(named);
            Files.createDirectories(plain);
            Files.writeString(nfo, "<tvshow><tvdbid>70523</tvdbid></tvshow>");
            assertFalse(named.isAbsolute());
            assertEquals(305288, tvdb(new File(named.resolve(".").toFile(), "01.mkv")));
            assertEquals(305288, tvdb(new File(named.resolve("Extras/../Season 1").toFile(), "01.mkv")));
            assertEquals(70523, tvdb(new File(plain.resolve(".").toFile(), "01.mkv")));
        } finally {
            Files.deleteIfExists(nfo);
            Files.deleteIfExists(plain);
            Files.deleteIfExists(named);
            Files.deleteIfExists(base);
        }
    }

    @Test
    void otherProvidersHaveNoIds() throws IOException {
        nfo("Dark", "<tvshow><tvdbid>305288</tvdbid></tvshow>");
        SeriesIds ids = new SeriesIds("AniDB");
        assertNull(ids.find(video("Dark/01 {tvdb-305288} {tmdb-70523}.mkv")));
    }
}
