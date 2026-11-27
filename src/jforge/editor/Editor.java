package jforge.editor;

import jforge.core.LabCase;
import jforge.ui.Theme;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Rectangle2D;
import java.nio.file.Path;
import java.util.regex.Matcher;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.text.*;
import javax.swing.undo.UndoManager;
import javax.swing.undo.CompoundEdit;

public final class Editor extends JPanel {
    private Path file;
    private final String suggested;
    private String saved, diskText, separator = "\n";
    private final Runnable changed;
    private CompoundEdit transaction;
    private boolean transactionChanged;
    private final JTextPane pane = new JTextPane() {
        @Override public void replaceSelection(String source) {
            transaction = new CompoundEdit();
            transactionChanged = false;
            try {
                super.replaceSelection(source);
            } finally {
                transaction.end();
                if (transactionChanged) undo.addEdit(transaction);
                transaction = null;
            }
        }
        @Override public boolean getScrollableTracksViewportWidth() {
            return getParent() == null || getUI().getPreferredSize(this).width <= getParent().getWidth();
        }
    };
    private final JScrollPane scroll = new JScrollPane(pane);
    private final Gutter gutter = new Gutter();
    private final UndoManager undo = new UndoManager();
    private final Timer highlight;
    private boolean dirty;

    public Editor(Path file, String suggested, String raw, boolean onDisk, Runnable changed) {
        super(new BorderLayout());
        this.file = file;
        this.suggested = suggested;
        this.changed = changed;
        if (onDisk) {
            diskText = raw;
            separator = raw.contains("\r\n") ? "\r\n" : raw.contains("\r") ? "\r" : "\n";
        }
        String source = LabCase.newlines(raw);
        saved = onDisk ? source : null;
        dirty = !onDisk;
        pane.setFont(Theme.mono(15));
        pane.setMargin(new Insets(10, 12, 10, 14));
        pane.setText(source);
        pane.setCaretPosition(0);
        scroll.setRowHeaderView(gutter);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        add(scroll);
        highlight = new Timer(145, e -> colorize());
        highlight.setRepeats(false);
        pane.getDocument().addUndoableEditListener(e -> {
            if (e.getEdit() instanceof DocumentEvent && ((DocumentEvent)e.getEdit()).getType() == DocumentEvent.EventType.CHANGE) return;
            if (transaction == null) undo.addEdit(e.getEdit());
            else { transaction.addEdit(e.getEdit()); transactionChanged = true; }
        });
        pane.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { edited(); }
            public void removeUpdate(DocumentEvent e) { edited(); }
            public void changedUpdate(DocumentEvent e) { gutter.repaint(); }
        });
        pane.addCaretListener(e -> { gutter.repaint(); changed.run(); });
        bind("ENTER", "indent", () -> {
            String s = text();
            int pos = pane.getSelectionStart(), start = s.lastIndexOf('\n', pos - 1) + 1;
            int end = start;
            while (end < pos && (s.charAt(end) == ' ' || s.charAt(end) == '\t')) end++;
            String padding = s.substring(start, end);
            boolean block = s.substring(start, pos).stripTrailing().endsWith("{");
            String insert = "\n" + padding + (block ? "    " : "");
            if (block && pane.getSelectionEnd() < s.length() && s.charAt(pane.getSelectionEnd()) == '}') {
                pane.replaceSelection(insert + "\n" + padding);
                pane.setCaretPosition(pos + insert.length());
            } else pane.replaceSelection(insert);
        });
        bind("TAB", "four-spaces", () -> pane.replaceSelection("    "));
        for (int i = 0; i < 3; i++) {
            final char left = "([{".charAt(i), right = ")]}".charAt(i);
            bind("typed " + left, "pair" + i, () -> pair(left, right));
            bind("typed " + right, "close" + i, () -> {
                int caret = pane.getCaretPosition();
                String t = text();
                if (pane.getSelectedText() == null && caret < t.length() && t.charAt(caret) == right)
                    pane.setCaretPosition(caret + 1);
                else pane.replaceSelection(String.valueOf(right));
            });
        }
        theme();
    }

    private void pair(char left, char right) {
        int pos = pane.getSelectionStart();
        String selection = pane.getSelectedText(), content = text();
        if (selection != null) {
            pane.replaceSelection(left + selection + right);
            pane.select(pos + 1, pos + 1 + selection.length());
        } else if (pos < content.length() && Character.isJavaIdentifierPart(content.charAt(pos))) {
            pane.replaceSelection(String.valueOf(left));
        } else {
            pane.replaceSelection("" + left + right);
            pane.setCaretPosition(pos + 1);
        }
    }

    private void bind(String key, String name, Runnable operation) {
        pane.getInputMap().put(KeyStroke.getKeyStroke(key), name);
        pane.getActionMap().put(name, new AbstractAction() {
            public void actionPerformed(ActionEvent e) { if (pane.isEditable()) operation.run(); }
        });
    }

    private void edited() {
        dirty = saved == null || !saved.equals(text());
        gutter.revalidate();
        gutter.repaint();
        highlight.restart();
        changed.run();
    }

    public JTextPane component() { return pane; }
    public Path file() { return file; }
    public String name() { return file == null ? suggested : file.getFileName().toString(); }
    public String text() {
        try { return pane.getDocument().getText(0, pane.getDocument().getLength()); }
        catch (BadLocationException ex) { throw new IllegalStateException(ex); }
    }
    public boolean dirty() { return dirty; }
    public String diskText() { return diskText; }
    public String forDisk() { return text().replace("\n", separator); }
    public void markSaved(Path destination, String raw) {
        file = destination;
        saved = text();
        diskText = raw;
        dirty = false;
        changed.run();
    }
    public void restoreText(String replacement) {
        pane.selectAll();
        pane.replaceSelection(LabCase.newlines(replacement));
        pane.setCaretPosition(0);
    }
    public void undo() { if (pane.isEditable() && undo.canUndo()) undo.undo(); }
    public void redo() { if (pane.isEditable() && undo.canRedo()) undo.redo(); }
    public int line() { return pane.getDocument().getDefaultRootElement().getElementIndex(pane.getCaretPosition()) + 1; }
    public int column() { return pane.getCaretPosition() - root().getElement(line() - 1).getStartOffset() + 1; }
    private Element root() { return pane.getDocument().getDefaultRootElement(); }

    public void goTo(long line, long column, long offset) {
        Element row = root().getElement((int)Math.max(0, Math.min(root().getElementCount() - 1, line - 1)));
        int pos = (int)Math.min(row.getEndOffset() - 1, row.getStartOffset() + Math.max(0, column - 1));
        if (!dirty && diskText != null && offset >= 0 && offset <= diskText.length()) {
            pos = (int)offset;
            for (int i = 1; i < offset; i++) {
                if (diskText.charAt(i) == '\n' && diskText.charAt(i - 1) == '\r') pos--;
            }
        }
        pane.setCaretPosition(Math.min(pane.getDocument().getLength(), pos));
        pane.requestFocusInWindow();
    }

    public boolean find(String needle) {
        if (needle.isEmpty()) return false;
        String t = text();
        int at = t.indexOf(needle, pane.getSelectionEnd());
        if (at < 0) at = t.indexOf(needle);
        if (at < 0) return false;
        pane.select(at, at + needle.length());
        return true;
    }
    public int replaceAll(String needle, String value) {
        if (needle.isEmpty() || !pane.isEditable()) return 0;
        String old = text();
        int count = 0;
        for (int i = old.indexOf(needle); i >= 0; i = old.indexOf(needle, i + needle.length())) count++;
        if (count > 0) restoreText(old.replace(needle, value));
        return count;
    }

    public void theme() {
        pane.setForeground(Theme.ink);
        pane.setBackground(Theme.code);
        pane.setCaretColor(Theme.accent);
        pane.setSelectionColor(Theme.wash);
        pane.setSelectedTextColor(Theme.ink);
        scroll.getViewport().setBackground(Theme.code);
        scroll.getRowHeader().setBackground(Theme.canvas);
        colorize();
        gutter.repaint();
    }

    public void colorize() {
        StyledDocument doc = pane.getStyledDocument();
        SimpleAttributeSet normal = new SimpleAttributeSet();
        StyleConstants.setForeground(normal, Theme.ink);
        doc.setCharacterAttributes(0, doc.getLength(), normal, true);
        if (doc.getLength() > 200000) return;
        Matcher tokens = JavaText.TOKENS.matcher(text());
        while (tokens.find()) {
            Color c;
            if (tokens.group("COMMENT") != null) c = Theme.comment;
            else if (tokens.group("STRING") != null) c = Theme.literal;
            else if (tokens.group("NUMBER") != null) c = Theme.number;
            else if (JavaText.keyword(tokens.group())) c = Theme.keyword;
            else continue;
            SimpleAttributeSet style = new SimpleAttributeSet();
            StyleConstants.setForeground(style, c);
            doc.setCharacterAttributes(tokens.start(), tokens.end() - tokens.start(), style, true);
        }
    }

    private final class Gutter extends JComponent {
        @Override public Dimension getPreferredSize() {
            return new Dimension(22 + 9 * Math.max(2, String.valueOf(root().getElementCount()).length()), pane.getPreferredSize().height);
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setColor(Theme.canvas);
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setFont(Theme.mono(12));
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            Rectangle clip = g.getClipBounds();
            Element root = root();
            int first = root.getElementIndex(pane.viewToModel2D(new Point(0, clip.y)));
            int last = root.getElementIndex(pane.viewToModel2D(new Point(0, clip.y + clip.height)));
            try {
                for (int i = first; i <= last; i++) {
                    Rectangle2D rect = pane.modelToView2D(root.getElement(i).getStartOffset());
                    if (rect == null) continue;
                    String n = String.valueOf(i + 1);
                    g.setColor(i + 1 == line() ? Theme.accent : Theme.muted);
                    g.drawString(n, getWidth() - 9 - g.getFontMetrics().stringWidth(n),
                            (int)rect.getY() + pane.getFontMetrics(pane.getFont()).getAscent());
                }
            } catch (BadLocationException ex) { throw new IllegalStateException(ex); }
            g.dispose();
        }
    }
}
