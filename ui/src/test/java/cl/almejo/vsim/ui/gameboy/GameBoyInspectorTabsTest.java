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

    @Test
    void theLeastHeightIsTheChosenTabsTooSoNoLayoutStretchesItToTheTallest() {
        GameBoyInspectorTabs tabs = new GameBoyInspectorTabs();
        tabs.addTab("short", minimum(50));
        tabs.addTab("tall", minimum(400));

        assertThat(tabs.getMinimumSize().height).isEqualTo(tabs.getPreferredSize().height).isLessThan(400);
    }

    @Test
    void aTabIsOpenedByTheNameOfItsContents() {
        GameBoyInspectorTabs tabs = new GameBoyInspectorTabs();
        tabs.addTab("short", panel(50));
        JPanel tall = panel(400);
        tall.setName("tall contents");
        tabs.addTab("tall", tall);

        assertThat(tabs.open("tall contents")).isTrue();
        assertThat(tabs.getSelectedIndex()).isEqualTo(1);
        assertThat(tabs.open("no such tab")).isFalse();
        assertThat(tabs.getSelectedIndex()).isEqualTo(1);
    }

    private static JPanel minimum(int height) {
        JPanel panel = panel(height);
        panel.setMinimumSize(new Dimension(100, height));
        return panel;
    }
}
