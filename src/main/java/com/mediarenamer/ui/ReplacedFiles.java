package com.mediarenamer.ui;

import static com.mediarenamer.app.I18n.tr;

import java.awt.Window;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import com.mediarenamer.app.Logging;
import com.mediarenamer.rename.RenameEngine;
import com.mediarenamer.rename.RenameEngine.KeptFile;

/** Replaced files that cannot go to a recycle bin: one question for all, and they are only deleted with a Yes. */
final class ReplacedFiles {

    private ReplacedFiles() {
    }

    /**
     * Call off the Swing thread: it waits for the answer.
     * @return the files that could not be deleted after a Yes, with the reason
     */
    static Map<File, String> askAndDelete(Window owner, List<KeptFile> files) {
        return decide(files, () -> {
            AtomicBoolean delete = new AtomicBoolean();
            try {
                SwingUtilities.invokeAndWait(() -> delete.set(HistoryDialog.confirmsPermanentDelete(
                        (options, initial) -> JOptionPane.showOptionDialog(owner, tr("rename.replaced.noTrash", files.size(), shortName(files.get(0).file())),
                                tr("rename.replaced.title"), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE, null, options, initial))));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            } catch (InvocationTargetException e) {
                Logging.warn("could not ask about the replaced files: " + e.getCause());
                return false;
            }
            return delete.get();
        });
    }

    static Map<File, String> decide(List<KeptFile> files, BooleanSupplier confirmed) {
        if (files.isEmpty()) {
            return Map.of();
        }
        if (confirmed.getAsBoolean()) {
            return RenameEngine.deleteReplaced(files);
        }
        files.forEach(f -> Logging.info(tr("cli.replacedKept", f.file())));
        return Map.of();
    }

    /** The question does not wrap: a very long name would make it wider than the screen. */
    static String shortName(File file) {
        String name = file.getName();
        return name.length() <= 80 ? name : name.substring(0, 50) + "…" + name.substring(name.length() - 29);
    }
}
