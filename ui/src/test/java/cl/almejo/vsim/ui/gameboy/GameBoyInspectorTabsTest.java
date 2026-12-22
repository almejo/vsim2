package cl.almejo.vsim.ui.gameboy;

import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import java.awt.Dimension;

import static org.assertj.core.api.Assertions.assertThat;

class GameBoyInspectorTabsTest {

    private static JPanel panel(int height) {
        JPanel panel = new JPanel();
        panel.setPreferredSize(new Dimension(100, height));
        return panel;
    }

    @Test
    void theTabsAreAsTallAsTheChosenTabNotTheTallestOne() {
        GameBoyInspectorTabs tabs = new GameBoyInspectorTabs();
        tabs.addTab("short", panel(50));
        tabs.addTab("tall", panel(400));

        int shortHeight = tabs.getPreferredSize().height;
        tabs.setSelectedIndex(1);
        int tallHeight = tabs.getPreferredSize().height;

        assertThat(tallHeight - shortHeight).isEqualTo(350);
        assertThat(shortHeight).isLessThan(400);
    }
}
