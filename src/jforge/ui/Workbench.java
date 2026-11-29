package jforge.ui;

import jforge.core.*;
import jforge.editor.*;
import java.awt.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

public final class Workbench extends JPanel {
    final LocalStore store;
    final Dialogs dialogs;
    final ResultsPane results;
    final BuildJobs jobs;
    final JTabbedPane tabs = new JTabbedPane();
    final WindowActions actions;
    private final ProjectTree tree;
    private final JLabel location = Theme.label("Workspace", 12, true);
    private final JLabel state = Theme.label("Ready", 12, false);
    private final JLabel position = Theme.label("Java 17  ·  UTF-8", 12, false);
    private final JPanel center = new JPanel(new CardLayout());
    private final JPanel welcome = new JPanel(new GridBagLayout());
    private final JPanel editorArea = new JPanel(new BorderLayout());
    private final JLabel welcomeTitle = Theme.label("Open a Java workspace", 25, true);
    private final JLabel welcomeHint = new JLabel();
    private final JButton welcomeOpen = new JButton();
    private final JPanel search = new JPanel(new FlowLayout(FlowLayout.LEADING, 5, 4));
    private final JTextField needle = new JTextField(12), replacement = new JTextField(10);
    private final JSplitPane horizontal, vertical;
    private Path project;
    private Path lastShown;
    private Runnable closeWindow = () -> {};
    private boolean frozen, closing, updatePending;

    public Workbench(LocalStore store) throws IOException { this(store, new Dialogs()); }

