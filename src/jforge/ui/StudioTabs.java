package jforge.ui;

import java.awt.*;
import javax.swing.*;
import javax.swing.plaf.ComponentUI;
import javax.swing.plaf.basic.BasicTabbedPaneUI;

public final class StudioTabs extends BasicTabbedPaneUI {
    public static ComponentUI createUI(JComponent component) { return new StudioTabs(); }
    @Override protected void paintTabBackground(Graphics g, int place, int index, int x, int y, int w, int h, boolean active) {
        g.setColor(active ? Theme.panel : Theme.canvas);
        g.fillRect(x, y, w, h);
    }
    @Override protected void paintTabBorder(Graphics g, int place, int index, int x, int y, int w, int h, boolean active) {
        if (active) {
            g.setColor(Theme.accent);
            g.fillRect(x + 4, y + h - 2, w - 8, 2);
        }
    }
    @Override protected void paintContentBorder(Graphics g, int placement, int selected) {
        g.setColor(Theme.line);
        int y = calculateTabAreaHeight(placement, runCount, maxTabHeight);
        g.drawLine(0, y, tabPane.getWidth(), y);
    }
}
