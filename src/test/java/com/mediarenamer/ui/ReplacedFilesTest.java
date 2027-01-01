package com.mediarenamer.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.mediarenamer.rename.RenameEngine.KeptFile;

class ReplacedFilesTest {

    @TempDir
    Path dir;

    @Test
    void onlyAYesDeletes() throws IOException {
        File file = Files.writeString(dir.resolve("Movie.old.mkv"), "existing").toFile();

        KeptFile kept = new KeptFile(file, file.length(), file.lastModified());
        ReplacedFiles.decide(List.of(kept), () -> false);
        assertTrue(file.exists());

        ReplacedFiles.decide(List.of(kept), () -> true);
        assertFalse(file.exists());
    }

    @Test
    void longNamesAreCutInTheMiddle() {
        assertEquals("Movie.old.mkv", ReplacedFiles.shortName(new File("Movie.old.mkv")));
        String cut = ReplacedFiles.shortName(new File("x".repeat(240) + ".old.mkv"));
        assertEquals(80, cut.length());
        assertTrue(cut.endsWith(".old.mkv"));
    }

    @Test
    void nothingToAskWithoutFiles() {
        ReplacedFiles.decide(List.of(), () -> fail("there is nothing to ask"));
    }
}
