package com.mediarenamer.ui;

import static com.mediarenamer.app.I18n.tr;

import com.mediarenamer.app.I18n;
import com.mediarenamer.app.Logging;
import com.mediarenamer.rename.History;
import com.mediarenamer.rename.RenameAction;
import com.mediarenamer.rename.RenameEngine;

import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

/**
 * Rename history: a single table with one row per renamed file (Date, Source, Target), most recent first, shown in
 * pages of {@link #PAGE_SIZE} rows. The selected rows can be reverted and the whole history exported to CSV.
 */
public class HistoryDialog extends JDialog {

    static final int PAGE_SIZE = 50;

    private final DefaultTableModel model = new DefaultTableModel(columns(), 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }
    };
    private final JTable table = new JTable(model);
    private final JLabel pageLabel = new JLabel();
    private final JButton first = pagerButton("«", "history.first");
    private final JButton previous = pagerButton("‹", "history.previous");
    private final JButton next = pagerButton("›", "history.next");
    private final JButton last = pagerButton("»", "history.last");
    private final JButton export = new JButton(tr("history.export"));
    private final JButton revert = new JButton(tr("history.revert"));
    private final JButton close = new JButton(tr("common.close"));
    private List<History.Entry> entries = new ArrayList<>();
    private int page;
    private boolean working;

    public HistoryDialog(JFrame owner) {
        super(owner, tr("main.history"), true);
        JPanel content = new JPanel(new BorderLayout(8, 8));
        content.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setAutoCreateRowSorter(false);
        table.getColumnModel().getColumn(0).setPreferredWidth(150);
        table.getColumnModel().getColumn(0).setMaxWidth(190);
        table.getColumnModel().getColumn(1).setPreferredWidth(400);
        table.getColumnModel().getColumn(2).setPreferredWidth(400);
        content.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel pager = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        first.addActionListener(e -> showPage(0));
        previous.addActionListener(e -> showPage(page - 1));
        next.addActionListener(e -> showPage(page + 1));
        last.addActionListener(e -> showPage(pageCount(entries.size(), PAGE_SIZE) - 1));
        pager.add(first);
        pager.add(previous);
        pageLabel.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
        pager.add(pageLabel);
        pager.add(next);
        pager.add(last);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        export.setToolTipText(tr("history.export.tooltip"));
        export.addActionListener(e -> exportCsv());
        revert.setToolTipText(tr("history.revert.tooltip"));
        revert.addActionListener(e -> revert());
        close.addActionListener(e -> dispose());
        buttons.add(export);
        buttons.add(revert);
        buttons.add(close);

        JPanel south = new JPanel(new BorderLayout());
        south.add(pager, BorderLayout.WEST);
        south.add(buttons, BorderLayout.EAST);
        content.add(south, BorderLayout.SOUTH);
        add(content);

        load();
        setSize(1080, 640);
        setLocationRelativeTo(owner);
    }

    private static String[] columns() {
        return new String[] { tr("history.date"), tr("history.source"), tr("history.target") };
    }

    private static JButton pagerButton(String text, String tooltipKey) {
        JButton b = new JButton(text);
        b.setToolTipText(tr(tooltipKey));
        b.putClientProperty("JButton.buttonType", "borderless");
        return b;
    }

    /** Number of pages for a total of rows (at least 1, also for an empty history). */
    static int pageCount(int total, int pageSize) {
        return Math.max(1, (total + pageSize - 1) / pageSize);
    }

    /** Index of the first row of a page and of the row after the last one. */
    static int[] pageBounds(int page, int total, int pageSize) {
        int from = Math.min(page * pageSize, total);
        return new int[] { from, Math.min(from + pageSize, total) };
    }

    private void load() {
        entries = History.get().entries();
        showPage(0);
    }

    private void showPage(int p) {
        int pages = pageCount(entries.size(), PAGE_SIZE);
        page = Math.max(0, Math.min(p, pages - 1));
        int[] b = pageBounds(page, entries.size(), PAGE_SIZE);
        model.setRowCount(0);
        for (History.Entry e : entries.subList(b[0], b[1])) {
            model.addRow(new Object[] { History.DISPLAY_DATE.format(e.date()), e.element().source().getPath(), e.element().target().getPath() });
        }
        pageLabel.setText(entries.isEmpty() ? tr("history.empty")
                : tr("history.page", page + 1, pages) + "  ·  " + I18n.plural("history.total", entries.size()));
        first.setEnabled(page > 0);
        previous.setEnabled(page > 0);
        next.setEnabled(page < pages - 1);
        last.setEnabled(page < pages - 1);
        export.setEnabled(!entries.isEmpty());
    }

    /** Reads the history again, staying on the same page. */
    private void reload() {
        int keep = page;
        load();
        showPage(keep);
    }

    /** True while a revert is moving or deleting files. */
    boolean isWorking() {
        return working;
    }

    private void revert() {
        int[] rows = table.getSelectedRows();
        if (rows.length == 0) {
            JOptionPane.showMessageDialog(this, tr("history.revert.noSelection"), tr("history.revert"), JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int offset = page * PAGE_SIZE;
        List<History.Entry> selected = new ArrayList<>();
        for (int r : rows) {
            selected.add(entries.get(offset + r));
        }
        List<History.Element> chosen = History.undoOrder(selected);
        String question = tr("history.revert.confirm", chosen.size());
        if (chosen.stream().anyMatch(e -> e.action() == RenameAction.COPY)) {
            question += "\n" + tr("history.revert.confirm.copies");
        }
        if (JOptionPane.showConfirmDialog(this, question, tr("history.revert"),
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }
        inBackground(() -> RenameEngine.revert(chosen), result -> reverted(chosen.size(), result));
    }

    /** Asks about the copies that have no recycle bin to go to, and shows the result. */
    private void reverted(int total, RenameEngine.RevertResult result) {
        List<History.Element> copies = result.withoutTrash();
        if (copies.isEmpty()) {
            showResult(result.reverted().size(), total, result.failed());
            return;
        }
        boolean delete = confirmsPermanentDelete((options, initial) -> JOptionPane.showOptionDialog(this,
                tr("history.revert.noTrash", copies.size()), tr("history.revert"), JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE, null, options, initial));
        Map<History.Element, String> failed = new LinkedHashMap<>(result.failed());
        if (!delete) {
            copies.forEach(e -> failed.put(e, tr("history.revert.kept")));
            showResult(result.reverted().size(), total, failed);
            return;
        }
        inBackground(() -> RenameEngine.deleteCopies(copies), deleted -> {
            failed.putAll(deleted.failed());
            showResult(result.reverted().size() + deleted.reverted().size(), total, failed);
        });
    }

    /** A question with its own buttons: returns the index of the chosen one, or {@link JOptionPane#CLOSED_OPTION}. */
    @FunctionalInterface
    interface Question {
        int ask(Object[] options, Object initialValue);
    }

    /** Deleting for good must be chosen: No is the default, and closing the question keeps the files. */
    static boolean confirmsPermanentDelete(Question question) {
        Object[] options = { tr("common.yes"), tr("common.no") };
        return question.ask(options, options[1]) == JOptionPane.YES_OPTION;
    }

    /** Runs the work off the Swing thread; meanwhile the window cannot be used or closed. */
    private void inBackground(Supplier<RenameEngine.RevertResult> work, Consumer<RenameEngine.RevertResult> done) {
        busy(true);
        new SwingWorker<RenameEngine.RevertResult, Void>() {
            @Override
            protected RenameEngine.RevertResult doInBackground() {
                return work.get();
            }

            @Override
            protected void done() {
                busy(false);
                try {
                    done.accept(get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    failed(e.getCause(), message -> JOptionPane.showMessageDialog(HistoryDialog.this, message, tr("history.revert"),
                            JOptionPane.ERROR_MESSAGE));
                }
            }
        }.execute();
    }

    /** An unexpected error may leave part of the work done. */
    void failed(Throwable cause, Consumer<String> show) {
        Logging.warn("[REVERT] " + cause);
        reload();
        show.accept(tr("common.error", cause));
    }

    void busy(boolean busy) {
        working = busy;
        setCursor(Cursor.getPredefinedCursor(busy ? Cursor.WAIT_CURSOR : Cursor.DEFAULT_CURSOR));
        setDefaultCloseOperation(busy ? DO_NOTHING_ON_CLOSE : HIDE_ON_CLOSE);
        revert.setEnabled(!busy);
        close.setEnabled(!busy);
        if (busy) {
            for (JButton b : new JButton[] { first, previous, next, last, export }) {
                b.setEnabled(false);
            }
        } else {
            // restores the pager and the export button
            showPage(page);
        }
    }

    private void showResult(int undone, int total, Map<History.Element, String> failed) {
        JTextArea text = new JTextArea(resultMessage(undone, total, failed));
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setColumns(50);
        text.setRows(Math.min(failed.isEmpty() ? 2 : failed.size() + 4, 15));
        text.setCaretPosition(0);
        JOptionPane.showMessageDialog(this, new JScrollPane(text), tr("history.revert"),
                failed.isEmpty() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
        reload();
    }

    /** How many renames were undone and, if any failed, one line per file with the reason. */
    static String resultMessage(int undone, int total, Map<History.Element, String> failed) {
        StringBuilder text = new StringBuilder(tr("history.revert.done", undone, total));
        if (!failed.isEmpty()) {
            text.append("\n\n").append(tr("history.revert.failed"));
            failed.forEach((e, reason) -> text.append('\n').append(e.target().getName()).append(": ").append(reason));
        }
        return text.toString();
    }

    private void exportCsv() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("CSV", "csv"));
        chooser.setSelectedFile(new File("mediarenamer-history-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File f = chooser.getSelectedFile();
        if (!f.getName().toLowerCase().endsWith(".csv")) {
            f = new File(f.getPath() + ".csv");
        }
        try (Writer w = Files.newBufferedWriter(f.toPath(), StandardCharsets.UTF_8)) {
            // BOM: Excel opens the file as UTF-8 (accents in the paths)
            w.write('﻿');
            History.writeCsv(entries, columns(), w);
            JOptionPane.showMessageDialog(this, tr("history.export.done", entries.size(), f.getPath()));
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, tr("history.export.failed", e.getMessage()), tr("history.export"), JOptionPane.ERROR_MESSAGE);
        }
    }
}