    Workbench(LocalStore store, Dialogs dialogs) throws IOException {
        super(new BorderLayout());
        this.store = store;
        this.dialogs = dialogs;
        jobs = new BuildJobs(this);
        results = new ResultsPane(store, dialogs, () -> jobs.start(BuildJobs.Mode.TEST), this::jump);
        tree = new ProjectTree(this::open, message -> dialogs.error(this, message));
        actions = new WindowActions(this);
        add(actions.toolbar(), BorderLayout.NORTH);
        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(new EmptyBorder(7, 12, 7, 10));
        header.add(location);
        editorArea.add(header, BorderLayout.NORTH);
        editorArea.add(tabs);
        searchBar();
        editorArea.add(search, BorderLayout.SOUTH);
        search.setVisible(false);
        center.add(welcome, "welcome"); center.add(editorArea, "editor");
        makeWelcome();
        horizontal = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, tree, center);
        horizontal.setBorder(null);
        horizontal.setResizeWeight(0);
        horizontal.setDividerLocation(205);
        tree.setMinimumSize(new Dimension(105, 60));
        center.setMinimumSize(new Dimension(280, 70));
        vertical = new JSplitPane(JSplitPane.VERTICAL_SPLIT, horizontal, results);
        vertical.setBorder(null);
        vertical.setResizeWeight(0.69);
        results.setMinimumSize(new Dimension(100, 135));
        add(vertical);
        JPanel foot = new JPanel(new BorderLayout(10, 0));
        foot.setBorder(new EmptyBorder(7, 14, 7, 14));
        foot.add(state); foot.add(position, BorderLayout.EAST);
        add(foot, BorderLayout.SOUTH);
        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        tabs.addChangeListener(e -> refreshEditor());
        refreshEditor();
        theme();
        results.console.start();
    }

    private void makeWelcome() {
        JPanel group = new JPanel();
        group.setLayout(new BoxLayout(group, BoxLayout.Y_AXIS));
        group.setOpaque(false);
        welcomeTitle.setAlignmentX(LEFT_ALIGNMENT);
        group.add(welcomeTitle);
        group.add(Box.createVerticalStrut(8));
        group.add(welcomeHint);
        group.add(Box.createVerticalStrut(18));
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        buttons.setOpaque(false);
        buttons.setAlignmentX(LEFT_ALIGNMENT);
        buttons.add(welcomeOpen); buttons.add(Box.createHorizontalStrut(8));
        buttons.add(new JButton(actions.get("New file")));
        group.add(buttons);
        welcome.add(group);
    }

    private void searchBar() {
        search.add(new JLabel("Find")); search.add(needle);
        search.add(new JLabel("Replace")); search.add(replacement);
        JButton next = new JButton("Next"), one = new JButton("Replace"), all = new JButton("All");
        JButton close = new JButton("Close");
        for (JButton button : new JButton[]{next, one, all, close}) search.add(button);
        next.addActionListener(e -> find()); needle.addActionListener(e -> find());
        one.addActionListener(e -> {
            Editor doc = editor();
            if (doc == null || frozen || needle.getText().isEmpty()) return;
            if (!needle.getText().equals(doc.component().getSelectedText()) && !find()) return;
            doc.component().replaceSelection(replacement.getText());
            find();
        });
        all.addActionListener(e -> {
            if (editor() != null && !frozen) status(editor().replaceAll(needle.getText(), replacement.getText()) + " replacement(s).");
        });
        close.addActionListener(e -> { search.setVisible(false); if (editor() != null) editor().component().requestFocusInWindow(); });
    }
    private boolean find() {
        boolean found = editor() != null && editor().find(needle.getText());
        status(found ? "Match selected." : "No match.");
        return found;
    }
    void showSearch() {
        if (editor() == null) return;
        search.setVisible(true);
        String selection = editor().component().getSelectedText();
        if (selection != null) needle.setText(selection);
        needle.requestFocusInWindow(); needle.selectAll();
    }

    public JMenuBar menu() { return actions.menu(); }
    public void onClose(Runnable operation) { closeWindow = operation; }
    public Path project() { return project; }
    Editor editor() { return (Editor)tabs.getSelectedComponent(); }
    Path scope() {
        Editor e = editor();
        if (project != null && (e == null || e.file() == null || e.file().startsWith(project))) return project;
        return e == null ? null : e.file();
    }
    void status(String text) { state.setText(text); state.setToolTipText(text); }
    String status() { return state.getText(); }

    private void changed() {
        if (updatePending) return;
        updatePending = true;
        SwingUtilities.invokeLater(() -> { updatePending = false; refreshEditor(); });
    }

    private void refreshEditor() {
        Editor current = editor();
        ((CardLayout)center.getLayout()).show(center, current == null ? "welcome" : "editor");
        for (int i = 0; i < tabs.getTabCount(); i++) {
            Editor e = (Editor)tabs.getComponentAt(i);
            String title = e.name() + (e.dirty() ? "  •" : "");
            if (!tabs.getTitleAt(i).equals(title)) tabs.setTitleAt(i, title);
            if (tabs.getTabComponentAt(i) instanceof EditorTab header) header.refresh(title);
        }
        if (current != null) {
            Path file = current.file();
            if (!Objects.equals(lastShown, file)) { tree.reveal(file); lastShown = file; }
            String path = file == null ? "New source" : project != null && file.startsWith(project)
                    ? project.getFileName() + "  /  " + project.relativize(file).toString().replace(file.getFileSystem().getSeparator(), "  /  ")
                    : file.getFileName().toString();
            location.setText(path);
            location.setToolTipText(file == null ? null : file.toString());
            position.setText("Ln " + current.line() + "    Col " + current.column() + "      ·      Java 17      ·      UTF-8");
        } else {
            lastShown = null;
            welcomeTitle.setText(project == null ? "Open a Java workspace" : "Open a source file");
            welcomeHint.setText(project == null ? "Choose a project folder or start with a Java source file."
                    : "Double-click a Java file in the project explorer to edit it.");
            welcomeOpen.setAction(actions.get(project == null ? "Open project" : "Open file"));
            position.setText("Java 17      ·      UTF-8");
        }
        if (!jobs.busy()) results.tests.load(scope());
        actions.enabled();
    }

    Editor existing(Path file) {
        for (Component tab : tabs.getComponents())
            if (tab instanceof Editor && file.equals(((Editor)tab).file())) return (Editor)tab;
        return null;
    }

    private final class EditorTab extends JPanel {
        private final Editor editor;
        private final JLabel label = new JLabel();
        private final JButton close = new JButton("×");

        EditorTab(Editor editor) {
            super(new BorderLayout(4, 0));
            this.editor = editor;
            setOpaque(false);
            add(label, BorderLayout.CENTER);
            close.setContentAreaFilled(false);
            close.setRequestFocusEnabled(false);
            close.setBorder(new EmptyBorder(1, 5, 1, 5));
            close.addActionListener(event -> closeTab(editor));
            add(close, BorderLayout.EAST);
        }

        void refresh(String title) {
            label.setText(title);
            String description = "Close " + editor.name();
            if (!description.equals(close.getToolTipText())) {
                close.setToolTipText(description);
                close.getAccessibleContext().setAccessibleName(description);
            }
            close.setEnabled(!jobs.busy());
        }
    }

    private void addEditor(Editor e) {
        tabs.addTab(e.name(), e);
        tabs.setTabComponentAt(tabs.indexOfComponent(e), new EditorTab(e));
        tabs.setSelectedComponent(e);
        e.component().setEditable(!frozen);
        e.component().requestFocusInWindow();
        refreshEditor();
    }

    public void open(Path path) {
        if (jobs.busy()) return;
        try { openSource(path); }
        catch (IOException ex) { dialogs.error(this, "Cannot open source.\n" + ex.getMessage()); }
    }

    private Editor openSource(Path path) throws IOException {
        Path file = path.toRealPath();
        if (!FilesSupport.javaFile(file) || !Files.isRegularFile(file)) throw new IOException("Choose a .java source file: " + file);
        Editor e = existing(file);
        if (e == null) {
            String source = Files.readString(file);
            e = new Editor(file, file.getFileName().toString(), source, true, this::changed);
            addEditor(e);
        } else tabs.setSelectedComponent(e);
        remember("files", file);
        return e;
    }

    void chooseFile() {
        Path path = dialogs.file(this, "Open Java source", suggestedDir(), false, false);
        if (path != null) open(path);
    }

    public void openProject(Path folder) {
        if (jobs.busy()) return;
        try {
            Path root = folder.toRealPath();
            if (!Files.isDirectory(root) || !Files.isReadable(root)) throw new IOException("Cannot read folder " + root);
            if (!Objects.equals(project, root)) {
                if (!approveClose(allEditors())) return;
                project = root;
                tabs.removeAll();
            }
            tree.setRoot(root);
            remember("projects", root);
            refreshEditor();
            status("Opened " + root.getFileName() + ".");
        } catch (IOException ex) { dialogs.error(this, ex.getMessage()); }
    }

    void chooseProject() {
        Path root = dialogs.file(this, "Open project folder", project, true, false);
        if (root != null) openProject(root);
    }

    private void remember(String group, Path path) {
        try { store.remember(group, path); }
        catch (IOException ex) { status("Could not update recent items: " + ex.getMessage()); }
    }

    private Path suggestedDir() {
        Editor e = editor();
        if (e != null && e.file() != null) return e.file().getParent();
        Path selected = tree.selection();
        if (selected != null) return Files.isDirectory(selected) ? selected : selected.getParent();
        return project == null ? Path.of(System.getProperty("user.home")) : project;
    }

    void newFile() {
        JComboBox<Templates> template = new JComboBox<>(Templates.values());
        JTextField name = new JTextField("Main", 24);
        String pkg = editor() == null ? "" : JavaText.packageName(editor().text());
        JTextField packageName = new JTextField(pkg);
        if (!dialogs.form(this, "New Java file", new Object[]{"Template", template, "Class or interface name", name,
                "Package (optional)", packageName})) return;
        try { newFile((Templates)template.getSelectedItem(), name.getText().strip(), packageName.getText().strip()); }
        catch (IllegalArgumentException ex) { dialogs.error(this, ex.getMessage()); }
    }

    void newFile(Templates template, String name, String pkg) {
        String source = template.source(name, pkg);
        addEditor(new Editor(null, name + ".java", source, false, this::changed));
        status("Created " + name + ".java.");
    }

    private List<Editor> allEditors() {
        List<Editor> list = new ArrayList<>();
        for (int i = 0; i < tabs.getTabCount(); i++) list.add((Editor)tabs.getComponentAt(i));
        return list;
    }

    boolean save(Editor e, boolean saveAs) {
        if (e == null) return false;
        Path destination = e.file();
        boolean choose = saveAs || destination == null;
        try {
            if (choose) {
                Path initial = destination == null ? suggestedDir().resolve(e.name()) : destination;
                destination = dialogs.file(this, "Save Java source", initial, false, true);
                if (destination == null) return false;
                if (!FilesSupport.javaFile(destination)) destination = destination.resolveSibling(destination.getFileName() + ".java");
            }
            if (destination == null) return false;
            Path dir = destination.toAbsolutePath().normalize().getParent();
            if (!Files.isDirectory(dir)) {
                if (!"Create".equals(dialogs.choice(this, "Create folder", dir.toString(), "Cancel", "Create", "Cancel"))) return false;
                Files.createDirectories(dir);
            }
            destination = FilesSupport.identity(destination);
            Editor other = existing(destination);
            if (other != null && other != e) throw new IOException("This destination is already open in another tab.");
            boolean same = destination.equals(e.file());
            if (Files.exists(destination)) {
                boolean changedOnDisk = same && !Objects.equals(Files.readString(destination), e.diskText());
                if ((!same || changedOnDisk) && !"Overwrite".equals(dialogs.choice(this, "Overwrite file",
                        changedOnDisk ? "This source changed on disk. Overwrite it?" : "Replace " + destination.getFileName() + "?",
                        "Cancel", "Overwrite", "Cancel"))) return false;
            }
            String raw = e.forDisk();
            FilesSupport.write(destination, raw);
            e.markSaved(destination, raw);
            tabs.setToolTipTextAt(tabs.indexOfComponent(e), destination.toString());
            remember("files", destination);
            tree.refresh(); refreshEditor(); status("Saved " + e.name() + ".");
            return true;
        } catch (IOException ex) { dialogs.error(this, "Could not save " + e.name() + ".\n" + ex.getMessage()); return false; }
    }

    void rename() {
        Editor e = editor();
        if (e == null || e.file() == null) return;
        if (e.dirty() && (!"Save".equals(dialogs.choice(this, "Rename file", "Save your changes before renaming?",
                "Cancel", "Save", "Cancel")) || !save(e, false))) return;
        String name = dialogs.name(this, "Rename file", "New filename (type declarations are edited separately)", e.name());
        if (name == null || name.equals(e.name())) return;
        try {
            Path simple = Path.of(name);
            if (simple.isAbsolute() || simple.getNameCount() != 1 || !FilesSupport.javaFile(simple)) throw new IOException("Enter a .java filename.");
            Path to = e.file().resolveSibling(simple);
            if (existing(to) != null || Files.exists(to)) throw new IOException("That filename is already in use.");
            String raw = Files.readString(e.file());
            if (!Objects.equals(raw, e.diskText())) throw new IOException("The file changed on disk. Reopen it before renaming.");
            Files.move(e.file(), to);
            e.markSaved(to, raw); remember("files", to); tree.refresh(); refreshEditor(); status("Renamed to " + name + ".");
        } catch (IOException | InvalidPathException ex) { dialogs.error(this, ex.getMessage()); }
    }

    private boolean approveClose(List<Editor> editors) {
        for (Editor e : editors) {
            if (!e.dirty()) continue;
            tabs.setSelectedComponent(e);
            if (!confirmUnsaved(e)) return false;
        }
        return true;
    }

    private boolean confirmUnsaved(Editor e) {
        String answer = dialogs.choice(this, "Unsaved source", "Save changes to " + e.name() + "?",
                "Save", "Save", "Discard", "Cancel");
        return "Discard".equals(answer) || ("Save".equals(answer) && save(e, false));
    }

    void closeTab() { closeTab(editor()); }

    private void closeTab(Editor target) {
        if (target == null || jobs.busy() || tabs.indexOfComponent(target) < 0) return;
        if (target.dirty() && !confirmUnsaved(target)) return;
        tabs.remove(target);
        refreshEditor();
    }
    public void requestClose() {
        if (jobs.busy()) {
            if ("Stop and close".equals(dialogs.choice(this, "Close JForge", "Stop the active task and close the workspace?",
                    "Cancel", "Stop and close", "Cancel"))) { closing = true; jobs.stop(); }
            return;
        }
        if (approveClose(allEditors())) {
            results.console.shutdown();
            closeWindow.run();
        }
    }

    boolean prepareBuild() {
        Editor current = editor();
        Path initial = scope();
        List<Editor> dirty = new ArrayList<>();
        for (Editor e : allEditors()) {
            boolean projectSource = project != null && project.equals(initial) &&
                    (e.file() == null || e.file().startsWith(project));
            boolean sibling = !Objects.equals(project, initial) && current != null && current.file() != null && e.file() != null
                    && e.file().startsWith(JavaText.sourceRoot(current.file(), current.text()));
            if (e.dirty() && (e == current || projectSource || sibling)) dirty.add(e);
        }
        if (!dirty.isEmpty()) {
            if (!"Save and build".equals(dialogs.choice(this, "Save before building", "Save " + dirty.size()
                    + " modified source file(s) before compiling?", "Save and build", "Save and build", "Cancel"))) return false;
            for (Editor e : dirty) if (!save(e, false)) return false;
        }
        refreshEditor();
        return true;
    }

    void setBusy(boolean busy) {
        setEditorLock(busy);
        results.tests.busy(busy);
        refreshEditor();
    }
    void setEditorLock(boolean locked) {
        frozen = locked;
        for (Editor e : allEditors()) e.component().setEditable(!locked);
    }
    void jobFinished() { if (closing) { closing = false; requestClose(); } }

    void jump(Build.Problem p) {
        if (p.file == null) { status(p.message); return; }
        try {
            Editor e = openSource(p.file);
            e.goTo(p.line, p.column, p.offset);
            status(p.message);
        } catch (IOException ex) { dialogs.error(this, ex.getMessage()); }
    }

    void statistics() {
        Editor e = editor();
        if (e == null) return;
        String text = e.text();
        String[] lines = text.split("\n", -1);
        int nonempty = 0;
        for (String line : lines) if (!line.isBlank()) nonempty++;
        dialogs.info(this, "Source statistics", e.name() + "\n\nEditor lines   " + lines.length + "\nNon-empty lines   "
                + nonempty + "\nCharacters (UTF-16)   " + text.length() + "\nLines containing comments   " + JavaText.commentLines(text));
    }

    void snapshot() {
        if (project == null) return;
        try {
            Map<Path, String> sources = new TreeMap<>();
            for (Path file : FilesSupport.sources(project)) {
                Editor e = existing(file);
                sources.put(file, e == null ? Files.readString(file) : e.text());
            }
            for (Editor e : allEditors()) {
                if (e.file() == null) throw new IOException("Save new source tabs before taking a snapshot.");
                if (e.file().startsWith(project)) sources.put(e.file(), e.text());
            }
            String id = store.snapshot(project, sources);
            status("Snapshot saved · " + sources.size() + " source(s) · " + id);
        } catch (IOException ex) { dialogs.error(this, ex.getMessage()); }
    }

    void restoreSnapshot() {
        if (project == null) return;
        try {
            List<String> ids = store.snapshots(project);
            if (ids.isEmpty()) { status("This project has no snapshots yet."); return; }
            String id = dialogs.select(this, "Restore snapshot", "Source snapshot", ids.toArray(new String[0]), ids.get(0));
            if (id == null) return;
            Map<Path, String> copies = store.restore(project, id);
            if (!"Restore".equals(dialogs.choice(this, "Restore snapshot", "Replace the contents of " + copies.size()
                    + " editor tab(s) with this snapshot? Save a tab to write it to disk.", "Cancel", "Restore", "Cancel"))) return;
            Map<Path, String> originals = new HashMap<>();
            for (Path path : copies.keySet()) if (existing(path) == null && Files.exists(path)) originals.put(path, Files.readString(path));
            for (Map.Entry<Path, String> item : copies.entrySet()) {
                Path path = item.getKey();
                Editor e = existing(path);
                if (e == null) {
                    boolean onDisk = originals.containsKey(path);
                    e = new Editor(path, path.getFileName().toString(), originals.getOrDefault(path, ""), onDisk, this::changed);
                    addEditor(e);
                }
                e.restoreText(item.getValue());
            }
            status("Restored " + copies.size() + " source(s) to the editor.");
        } catch (IOException ex) { dialogs.error(this, ex.getMessage()); }
    }

    void changeTheme() {
        Theme.apply(!Theme.dark);
        Window frame = SwingUtilities.getWindowAncestor(this);
        SwingUtilities.updateComponentTreeUI(frame == null ? this : frame);
        if (frame == null) SwingUtilities.updateComponentTreeUI(menu());
        theme();
        try { store.setting("dark", Theme.dark); }
        catch (IOException ex) { dialogs.error(this, ex.getMessage()); }
    }

    private void theme() {
        setBackground(Theme.canvas);
        welcome.setBackground(Theme.code);
        position.setForeground(Theme.muted);
        state.setForeground(Theme.accent);
        location.setForeground(Theme.muted);
        tree.theme(); actions.theme(); results.console.theme();
        for (Editor e : allEditors()) e.theme();
    }

    void refreshTree() { tree.refresh(); }
    public void fitDividers() {
        vertical.setDividerLocation(vertical.getResizeWeight());
        horizontal.setDividerLocation(Math.min(205, Math.max(145, getWidth() / 5)));
    }
}
