package jforge.ui;

import jforge.core.OutputBuffer;
import jforge.core.ProgramRun;
import java.awt.*;
import javax.swing.*;
import javax.swing.text.*;

final class ConsolePane extends JPanel {
    private final OutputBuffer pending = new OutputBuffer(true);
    private final JTextArea text = new JTextArea();
    private final JTextField input = new JTextField();
    private final JButton send = new JButton("Send");
    private final JButton eof = new JButton("End input");
    private final JLabel label = new JLabel("  Program input  ");
    private final Timer timer = new Timer(65, e -> flush());
    private ProgramRun session;

    ConsolePane() {
        super(new BorderLayout());
        text.setEditable(false);
        text.setFont(Theme.mono(13));
        text.setLineWrap(true);
        text.setMargin(new Insets(8, 12, 8, 12));
        JScrollPane scroll = new JScrollPane(text);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        add(scroll);
        JPanel bar = new JPanel(new BorderLayout(6, 0));
        bar.setBorder(BorderFactory.createEmptyBorder(5, 6, 5, 6));
        bar.add(label, BorderLayout.WEST);
        label.setLabelFor(input);
        bar.add(input);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 3, 0));
        buttons.add(send);
        buttons.add(eof);
        bar.add(buttons, BorderLayout.EAST);
        add(bar, BorderLayout.SOUTH);
        send.addActionListener(e -> sendInput());
        input.addActionListener(e -> sendInput());
        eof.addActionListener(e -> { if (session != null) session.finishInput(); flush(); });
        input.setToolTipText("Enter a line for the running program");
        input.getAccessibleContext().setAccessibleName("Program input");
        flush();
        theme();
    }

    private void sendInput() {
        if (session != null && session.send(input.getText())) {
            append(input.getText() + "\n");
            input.setText("");
        }
    }
    void session(ProgramRun run) { session = run; flush(); }
    void append(String value) { pending.append(value); }
    void clear() { pending.drain(); text.setText(""); input.setText(""); }
    void flush() {
        String more = pending.drain();
        if (!more.isEmpty()) {
            Document d = text.getDocument();
            try {
                int overflow = d.getLength() + more.length() - OutputBuffer.LIMIT;
                if (overflow > 0) {
                    d.remove(0, Math.min(d.getLength(), overflow + 1000));
                    if (d.getLength() > 0) d.insertString(0, "[Earlier output trimmed]\n", null);
                }
                if (more.length() > OutputBuffer.LIMIT)
                    more = "[Earlier output trimmed]\n" + more.substring(more.length() - OutputBuffer.LIMIT + 25);
                d.insertString(d.getLength(), more, null);
                text.setCaretPosition(d.getLength());
            } catch (BadLocationException ex) { throw new IllegalStateException(ex); }
        }
        boolean enabled = session != null && session.acceptsInput();
        input.setEnabled(enabled); send.setEnabled(enabled); eof.setEnabled(enabled);
    }
    String contents() { flush(); return text.getText(); }
    JTextField input() { return input; }
    void theme() { text.setBackground(Theme.code); text.setForeground(Theme.ink); label.setForeground(Theme.muted); }
    void start() { timer.start(); }
    void shutdown() { timer.stop(); }
}
