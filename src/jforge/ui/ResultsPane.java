package jforge.ui;

import jforge.core.*;
import java.awt.*;
import java.awt.event.*;
import java.io.IOException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.table.*;

final class ResultsPane extends JTabbedPane {
    final ConsolePane console = new ConsolePane();
    final TestPane tests;
    private final DefaultTableModel errors = model("Level", "Source", "Line", "Column", "Message");
    private final DefaultTableModel runs = new DefaultTableModel(new String[]{"Started", "Target", "Build", "Outcome", "Time (ms)", "Exit"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
        @Override public Class<?> getColumnClass(int c) { return c == 4 ? Long.class : String.class; }
    };
    private final JTable issueTable = new JTable(errors);
    private final LocalStore store;
    private List<Build.Problem> issues = List.of();

    private static DefaultTableModel model(String... columns) {
        return new DefaultTableModel(columns, 0) { @Override public boolean isCellEditable(int r, int c) { return false; } };
    }

    ResultsPane(LocalStore store, Dialogs dialogs, Runnable runCases, Consumer<Build.Problem> jump) throws IOException {
        this.store = store;
        tests = new TestPane(store, dialogs, runCases);
        addTab("Console", console);
        JPanel problems = new JPanel(new BorderLayout());
        JLabel hint = new JLabel("  Double-click a problem or press Enter to open its source.");
        hint.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        problems.add(hint, BorderLayout.SOUTH);
        problems.add(tableScroll(issueTable));
        issueTable.setRowHeight(26);
        issueTable.setAutoCreateRowSorter(true);
        int[] widths = {70, 130, 40, 55, 490};
        for (int i = 0; i < widths.length; i++) issueTable.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        Runnable navigate = () -> {
            int row = issueTable.getSelectedRow();
            if (row >= 0) jump.accept(issues.get(issueTable.convertRowIndexToModel(row)));
        };
        issueTable.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) navigate.run(); }
        });
        issueTable.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "jump");
        issueTable.getActionMap().put("jump", new AbstractAction() {
            public void actionPerformed(ActionEvent e) { navigate.run(); }
        });
        addTab("Problems", problems);
        addTab("Test cases", tests);
        JTable history = new JTable(runs);
        history.setRowHeight(25);
        history.setAutoCreateRowSorter(true);
        history.getColumnModel().getColumn(0).setPreferredWidth(150);
        history.getColumnModel().getColumn(1).setPreferredWidth(190);
        addTab("History", tableScroll(history));
        history();
    }

    static JScrollPane tableScroll(JTable table) {
        table.setFillsViewportHeight(true);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setColumnHeaderView(table.getTableHeader());
        return scroll;
    }

    void problems(List<Build.Problem> items) {
        issues = new ArrayList<>(items);
        errors.setRowCount(0);
        for (Build.Problem p : issues) errors.addRow(new Object[]{p.level,
                p.file == null ? "" : p.file.getFileName(), p.line, p.column, p.message});
        setTitleAt(1, issues.isEmpty() ? "Problems" : "Problems (" + issues.size() + ")");
    }
    List<Build.Problem> problems() { return Collections.unmodifiableList(issues); }

    void showBuildError() {
        setSelectedIndex(1);
        for (int i = 0; i < issues.size(); i++) {
            if ("error".equals(issues.get(i).level)) {
                int row = issueTable.convertRowIndexToView(i);
                issueTable.setRowSelectionInterval(row, row);
                issueTable.scrollRectToVisible(issueTable.getCellRect(row, 0, true));
                issueTable.requestFocusInWindow();
                break;
            }
        }
    }

    void history() throws IOException {
        runs.setRowCount(0);
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());
        for (LocalStore.RunRecord r : store.history())
            runs.addRow(new Object[]{fmt.format(Instant.ofEpochMilli(r.time)), r.target, r.build, r.outcome, r.duration, r.exit});
    }
}
