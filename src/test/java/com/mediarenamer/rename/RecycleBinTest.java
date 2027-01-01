package com.mediarenamer.rename;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** When Windows would destroy a file instead of keeping it in the recycle bin. */
class RecycleBinTest {

    private static final long MB = 1024 * 1024;

    @Test
    void fileLargerThanTheBinDoesNotFit() {
        assertTrue(RecycleBin.fits(100 * MB, 0, 100, null, null));
        assertFalse(RecycleBin.fits(100 * MB + 1, 0, 100, null, null));
        assertTrue(RecycleBin.fits(50_000 * MB, 0, 97_383, null, null), "sizes over 4 GB");
    }

    @Test
    void nothingFitsInABinTurnedOff() {
        assertFalse(RecycleBin.fits(1, 1, 100, null, null), "by the user");
        assertFalse(RecycleBin.fits(1, 0, 100, 1, null), "by a policy of the user");
        assertFalse(RecycleBin.fits(1, null, null, null, 1), "by a policy of the computer");
    }

    @Test
    void unknownSizeIsNoBin() {
        assertFalse(RecycleBin.fits(1, null, null, null, null));
        assertFalse(RecycleBin.fits(1, 0, null, null, null));
        assertTrue(RecycleBin.fits(1, null, 100, null, null), "Windows does not always save that it is on");
    }

    @Test
    void volumeOfAPathIsFound(@TempDir Path dir) {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"), "Windows only");
        String id = RecycleBin.volumeId(dir);
        assertTrue(id != null && id.matches("\\{[0-9a-fA-F-]{36}}"), id);
    }

    @Test
    void registryIsRead() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"), "Windows only");
        assertEquals(10, RecycleBin.registryNumber(RecycleBin.HKEY_LOCAL_MACHINE, "SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion",
                "CurrentMajorVersionNumber"));
        assertNull(RecycleBin.registryNumber(RecycleBin.HKEY_CURRENT_USER, RecycleBin.EXPLORER, "no such value"));
    }

    @Test
    void capacityOfTheBinIsRead(@TempDir Path dir) {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"), "Windows only");
        Integer megabytes = RecycleBin.registryNumber(RecycleBin.HKEY_CURRENT_USER,
                RecycleBin.EXPLORER + "\\BitBucket\\Volume\\" + RecycleBin.volumeId(dir), "MaxCapacity");
        assumeTrue(megabytes != null, "Windows has not saved the settings of this bin");
        assertTrue(megabytes > 0);
    }
}
