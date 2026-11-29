package jforge.ui;

import java.awt.*;
import java.util.Map;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.metal.MetalLookAndFeel;
import javax.swing.plaf.metal.DefaultMetalTheme;

public final class Theme {
    public static Color canvas, panel, soft, line, ink, muted, accent, wash, code, keyword, literal, comment, number, problem;
    public static boolean dark;
    private Theme() {}

    private static Color color(String hex) { return Color.decode("#" + hex); }

    public static void apply(boolean night) {
        dark = night;
        canvas = color(night ? "171E23" : "F3F5F2");
        panel = color(night ? "20292E" : "FFFFFF");
        soft = color(night ? "283339" : "EBEFEB");
        line = color(night ? "3C4B51" : "CED7D0");
        ink = color(night ? "E7EFEC" : "20342B");
        muted = color(night ? "B0C1BD" : "51665D");
        accent = color(night ? "98DFC3" : "145E4C");
        problem = color(night ? "FFB6AA" : "973D30");
        wash = color(night ? "344D46" : "DDEFE6");
        code = color(night ? "192227" : "FBFCFA");
        keyword = color(night ? "B5AAFF" : "6D469B");
        literal = color(night ? "A5D49C" : "297044");
        comment = color(night ? "95A9A2" : "66786A");
        number = color(night ? "F0B381" : "9B552B");
        MetalLookAndFeel.setCurrentTheme(new DefaultMetalTheme() {
            protected ColorUIResource getPrimary1() { return new ColorUIResource(accent); }
            protected ColorUIResource getPrimary2() { return new ColorUIResource(line); }
            protected ColorUIResource getPrimary3() { return new ColorUIResource(wash); }
            protected ColorUIResource getSecondary1() { return new ColorUIResource(muted); }
            protected ColorUIResource getSecondary2() { return new ColorUIResource(line); }
            protected ColorUIResource getSecondary3() { return new ColorUIResource(canvas); }
            public ColorUIResource getBlack() { return new ColorUIResource(ink); }
            public ColorUIResource getWhite() { return new ColorUIResource(panel); }
        });
        try { UIManager.setLookAndFeel(new MetalLookAndFeel()); }
        catch (UnsupportedLookAndFeelException ex) { throw new IllegalStateException("Swing theme unavailable.", ex); }
        for (Map.Entry<Object, Object> entry : UIManager.getLookAndFeelDefaults().entrySet()) {
            Object key = entry.getKey();
            if (key.toString().endsWith(".font")) UIManager.put(key, new FontUIResource("Dialog", Font.PLAIN, 13));
        }
        for (String key : new String[]{"TextArea", "TextField", "TextPane", "Table", "Tree", "List", "Viewport"}) {
            UIManager.put(key + ".background", new ColorUIResource(panel));
            UIManager.put(key + ".foreground", new ColorUIResource(ink));
            UIManager.put(key + ".selectionBackground", new ColorUIResource(wash));
            UIManager.put(key + ".selectionForeground", new ColorUIResource(ink));
            UIManager.put(key + ".caretForeground", new ColorUIResource(ink));
        }
        UIManager.put("Tree.textBackground", new ColorUIResource(panel));
        UIManager.put("Tree.textForeground", new ColorUIResource(ink));
        UIManager.put("Tree.selectionBorderColor", new ColorUIResource(wash));
        UIManager.put("TabbedPane.selected", new ColorUIResource(panel));
        UIManager.put("TabbedPaneUI", StudioTabs.class.getName());
        UIManager.put("TabbedPane.contentBorderInsets", new Insets(1, 0, 0, 0));
        UIManager.put("TabbedPane.tabInsets", new Insets(6, 10, 6, 10));
        UIManager.put("SplitPane.dividerSize", 5);
        UIManager.put("ScrollPane.border", BorderFactory.createLineBorder(line));
        UIManager.put("Table.gridColor", new ColorUIResource(line));
        UIManager.put("Button.border", new EmptyBorder(6, 10, 6, 10));
        UIManager.put("Button.focus", new ColorUIResource(accent));
        UIManager.put("Button.background", new ColorUIResource(soft));
        UIManager.put("TableHeader.cellBorder", BorderFactory.createMatteBorder(0, 0, 1, 0, line));
    }

    public static Font mono(int size) { return new Font(Font.MONOSPACED, Font.PLAIN, size); }
    public static JLabel label(String text, int size, boolean bold) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("Dialog", bold ? Font.BOLD : Font.PLAIN, size));
        return l;
    }

    public static Icon mark(int size) {
        return new Icon() {
            public int getIconWidth() { return size; }
            public int getIconHeight() { return size; }
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D p = (Graphics2D) g.create();
                p.translate(x, y);
                p.scale(size / 30.0, size / 30.0);
                p.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                p.setColor(new Color(24, 88, 69));
                p.fillRoundRect(0, 0, 30, 30, 8, 8);
                p.setColor(new Color(143, 222, 182));
                p.fillPolygon(new int[]{6, 12, 18, 12}, new int[]{20, 9, 9, 20}, 4);
                p.setColor(Color.WHITE);
                p.fillPolygon(new int[]{13, 19, 25, 19}, new int[]{21, 10, 10, 21}, 4);
                p.dispose();
            }
        };
    }
}
