package jforge.ui;

import jforge.core.FilesSupport;
import java.awt.*;
import java.awt.event.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.tree.*;

final class ProjectTree extends JPanel {
    private final JTree tree = new JTree();
    private final JLabel heading = Theme.label("Project explorer", 13, true);
    private final JLabel projectName = Theme.label("No project open", 13, false);
    private final Consumer<String> errors;
    private Path root;

    ProjectTree(Consumer<Path> open, Consumer<String> errors) {
        super(new BorderLayout());
        this.errors = errors;
        JPanel top = new JPanel(new GridLayout(2, 1, 0, 3));
        top.setBorder(BorderFactory.createEmptyBorder(13, 14, 10, 6));
        top.add(heading);
        top.add(projectName);
        add(top, BorderLayout.NORTH);
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.setRowHeight(25);
        tree.setBorder(BorderFactory.createEmptyBorder(4, 5, 4, 4));
        tree.setCellRenderer(new DefaultTreeCellRenderer() {
            @Override public Component getTreeCellRendererComponent(JTree t, Object value, boolean selected,
                    boolean expanded, boolean leaf, int row, boolean focus) {
                super.getTreeCellRendererComponent(t, value, selected, expanded, leaf, row, focus);
                Object user = ((DefaultMutableTreeNode)value).getUserObject();
                if (user instanceof Path) setText(((Path)user).getFileName().toString());
                if (getText().endsWith(".java")) setForeground(selected ? Theme.ink : Theme.accent);
                return this;
            }
        });
        tree.addTreeWillExpandListener(new TreeWillExpandListener() {
            public void treeWillExpand(TreeExpansionEvent e) { populate((DefaultMutableTreeNode)e.getPath().getLastPathComponent()); }
            public void treeWillCollapse(TreeExpansionEvent e) {}
        });
        Runnable openSelected = () -> {
            Path selected = selection();
            if (selected != null && FilesSupport.javaFile(selected) && Files.isRegularFile(selected)) open.accept(selected);
        };
        tree.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) openSelected.run(); }
        });
        tree.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "open-source");
        tree.getActionMap().put("open-source", new AbstractAction() {
            public void actionPerformed(ActionEvent e) { openSelected.run(); }
        });
        JScrollPane scroll = new JScrollPane(tree);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        add(scroll);
        setRoot(null);
    }

    void setRoot(Path path) {
        root = path;
        refresh();
    }

    void refresh() {
        List<Path> expanded = new ArrayList<>();
        for (int i = 0; i < tree.getRowCount(); i++) {
            if (tree.isExpanded(i)) {
                Object obj = ((DefaultMutableTreeNode)tree.getPathForRow(i).getLastPathComponent()).getUserObject();
                if (obj instanceof Path) expanded.add((Path)obj);
            }
        }
        DefaultMutableTreeNode node = new DefaultMutableTreeNode(root);
        tree.setModel(new DefaultTreeModel(node));
        projectName.setText(root == null ? "No project open" : root.getFileName() == null ? root.toString() : root.getFileName().toString());
        projectName.setToolTipText(root == null ? null : root.toString());
        if (root == null) return;
        node.add(new DefaultMutableTreeNode());
        populate(node);
        tree.expandPath(new TreePath(node));
        for (int i = 0; i < tree.getRowCount(); i++) {
            TreePath path = tree.getPathForRow(i);
            DefaultMutableTreeNode n = (DefaultMutableTreeNode)path.getLastPathComponent();
            if (expanded.contains(n.getUserObject()) ||
                    (n.getUserObject() instanceof Path && ((Path)n.getUserObject()).getFileName().toString().equals("src")))
                tree.expandPath(path);
        }
    }

    private void populate(DefaultMutableTreeNode node) {
        if (node.getChildCount() != 1 || ((DefaultMutableTreeNode)node.getChildAt(0)).getUserObject() != null) return;
        node.removeAllChildren();
        Path dir = (Path)node.getUserObject();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            List<Path> children = new ArrayList<>();
            for (Path item : stream) if (!FilesSupport.excluded(item) && !Files.isSymbolicLink(item)) children.add(item);
            children.sort(Comparator.comparing((Path p) -> !Files.isDirectory(p))
                    .thenComparing(p -> p.getFileName().toString(), String.CASE_INSENSITIVE_ORDER));
            for (Path item : children) {
                DefaultMutableTreeNode child = new DefaultMutableTreeNode(item);
                if (Files.isDirectory(item)) child.add(new DefaultMutableTreeNode());
                node.add(child);
            }
        } catch (IOException ex) { errors.accept("Cannot list " + dir + "\n" + ex.getMessage()); }
        ((DefaultTreeModel)tree.getModel()).nodeStructureChanged(node);
    }

    Path selection() {
        DefaultMutableTreeNode n = (DefaultMutableTreeNode)tree.getLastSelectedPathComponent();
        return n != null && n.getUserObject() instanceof Path ? (Path)n.getUserObject() : null;
    }

    void reveal(Path file) {
        if (root == null || file == null || !file.startsWith(root)) return;
        DefaultMutableTreeNode node = (DefaultMutableTreeNode)tree.getModel().getRoot();
        Path target = root;
        for (Path part : root.relativize(file)) {
            target = target.resolve(part);
            tree.expandPath(new TreePath(node.getPath()));
            DefaultMutableTreeNode child = null;
            for (int i = 0; i < node.getChildCount(); i++) {
                DefaultMutableTreeNode next = (DefaultMutableTreeNode)node.getChildAt(i);
                if (target.equals(next.getUserObject())) { child = next; break; }
            }
            if (child == null) return;
            node = child;
        }
        TreePath selected = new TreePath(node.getPath());
        tree.setSelectionPath(selected);
        tree.scrollPathToVisible(selected);
    }

    void theme() { projectName.setForeground(Theme.muted); heading.setForeground(Theme.ink); }
}
