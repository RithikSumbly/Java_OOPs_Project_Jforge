package jforge.ui;

import jforge.core.*;
import java.awt.*;
import java.awt.event.*;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

final class TestPane extends JPanel {
    private final Dialogs dialogs;
    private final LocalStore store;
    private final List<LabCase> cases = new ArrayList<>();
    private final List<ProgramRun.Result> results = new ArrayList<>();
    private final DefaultTableModel rows = new DefaultTableModel(new String[]{"Case", "Result", "Time"}, 0) {
        @Override public boolean isCellEditable(int row, int col) { return false; }
    };
    private final JTable table = new JTable(rows);
    private final JTextArea details = new JTextArea();
    private final JTextArea expected = new JTextArea(), actual = new JTextArea();
    private final JLabel difference = new JLabel();
    private final JTabbedPane inspection = new JTabbedPane();
    private final JComboBox<LabCase.Comparison> comparison = new JComboBox<>(LabCase.Comparison.values());
    private final JSpinner timeout = new JSpinner(new SpinnerNumberModel(3, 1, 60, 1));
    private final JButton add = new JButton("Add"), edit = new JButton("Edit"), remove = new JButton("Remove");
    private final JButton run = new JButton("Run Tests");
    private Path key;
    private LabCase.Comparison resultComparison;
    private boolean busy;

