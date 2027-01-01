package com.mediarenamer.rename;

import static com.mediarenamer.app.I18n.tr;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

import com.mediarenamer.app.Logging;

/**
 * Rename action: MOVE COPY KEEPLINK SYMLINK TEST.
 * HARDLINK, CLONE and DUPLICATE were removed in 2.1: saved values and the CLI names map to COPY.
 */
public enum RenameAction {

    /** Renames/moves the file. */
    MOVE("Rename"),
    /** Copies to the target and leaves the original. */
    COPY("Copy"),
    /** Moves and leaves a symbolic link at the original location (useful for seeding). */
    KEEPLINK("Keeplink"),
    /** Creates a symbolic link at the target. */
    SYMLINK("Symlink"),
    /** Does not touch the disk: only shows what would be done. */
    TEST("Test");

    private final String displayName;

    RenameAction(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static RenameAction forName(String name) {
        if (name != null) {
            if (name.equalsIgnoreCase("hardlink") || name.equalsIgnoreCase("clone") || name.equalsIgnoreCase("duplicate")) {
                // removed actions: copying keeps the original file where it was, like they did
                return COPY;
            }
            for (RenameAction a : values()) {
                if (a.name().equalsIgnoreCase(name) || a.displayName.equalsIgnoreCase(name)) {
                    return a;
                }
            }
        }
        return MOVE;
    }

    /** Runs the action and returns the resulting file. Creates the target folders. */
    public File rename(File from, File to) throws IOException {
        if (this == TEST) {
            return to;
        }
        Path src = from.toPath();
        Path dst = to.toPath();
        if (this == KEEPLINK) {
            moveAndLink(src, dst, linker);
            return to;
        }
        createParent(dst);
        switch (this) {
            case MOVE -> move(src, dst);
            case COPY -> Files.copy(src, dst, StandardCopyOption.COPY_ATTRIBUTES);
            case SYMLINK -> linker.link(dst, src.toAbsolutePath());
            default -> throw new IllegalStateException(name());
        }
        return to;
    }

    /**
     * Fails if this action needs a link that the system does not allow (in Windows it takes Developer Mode or an
     * administrator). To be called before anything is removed to make room for the result.
     */
    void checkLinkAllowed(File from, File to) throws IOException {
        if (this == KEEPLINK) {
            checkLinkAllowed(from.toPath(), linker);
        } else if (this == SYMLINK) {
            checkLinkAllowed(to.toPath(), linker);
        }
    }

    /** Creates a symbolic link; replaceable in tests. */
    @FunctionalInterface
    interface Linker {
        void link(Path link, Path target) throws IOException;
    }

    static Linker linker = Files::createSymbolicLink;

    /** The file is at its target, but without the link that should be at its old path. */
    static final class MovedWithoutLinkException extends IOException {

        private static final long serialVersionUID = 1L;

        MovedWithoutLinkException(Path file, Exception cause) {
            super(tr("log.movedWithoutLink", file, reason(cause)), cause);
        }
    }

    private static String reason(Exception e) {
        String reason = e instanceof FileSystemException f ? f.getReason() : e.getMessage();
        return reason != null ? reason : e.getClass().getSimpleName();
    }

    /** Creates and removes a link next to the given path, to know whether one can be created there. */
    private static void checkLinkAllowed(Path path, Linker linker) throws IOException {
        Path absolute = path.toAbsolutePath();
        Path probe = absolute.resolveSibling(".mediarenamer-" + UUID.randomUUID());
        try {
            linker.link(probe, absolute);
        } catch (IOException | UnsupportedOperationException e) {
            throw new IOException(tr("log.linkDenied", reason(e)), e);
        }
        try {
            Files.delete(probe);
        } catch (IOException e) {
            Logging.warn("could not remove the test link " + probe + ": " + e.getMessage());
        }
    }

    /**
     * Moves the file and leaves a link to it at its old path. It checks first that links can be created, and if the
     * link fails anyway the file is moved back.
     * @throws MovedWithoutLinkException if the file could not be moved back: it is at the target
     */
    static void moveAndLink(Path src, Path dst, Linker linker) throws IOException {
        if (isCaseOnly(src, dst) && Files.exists(dst) && Files.isSameFile(src, dst)) {
            // the old name still reaches the file: there is no room for a link, nor need of one
            move(src, dst);
            return;
        }
        checkLinkAllowed(src, linker);
        createParent(dst);
        move(src, dst);
        try {
            linker.link(src, dst.toAbsolutePath());
        } catch (IOException | RuntimeException e) {
            try {
                if (!Files.notExists(src, LinkOption.NOFOLLOW_LINKS)) {
                    throw new IOException("there is another file at " + src);
                }
                move(dst, src);
            } catch (IOException | RuntimeException again) {
                MovedWithoutLinkException moved = new MovedWithoutLinkException(dst, e);
                moved.addSuppressed(again);
                throw moved;
            }
            throw e;
        }
    }

    private static void createParent(Path path) throws IOException {
        if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
        }
    }

    private static boolean isCaseOnly(Path src, Path dst) {
        return src.toAbsolutePath().toString().equalsIgnoreCase(dst.toAbsolutePath().toString());
    }

    /** Move: atomic rename if possible; across volumes, copy + delete. Supports changing only the case. */
    private static void move(Path src, Path dst) throws IOException {
        if (isCaseOnly(src, dst)) {
            Path tmp = src.resolveSibling(src.getFileName() + ".renaming");
            Files.move(src, tmp);
            try {
                Files.move(tmp, dst);
            } catch (IOException | RuntimeException e) {
                try {
                    Files.move(tmp, src);
                } catch (IOException | RuntimeException again) {
                    Logging.warn("could not rename back " + tmp + " -> " + src + ": " + again.getMessage());
                    e.addSuppressed(again);
                }
                throw e;
            }
            return;
        }
        try {
            Files.move(src, dst, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(src, dst);
        }
    }
}
