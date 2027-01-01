package com.mediarenamer.ui;

import static com.mediarenamer.app.I18n.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import com.mediarenamer.app.I18n;
import com.mediarenamer.app.Logging;
import com.mediarenamer.rename.History;

import java.awt.Cursor;
import java.awt.GraphicsEnvironment;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Behaviour of the history window around Revert (no window is shown). */
class HistoryDialogTest {

    @BeforeEach
    void english() {
        I18n.setLocale(Locale.ENGLISH);
    }

    @Test
    void permanentDeleteNeedsAnExplicitYes() {
        List<Object> initial = new ArrayList<>();
        assertTrue(HistoryDialog.confirmsPermanentDelete((options, value) -> {
            initial.add(value);
            assertEquals(List.of(tr("common.yes"), tr("common.no")), List.of(options));
            return JOptionPane.YES_OPTION;
        }));
        assertEquals(List.of(tr("common.no")), initial, "No is the default option");
        assertFalse(HistoryDialog.confirmsPermanentDelete((options, value) -> JOptionPane.NO_OPTION));
        // Esc or closing the dialog
        assertFalse(HistoryDialog.confirmsPermanentDelete((options, value) -> JOptionPane.CLOSED_OPTION));
    }

    @Test
    void mainWindowIsBusyWhileTheHistoryWorks() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            MainFrame frame = new MainFrame();
            HistoryDialog history = new HistoryDialog(frame);
            try {
                assertFalse(frame.isBusy());
                history.busy(true);
                assertTrue(frame.isBusy(), "an update must not end the application during a revert");
                assertEquals(Cursor.WAIT_CURSOR, history.getCursor().getType());
                assertEquals(JDialog.DO_NOTHING_ON_CLOSE, history.getDefaultCloseOperation());
                history.busy(false);
                assertFalse(frame.isBusy());
                assertEquals(Cursor.DEFAULT_CURSOR, history.getCursor().getType());
                assertEquals(JDialog.HIDE_ON_CLOSE, history.getDefaultCloseOperation());
            } finally {
                history.dispose();
                frame.dispose();
            }
        });
    }

    @Test
    void unexpectedFailureIsLoggedAndTheHistoryReloaded() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            HistoryDialog history = new HistoryDialog(null);
            List<String> log = new ArrayList<>();
            List<String> shown = new ArrayList<>();
            Consumer<String> listener = log::add;
            Logging.addListener(listener);
            try {
                File added = new File("added-meanwhile.mkv").getAbsoluteFile();
                History.get().add(Map.of(added, new File(added.getParentFile(), "renamed.mkv")));

                history.failed(new IllegalStateException("boom"), shown::add);

                JTable table = find(history.getContentPane(), JTable.class);
                assertEquals(added.getPath(), table.getValueAt(0, 1));
                assertTrue(log.stream().anyMatch(line -> line.contains("boom")), log.toString());
                assertEquals(1, shown.size());
                assertTrue(shown.get(0).contains("boom"), shown.get(0));
            } finally {
                Logging.removeListener(listener);
                history.dispose();
            }
        });
    }

    private static <T> T find(java.awt.Container root, Class<T> type) {
        for (java.awt.Component c : root.getComponents()) {
            if (type.isInstance(c)) {
                return type.cast(c);
            }
            if (c instanceof java.awt.Container k) {
                T found = find(k, type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