    TestPane(LocalStore store, Dialogs dialogs, Runnable start) {
        super(new BorderLayout());
        this.store = store;
        this.dialogs = dialogs;
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 4));
        for (JButton b : new JButton[]{add, edit, remove}) bar.add(b);
        bar.add(comparison);
        bar.add(new JLabel("Limit (s)"));
        bar.add(timeout);
        bar.add(run);
        add(bar, BorderLayout.NORTH);
        table.setRowHeight(25);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(0).setPreferredWidth(185);
        table.getColumnModel().getColumn(1).setCellRenderer(new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable grid, Object value,
                    boolean selected, boolean focused, int row, int column) {
                super.getTableCellRendererComponent(grid, value, selected, focused, row, column);
                setForeground(selected ? grid.getSelectionForeground() : grid.getForeground());
                if (results.size() > row && results.get(row) != null) {
                    setFont(grid.getFont().deriveFont(Font.BOLD));
                    if (!selected) setForeground("Passed".equals(value) ? Theme.accent : Theme.problem);
                }
                return this;
            }
        });
        JPanel outputs = new JPanel(new GridLayout(1, 2, 6, 0));
        outputs.add(outputPanel("Expected", expected));
        outputs.add(outputPanel("Actual", actual));
        JPanel comparisonView = new JPanel(new BorderLayout());
        difference.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
        comparisonView.add(difference, BorderLayout.NORTH);
        comparisonView.add(outputs);
        inspection.addTab("Output", comparisonView);
        inspection.addTab("Run details", textView(details));
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, ResultsPane.tableScroll(table), inspection);
        split.setBorder(null);
        split.setResizeWeight(0.36);
        add(split);
        add.addActionListener(e -> editCase(false));
        edit.addActionListener(e -> editCase(true));
        remove.addActionListener(e -> removeCase());
        run.addActionListener(e -> start.run());
        table.getSelectionModel().addListSelectionListener(e -> { detail(); enableActions(); });
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2 && !busy) editCase(true); }
        });
        enableActions();
        detail();
    }

    private static JScrollPane textView(JTextArea area) {
        area.setEditable(false);
        area.setLineWrap(true);
        area.setFont(Theme.mono(12));
        area.setMargin(new Insets(4, 6, 4, 6));
        return new JScrollPane(area);
    }
    private static JPanel outputPanel(String title, JTextArea area) {
        JLabel label = new JLabel(title);
        label.setLabelFor(area);
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(label, BorderLayout.NORTH);
        panel.add(textView(area));
        return panel;
    }
    void load(Path path) {
        if (java.util.Objects.equals(key, path)) return;
        try {
            List<LabCase> next = path == null ? List.of() : store.cases(path);
            key = path;
            cases.clear();
            cases.addAll(next);
        } catch (IOException ex) {
            key = null; cases.clear(); dialogs.error(this, ex.getMessage());
        }
        reset("Ready");
    }

    void reset(String status) {
        resultComparison = comparison();
        inspection.setSelectedIndex(0);
        rows.setRowCount(0);
        results.clear();
        for (LabCase c : cases) {
            rows.addRow(new Object[]{c.name, status, ""});
            results.add(null);
        }
        if (!cases.isEmpty()) table.setRowSelectionInterval(0, 0);
        detail();
        enableActions();
    }

    void outcome(int i, String verdict, ProgramRun.Result result) {
        results.set(i, result);
        rows.setValueAt(verdict, i, 1);
        rows.setValueAt(result.millis + " ms", i, 2);
        detail();
    }
    void finishPending(String state) {
        int firstIssue = -1;
        for (int i = 0; i < rows.getRowCount(); i++) {
            if ("Queued".equals(rows.getValueAt(i, 1))) rows.setValueAt(state, i, 1);
            if (firstIssue < 0 && results.get(i) != null && !"Passed".equals(status(i))) firstIssue = i;
        }
        if (firstIssue >= 0) {
            table.setRowSelectionInterval(firstIssue, firstIssue);
            table.scrollRectToVisible(table.getCellRect(firstIssue, 0, true));
            inspection.setSelectedIndex("Runtime error".equals(status(firstIssue)) ? 1 : 0);
        }
        detail();
    }
    private void detail() {
        int i = table.getSelectedRow();
        if (i < 0 || i >= cases.size() || i >= results.size()) {
            difference.setText(key == null ? "Open a project or save a Java file to use test cases."
                    : cases.isEmpty() ? "Click Add to enter an input and its expected output." : "");
            difference.setToolTipText(null);
            expected.setText(""); actual.setText(""); details.setText("");
            return;
        }
        LabCase c = cases.get(i);
        ProgramRun.Result r = results.get(i);
        String note = "Failed".equals(status(i)) ? resultComparison.firstDifference(c.expected, r.stdout) : status(i);
        difference.setText(note);
        difference.setToolTipText(note);
        expected.setText(c.expected); expected.setCaretPosition(0);
        actual.setText(r == null ? "" : r.stdout); actual.setCaretPosition(0);
        details.setText("Input\n" + c.input + (r == null ? "" : "\n\nExit code   " + r.exitCode
                + (r.stderr.isEmpty() ? "" : "\n\nStandard error\n" + r.stderr)));
        details.setCaretPosition(0);
    }

    private void editCase(boolean existing) {
        int i = table.getSelectedRow();
        if (existing && i < 0) return;
        LabCase old = existing ? cases.get(i) : new LabCase("Case " + (cases.size() + 1), "", "");
        JTextField name = new JTextField(old.name, 28);
        JTextArea input = new JTextArea(old.input, 4, 32);
        JTextArea output = new JTextArea(old.expected, 4, 32);
        Object[] fields = {"Name", name, "Standard input", new JScrollPane(input), "Expected standard output", new JScrollPane(output)};
        if (!dialogs.form(this, existing ? "Edit test case" : "Add test case", fields)) return;
        try {
            LabCase c = new LabCase(name.getText(), input.getText(), output.getText());
            List<LabCase> next = copy();
            if (existing) next.set(i, c); else next.add(c);
            store.saveCases(key, next);
            cases.clear(); cases.addAll(next); reset("Ready");
            int index = existing ? i : cases.size() - 1;
            table.setRowSelectionInterval(index, index);
        } catch (IOException | IllegalArgumentException ex) { dialogs.error(this, ex.getMessage()); }
    }

    private void removeCase() {
        int i = table.getSelectedRow();
        if (i < 0 || !"Remove".equals(dialogs.choice(this, "Remove test case", cases.get(i).name, "Cancel", "Remove", "Cancel"))) return;
        try {
            List<LabCase> next = copy();
            next.remove(i);
            store.saveCases(key, next);
            cases.clear(); cases.addAll(next); reset("Ready");
        } catch (IOException ex) { dialogs.error(this, ex.getMessage()); }
    }

    List<LabCase> copy() { return new ArrayList<>(cases); }
    LabCase.Comparison comparison() { return (LabCase.Comparison)comparison.getSelectedItem(); }
    long limit() { return ((Number)timeout.getValue()).longValue() * 1000; }
    String status(int i) { return String.valueOf(rows.getValueAt(i, 1)); }
    void busy(boolean value) { busy = value; enableActions(); }
    private void enableActions() {
        boolean editable = key != null && !busy;
        add.setEnabled(editable); edit.setEnabled(editable && table.getSelectedRow() >= 0);
        remove.setEnabled(edit.isEnabled()); run.setEnabled(editable && !cases.isEmpty());
        comparison.setEnabled(editable); timeout.setEnabled(editable);
    }
}
