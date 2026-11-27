package jforge.ui;

import java.awt.Component;
import java.nio.file.*;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;

class Dialogs {
    Path file(Component parent, String title, Path initial, boolean folder, boolean save) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        if (initial != null) {
            if (Files.isDirectory(initial)) chooser.setCurrentDirectory(initial.toFile());
            else {
                chooser.setCurrentDirectory(initial.getParent().toFile());
                chooser.setSelectedFile(initial.toFile());
            }
        }
        if (folder) chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        else chooser.setFileFilter(new FileNameExtensionFilter("Java source (*.java)", "java"));
        int result = save ? chooser.showSaveDialog(parent) : chooser.showOpenDialog(parent);
        return result == JFileChooser.APPROVE_OPTION ? chooser.getSelectedFile().toPath() : null;
    }

    String choice(Component p, String title, String message, String preferred, String... options) {
        int i = JOptionPane.showOptionDialog(p, message, title, JOptionPane.DEFAULT_OPTION,
                JOptionPane.QUESTION_MESSAGE, null, options, preferred);
        return i < 0 ? null : options[i];
    }

    String select(Component p, String title, String prompt, String[] values, String initial) {
        return (String)JOptionPane.showInputDialog(p, prompt, title, JOptionPane.QUESTION_MESSAGE,
                null, values, initial);
    }

    String name(Component p, String title, String prompt, String initial) {
        return (String)JOptionPane.showInputDialog(p, prompt, title, JOptionPane.QUESTION_MESSAGE,
                null, null, initial);
    }

    boolean form(Component p, String title, Object content) {
        return JOptionPane.showConfirmDialog(p, content, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION;
    }

    void error(Component p, String message) {
        JOptionPane.showMessageDialog(p, message, "JForge", JOptionPane.ERROR_MESSAGE);
    }

    void info(Component p, String title, String message) {
        JOptionPane.showMessageDialog(p, message, title, JOptionPane.INFORMATION_MESSAGE);
    }
}
