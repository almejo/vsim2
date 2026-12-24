package cl.almejo.vsim.ui.gameboy;

import javax.swing.JTabbedPane;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;

/**
 * Tabs as tall as the tab chosen, not as the tallest one, so a short tab leaves no empty space above what follows it
 * in the properties panel. Four tabs fit in one row at the panel's usual width.
 */
final class GameBoyInspectorTabs extends JTabbedPane {

    GameBoyInspectorTabs() {
        // FlatLaf's least width and insets would wrap four tabs into two rows
        putClientProperty("JTabbedPane.minimumTabWidth", 0);
        putClientProperty("JTabbedPane.tabInsets", new Insets(4, 6, 4, 6));
        addChangeListener(event -> {
            revalidate();
            repaint();
        });
    }

    /**
     * Chooses the tab whose content is named {@code contentName}, for whoever asks from outside the panel (a click on a
     * part's face); false when no tab has it.
     */
    boolean open(String contentName) {
        for (int index = 0; index < getTabCount(); index++) {
            if (contentName.equals(getComponentAt(index).getName())) {
                setSelectedIndex(index);
                return true;
            }
        }
        return false;
    }

    /**
     * As tall as the tab chosen too: a layout never gives less than the minimum, which would otherwise be the tallest
     * tab's.
     */
    @Override
    public Dimension getMinimumSize() {
        Dimension least = super.getMinimumSize();
        return isMinimumSizeSet() ? least : new Dimension(least.width, getPreferredSize().height);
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
