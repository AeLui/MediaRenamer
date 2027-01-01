package com.mediarenamer.rename;

import static com.mediarenamer.app.I18n.tr;

import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Moves a file to the recycle bin, never deleting it for good behind the user's back.
 * <p>
 * On Windows {@link Desktop#moveToTrash} does not ask for {@code FOF_WANTNUKEWARNING}: where a file cannot be recycled
 * (network drive, file larger than the bin) it can destroy it and report success, so the shell is called directly.
 */
final class RecycleBin {

    private static final int DRIVE_FIXED = 3;
    private static final int FO_DELETE = 3;
    private static final short FOF_NOCONFIRMATION = 0x0010;
    private static final short FOF_ALLOWUNDO = 0x0040;
    private static final short FOF_NOERRORUI = 0x0400;
    /** Windows asks before destroying a file that does not fit in the bin, despite FOF_NOCONFIRMATION. */
    private static final short FOF_WANTNUKEWARNING = 0x4000;
    private static final int ERROR_CANCELLED = 1223;
    private static final int DE_OPCANCELLED = 0x75;
    static final Pointer HKEY_CURRENT_USER = Pointer.createConstant((long) 0x80000001);
    static final Pointer HKEY_LOCAL_MACHINE = Pointer.createConstant((long) 0x80000002);
    private static final int RRF_RT_REG_DWORD = 0x10;
    private static final String CURRENT_VERSION = "Software\\Microsoft\\Windows\\CurrentVersion";
    static final String EXPLORER = CURRENT_VERSION + "\\Explorer";
    private static final String POLICIES = CURRENT_VERSION + "\\Policies";

    private RecycleBin() {
    }

    /**
     * @return true if the file is now in the bin; false if there is no bin for it (nothing was touched)
     * @throws IOException if there is a bin but the file was not moved to it (locked, or the user said no)
     */
    static boolean move(File f) throws IOException {
        if (!isWindows()) {
            return Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.MOVE_TO_TRASH)
                    && Desktop.getDesktop().moveToTrash(f);
        }
        Path path = f.toPath().toAbsolutePath().normalize();
        try {
            return fits(path) && shellDelete(path);
        } catch (LinkageError e) {
            // JNA or the library cannot be loaded
            return false;
        }
    }

    /** False for UNC paths and for network, removable or unknown drives. Windows only. */
    static boolean isFixedDrive(Path path) {
        Path root = path.toAbsolutePath().getRoot();
        return root != null && !root.toString().startsWith("\\\\")
                && Win32.KERNEL32.GetDriveTypeW(new WString(root.toString())) == DRIVE_FIXED;
    }

    /**
     * False if there is no bin for the file, it is turned off or it is smaller than the file: Windows would destroy it. Also
     * if that is not known, as the question of Windows could appear where nobody can answer it (scheduled tasks).
     */
    static boolean fits(Path path) throws IOException {
        // the folder may be a link to another drive
        Path folder = path.getParent() == null ? path : path.getParent().toRealPath();
        if (!isFixedDrive(folder)) {
            return false;
        }
        Integer off = null;
        Integer megabytes = null;
        String volume = volumeId(folder);
        if (volume != null) {
            String key = EXPLORER + "\\BitBucket\\Volume\\" + volume;
            off = registryNumber(HKEY_CURRENT_USER, key, "NukeOnDelete");
            megabytes = registryNumber(HKEY_CURRENT_USER, key, "MaxCapacity");
        }
        String policies = POLICIES + "\\Explorer";
        Integer percent = registryNumber(HKEY_CURRENT_USER, policies, "RecycleBinSize");
        if (percent != null && path.toFile().length() > folder.toFile().getTotalSpace() / 100 * percent) {
            return false;
        }
        return fits(path.toFile().length(), off, megabytes, registryNumber(HKEY_CURRENT_USER, policies, "NoRecycleFiles"),
                registryNumber(HKEY_LOCAL_MACHINE, policies, "NoRecycleFiles"));
    }

    /** The settings are null if Windows has not saved them. */
    static boolean fits(long size, Integer off, Integer megabytes, Integer userPolicy, Integer machinePolicy) {
        for (Integer disabled : new Integer[] { off, userPolicy, machinePolicy }) {
            if (disabled != null && disabled != 0) {
                return false;
            }
        }
        return megabytes != null && size <= Integer.toUnsignedLong(megabytes) * 1024 * 1024;
    }

    /** "{guid}" of the volume of a path, or null. */
    static String volumeId(Path path) {
        char[] mount = new char[1024];
        char[] name = new char[64];
        if (!Win32.KERNEL32.GetVolumePathNameW(new WString(path.toString()), mount, mount.length)
                || !Win32.KERNEL32.GetVolumeNameForVolumeMountPointW(new WString(Native.toString(mount)), name, name.length)) {
            return null;
        }
        String volume = Native.toString(name);
        int start = volume.indexOf('{');
        int end = volume.indexOf('}');
        return start >= 0 && end > start ? volume.substring(start, end + 1) : null;
    }

    /** A DWORD of the registry, or null if it is not there. */
    static Integer registryNumber(Pointer root, String key, String value) {
        IntByReference data = new IntByReference();
        IntByReference size = new IntByReference(Integer.BYTES);
        int result = Win32.ADVAPI32.RegGetValueW(root, new WString(key), new WString(value), RRF_RT_REG_DWORD, null, data, size);
        return result == 0 ? data.getValue() : null;
    }

    private static boolean shellDelete(Path path) throws IOException {
        String name = path.toString();
        // a list of names: each one ends with a null and the list with another
        Memory from = new Memory((name.length() + 2L) * Native.WCHAR_SIZE);
        from.clear();
        from.setWideString(0, name);
        FileOperation op = new FileOperation();
        op.wFunc = FO_DELETE;
        op.pFrom = from;
        op.fFlags = FOF_ALLOWUNDO | FOF_NOCONFIRMATION | FOF_NOERRORUI | FOF_WANTNUKEWARNING;
        int result = Win32.SHELL32.SHFileOperationW(op);
        if (op.fAnyOperationsAborted != 0 || result == ERROR_CANCELLED || result == DE_OPCANCELLED) {
            throw new IOException(tr("history.revert.kept"));
        }
        if (result != 0 || Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException(tr("history.revert.trashFailed", "0x" + Integer.toHexString(result)));
        }
        return true;
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    /** Win32 SHFILEOPSTRUCTW: shellapi.h packs it to 1 byte only on 32-bit Windows. */
    @Structure.FieldOrder({ "hwnd", "wFunc", "pFrom", "pTo", "fFlags", "fAnyOperationsAborted", "hNameMappings",
            "lpszProgressTitle" })
    public static class FileOperation extends Structure {
        public Pointer hwnd;
        public int wFunc;
        public Pointer pFrom;
        public Pointer pTo;
        public short fFlags;
        public int fAnyOperationsAborted;
        public Pointer hNameMappings;
        public Pointer lpszProgressTitle;

        FileOperation() {
            super(Native.POINTER_SIZE == 4 ? ALIGN_NONE : ALIGN_DEFAULT);
        }
    }

    interface Shell32 extends Library {
        int SHFileOperationW(FileOperation operation);
    }

    interface Kernel32 extends Library {
        int GetDriveTypeW(WString root);

        boolean GetVolumePathNameW(WString file, char[] mountPoint, int length);

        boolean GetVolumeNameForVolumeMountPointW(WString mountPoint, char[] volume, int length);
    }

    interface Advapi32 extends Library {
        int RegGetValueW(Pointer root, WString key, WString value, int flags, IntByReference type, IntByReference data,
                IntByReference size);
    }

    /** Loaded on first use, only on Windows. */
    private static final class Win32 {
        static final Shell32 SHELL32 = Native.load("Shell32", Shell32.class);
        static final Kernel32 KERNEL32 = Native.load("Kernel32", Kernel32.class);
        static final Advapi32 ADVAPI32 = Native.load("Advapi32", Advapi32.class);
    }
}
