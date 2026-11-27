package jforge.ui;

import jforge.editor.Editor;
import java.awt.*;
import java.awt.event.*;
import java.nio.file.Path;
import java.util.*;
import javax.swing.*;
import javax.swing.event.*;

final class WindowActions {
    private final Workbench ui;
    private final Map<String, Action> actions = new LinkedHashMap<>();
    private final JMenuBar menu = new JMenuBar();
    private final JPanel toolbar = new JPanel(new BorderLayout());
    private final JButton run;
    private final JLabel brand = Theme.label("JForge", 21, true);
    private static final int MOD = System.getProperty("os.name").startsWith("Mac") ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK;

    WindowActions(Workbench ui) {
        this.ui = ui;
        add("New file", KeyEvent.VK_N, MOD, ui::newFile);
        add("Open file", KeyEvent.VK_O, MOD, ui::chooseFile);
        add("Open project", KeyEvent.VK_O, MOD | InputEvent.SHIFT_DOWN_MASK, ui::chooseProject);
        add("Save", KeyEvent.VK_S, MOD, () -> ui.save(ui.editor(), false));
        add("Save as", KeyEvent.VK_S, MOD | InputEvent.SHIFT_DOWN_MASK, () -> ui.save(ui.editor(), true));
        add("Rename file", 0, 0, ui::rename);
        add("Close tab", KeyEvent.VK_W, MOD, ui::closeTab);
        add("Quit", KeyEvent.VK_Q, MOD, ui::requestClose);
        add("Undo", KeyEvent.VK_Z, MOD, () -> ui.editor().undo());
        add("Redo", KeyEvent.VK_Z, MOD | InputEvent.SHIFT_DOWN_MASK, () -> ui.editor().redo());
        add("Find and replace", KeyEvent.VK_F, MOD, ui::showSearch);
        add("Compile", KeyEvent.VK_F9, 0, () -> ui.jobs.start(BuildJobs.Mode.COMPILE));
        add("Run", KeyEvent.VK_F5, 0, () -> ui.jobs.start(BuildJobs.Mode.RUN));
        add("Stop", KeyEvent.VK_F5, InputEvent.SHIFT_DOWN_MASK, ui.jobs::stop);
        add("Run cases", KeyEvent.VK_F6, 0, () -> ui.jobs.start(BuildJobs.Mode.TEST));
        add("Source statistics", 0, 0, ui::statistics);
        add("Save snapshot", 0, 0, ui::snapshot);
        add("Restore snapshot", 0, 0, ui::restoreSnapshot);
        add("Refresh explorer", 0, 0, ui::refreshTree);
        add("Switch light / dark", 0, 0, ui::changeTheme);
        add("Console", 0, 0, () -> ui.results.setSelectedIndex(0));
        add("Problems", 0, 0, () -> ui.results.setSelectedIndex(1));
        add("Test cases", 0, 0, () -> ui.results.setSelectedIndex(2));
        add("History", 0, 0, () -> ui.results.setSelectedIndex(3));
        JMenu file = group("File", "New file", "Open file", "Open project");
        file.add(recent("Recent files", "files")); file.add(recent("Recent projects", "projects"));
        file.addSeparator();
        for (String command : new String[]{"Save", "Save as", "Rename file", "Close tab", "Quit"}) file.add(get(command));
        group("Edit", "Undo", "Redo", "Find and replace");
        group("Project", "Refresh explorer", "Save snapshot", "Restore snapshot", "Source statistics");
        group("Run", "Compile", "Run", "Stop", "Run cases");
        group("View", "Console", "Problems", "Test cases", "History", "Switch light / dark");
        toolbar.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        brand.setIcon(Theme.mark(30)); brand.setIconTextGap(9);
        toolbar.add(brand, BorderLayout.WEST);
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 0));
        tools.setOpaque(false);
        for (String command : new String[]{"New file", "Open project", "Save", "Compile"}) tools.add(new JButton(get(command)));
        run = new JButton(get("Run"));
        tools.add(run);
        tools.add(new JButton(get("Stop")));
        toolbar.add(tools, BorderLayout.EAST);
    }

    private void add(String name, int key, int modifiers, Runnable invoke) {
        Action action = new AbstractAction(name) {
            @Override public void actionPerformed(ActionEvent e) { if (isEnabled()) invoke.run(); }
        };
        if (key != 0) action.putValue(Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke(key, modifiers));
        actions.put(name, action);
    }
    private JMenu group(String name, String... commands) {
        JMenu section = new JMenu(name);
        for (String command : commands) section.add(get(command));
        menu.add(section);
        return section;
    }
    private JMenu recent(String title, String key) {
        JMenu recent = new JMenu(title);
        recent.addMenuListener(new MenuListener() {
            public void menuSelected(MenuEvent event) {
                recent.removeAll();
                for (Path path : ui.store.recent(key)) {
                    JMenuItem item = new JMenuItem(path.toString());
                    item.setEnabled(!ui.jobs.busy());
                    item.addActionListener(e -> { if (key.equals("files")) ui.open(path); else ui.openProject(path); });
                    recent.add(item);
                }
                if (recent.getItemCount() == 0) { JMenuItem empty = new JMenuItem("No recent items"); empty.setEnabled(false); recent.add(empty); }
            }
            public void menuDeselected(MenuEvent e) {}
            public void menuCanceled(MenuEvent e) {}
        });
        return recent;
    }
    Action get(String name) { return actions.get(name); }
    JMenuBar menu() { return menu; }
    JComponent toolbar() { return toolbar; }
    void enabled() {
        boolean idle = !ui.jobs.busy();
        Editor e = ui.editor();
        for (String s : new String[]{"New file", "Open file", "Open project", "Refresh explorer"}) get(s).setEnabled(idle);
        for (String s : new String[]{"Save", "Save as", "Close tab"}) get(s).setEnabled(idle && e != null);
        for (String s : new String[]{"Undo", "Redo"}) get(s).setEnabled(e != null && e.component().isEditable());
        get("Find and replace").setEnabled(e != null);
        get("Rename file").setEnabled(idle && e != null && e.file() != null);
        for (String s : new String[]{"Compile", "Run", "Run cases"}) get(s).setEnabled(idle && (e != null || ui.project() != null));
        get("Stop").setEnabled(!idle);
        get("Source statistics").setEnabled(e != null);
        get("Save snapshot").setEnabled(idle && ui.project() != null);
        get("Restore snapshot").setEnabled(idle && ui.project() != null);
    }
    void theme() {
        toolbar.setBackground(Theme.panel); brand.setForeground(Theme.ink);
        run.setOpaque(true); run.setBackground(Theme.accent); run.setForeground(Theme.panel);
        run.setBorder(BorderFactory.createEmptyBorder(6, 17, 6, 17));
    }
}
