package jforge;

import jforge.core.LocalStore;
import jforge.ui.*;
import java.awt.*;
import java.awt.event.*;
import java.io.IOException;
import java.nio.file.*;
import javax.swing.*;

public final class Main {
    private Main() {}
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                Path data = Path.of(System.getProperty("jforge.home", Path.of(System.getProperty("user.home"), ".jforge").toString()));
                LocalStore store = new LocalStore(data);
                Theme.apply(Boolean.parseBoolean(store.setting("dark", "false")));
                Workbench studio = new Workbench(store);
                JFrame frame = new JFrame("JForge");
                frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
                frame.addWindowListener(new WindowAdapter() {
                    @Override public void windowClosing(WindowEvent event) { studio.requestClose(); }
                });
                studio.onClose(frame::dispose);
                frame.setJMenuBar(studio.menu());
                frame.setContentPane(studio);
                frame.setMinimumSize(new Dimension(760, 510));
                Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
                frame.setSize(Math.min(1180, screen.width), Math.min(780, screen.height));
                frame.setLocationRelativeTo(null);
                if (args.length > 0) {
                    Path path = Path.of(args[0]).toAbsolutePath().normalize();
                    if (Files.isDirectory(path)) studio.openProject(path); else studio.open(path);
                    if (args.length > 1) studio.open(Path.of(args[1]));
                }
                frame.setVisible(true);
                studio.fitDividers();
            } catch (IOException | InvalidPathException ex) {
                JOptionPane.showMessageDialog(null, ex.getMessage(), "JForge could not open the workspace", JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
