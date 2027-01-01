package com.mediarenamer.rename;

import static com.mediarenamer.app.I18n.tr;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

import com.mediarenamer.app.Logging;

/**
 * An existing file that is going to be replaced. It waits next to its place with another name ("Movie.old.mkv") and is
 * only discarded when the new file is there; if the new one fails, it goes back.
 */
final class Replacement {

    /** Longest file name in the usual file systems. */
    private static final int MAX_NAME = 255;
    private static final int ATTEMPTS = 4;

    private final Path original;
    private final Path aside;

    private Replacement(Path original, Path aside) {
        this.original = original;
        this.aside = aside;
    }

    /** What gets rid of the replaced file ({@link RenameEngine#trash}). */
    @FunctionalInterface
    interface Discarder {
        void discard(File f) throws IOException;
    }

    static Replacement setAside(File existing) throws IOException {
        // the name as it is on the disk, which may differ in case from the new one
        Path original = existing.toPath().toRealPath(LinkOption.NOFOLLOW_LINKS);
        Path aside = freeName(original);
        Files.move(original, aside);
        return new Replacement(original, aside);
    }

    /**
     * First free "Name.old.ext", "Name.old (1).ext"... The name is cut if it would go over the limits of Windows, as
     * a longer path cannot be sent to the recycle bin.
     */
    private static Path freeName(Path original) throws IOException {
        String name = original.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String ext = dot > 0 ? name.substring(dot) : "";
        String base = name.substring(0, name.length() - ext.length());
        int folder = original.toString().length() - name.length();
        int limit = Math.max(name.length(), Math.min(MAX_NAME, NameValidator.MAX_PATH - folder));
        for (int n = 0; n < 1000; n++) {
            String end = (n == 0 ? ".old" : ".old (" + n + ")") + ext;
            int room = limit - end.length();
            if (room < 1) {
                break;
            }
            Path aside = original.resolveSibling(base.substring(0, Math.min(base.length(), room)) + end);
            if (Files.notExists(aside, LinkOption.NOFOLLOW_LINKS)) {
                return aside;
            }
        }
        throw new IOException(tr("log.targetExists", original));
    }

    /** The new file is in place. If the old one cannot be discarded, it stays with its other name. */
    void discard(Discarder discarder) {
        try {
            discarder.discard(aside.toFile());
        } catch (IOException | RuntimeException e) {
            Logging.warn(tr("log.replacedKept", aside) + " (" + e.getMessage() + ")");
        }
    }

    /** The new file failed: the old one goes back to its name. Returns null, or where it is if it could not. */
    String restore() {
        for (int attempt = 1;; attempt++) {
            try {
                Files.move(aside, original);
                return null;
            } catch (IOException | RuntimeException e) {
                // an antivirus or a media server may be reading the file that has just changed its name
                if (attempt < ATTEMPTS && !(e instanceof FileAlreadyExistsException) && pause()) {
                    continue;
                }
                String problem = tr("log.replacedKept", aside);
                Logging.warn(problem + " (" + e.getMessage() + ")");
                return problem;
            }
        }
    }

    private static boolean pause() {
        try {
            Thread.sleep(200);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
