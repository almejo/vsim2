package cl.almejo.vsim.ui.gameboy;

import javax.swing.JTabbedPane;
import java.awt.Component;
import java.awt.Dimension;

/**
 * Tabs as tall as the tab chosen, not as the tallest one, so a short tab leaves no empty space above what follows it
 * in the properties panel.
 */
final class GameBoyInspectorTabs extends JTabbedPane {

    GameBoyInspectorTabs() {
        addChangeListener(event -> {
            revalidate();
            repaint();
        });
    }

    @Override
    public Dimension getPreferredSize() {
        Dimension all = super.getPreferredSize();
        Component chosen = getSelectedComponent();
        if (chosen == null || isPreferredSizeSet()) {
            return all;
        }
        int tallest = 0;
        for (Component tab : getComponents()) {
            tallest = Math.max(tallest, tab.getPreferredSize().height);
        }
        return new Dimension(all.width, all.height - tallest + chosen.getPreferredSize().height);
    }
}
