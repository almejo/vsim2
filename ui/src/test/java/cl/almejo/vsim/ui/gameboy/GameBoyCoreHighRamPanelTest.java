package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Core;
import cl.almejo.vsim.core.computer.sm83.Sm83HighRam;
import cl.almejo.vsim.core.computer.sm83.Sm83Options;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.JTable;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The inspector's view of the «RAM alta interna»: a grid like the memories' (an address column, a header with the
 * byte columns, a cell per byte), all of it at once, live and read-only, and IE with its five bits named.
 */
class GameBoyCoreHighRamPanelTest {

    private final AtomicReference<VisibleState> shown = new AtomicReference<>(VisibleState.NONE);

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static GameBoyCoreState withHighRam(Sm83HighRam highRam) {
        Sm83State base = new Sm83Core(new Sm83Options(0, Sm83Options.StartRegisters.ZERO, false, true)).state();
        Sm83State state = new Sm83State(base.registers(), base.ime(), base.mode(), null, base.instruction(),
                base.progress(), highRam, Sm83State.NO_ADDRESS);
        return new GameBoyCoreState(state, 0, Sm83Access.none(0), false, false, false);
    }

    private static List<String> labels(Container root) {
        List<String> texts = new ArrayList<>();
        for (Component child : root.getComponents()) {
            if (child instanceof JLabel label) {
                texts.add(label.getText());
            }
            if (child instanceof Container container) {
                texts.addAll(labels(container));
            }
        }
        return texts;
    }

    private static JTable grid(GameBoyCoreHighRamPanel panel) {
        return (JTable) find(panel, GameBoyCoreHighRamPanel.GRID_NAME);
    }

    @Test
    void theGridHasEightBytesARowFromFF80AndTheLastRowStopsBeforeIe() {
        shown.set(withHighRam(Sm83HighRam.empty().with(0xFF80, 0x3C).with(0xFF85, 0xAB).with(0xFFFE, 0x77)
                .with(0xFFFF, 0x1F)));

        JTable grid = grid(new GameBoyCoreHighRamPanel(shown::get));

        assertThat(grid.getRowCount()).isEqualTo(16);
        assertThat(grid.getColumnCount()).isEqualTo(9);
        assertThat(grid.getValueAt(0, 0)).isEqualTo("FF80");
        assertThat(grid.getValueAt(0, 1)).isEqualTo("3C");
        assertThat(grid.getValueAt(0, 6)).isEqualTo("AB");
        assertThat(grid.getValueAt(15, 0)).isEqualTo("FFF8");
        assertThat(grid.getValueAt(15, 7)).isEqualTo("77");
        assertThat(grid.getValueAt(15, 8)).isEqualTo("");
    }

    @Test
    void theHeaderNamesTheByteColumnsLikeAMemorysGrid() {
        JTable grid = grid(new GameBoyCoreHighRamPanel(shown::get));

        assertThat(grid.getColumnName(0)).isEmpty();
        assertThat(grid.getColumnName(1)).isEqualTo("0");
        assertThat(grid.getColumnName(8)).isEqualTo("7");
        assertThat(find(new GameBoyCoreHighRamPanel(shown::get), GameBoyCoreHighRamPanel.HEADER_NAME)).isNotNull();
    }

    @Test
    void nothingInTheGridCanBeEdited() {
        JTable grid = grid(new GameBoyCoreHighRamPanel(shown::get));

        for (int row = 0; row < grid.getRowCount(); row++) {
            for (int column = 0; column < grid.getColumnCount(); column++) {
                assertThat(grid.isCellEditable(row, column)).isFalse();
            }
        }
    }

    @Test
    void theWholeGridFitsWithoutScrolling() {
        GameBoyCoreHighRamPanel panel = new GameBoyCoreHighRamPanel(shown::get);
        JTable grid = grid(panel);

        assertThat(grid.getPreferredSize().height).isEqualTo(grid.getRowCount() * grid.getRowHeight());
        assertThat(grid.getParent()).isNotInstanceOf(javax.swing.JViewport.class);
    }

    @Test
    void thePanelShowsTheBytesAndNamesTheFiveBitsOfIe() {
        shown.set(withHighRam(Sm83HighRam.empty().with(0xFF90, 0x42).with(0xFFFF, 0b00101)));
        GameBoyCoreHighRamPanel panel = new GameBoyCoreHighRamPanel(shown::get);

        assertThat(grid(panel).getValueAt(2, 1)).isEqualTo("42");
        assertThat(labels(panel)).contains("IE, interrupciones habilitadas (FFFF)", "bit 0 · VBlank: sí",
                "bit 1 · LCD (STAT): no", "bit 2 · Temporizador: sí", "bit 3 · Serie: no", "bit 4 · Botones: no");
    }

    @Test
    void itFollowsTheStateAndIsInEnglishInEnglish() {
        shown.set(withHighRam(Sm83HighRam.empty()));
        Messages.initialize(java.util.Locale.ENGLISH);
        GameBoyCoreHighRamPanel panel = new GameBoyCoreHighRamPanel(shown::get);
        shown.set(withHighRam(Sm83HighRam.empty().with(0xFF81, 0x09).with(0xFFFF, 0b10000)));

        panel.refresh();

        assertThat(grid(panel).getValueAt(0, 2)).isEqualTo("09");
        assertThat(labels(panel)).contains("bit 4 · Buttons: yes", "bit 0 · VBlank: no");
    }

    @Test
    void aPartWithoutHighRamLeavesTheViewAsItWas() {
        shown.set(withHighRam(Sm83HighRam.empty().with(0xFF80, 0x11)));
        GameBoyCoreHighRamPanel panel = new GameBoyCoreHighRamPanel(shown::get);

        shown.set(VisibleState.NONE);
        panel.refresh();

        assertThat(grid(panel).getValueAt(0, 1)).isEqualTo("11");
    }

    private static Component find(Container root, String name) {
        for (Component child : root.getComponents()) {
            if (name.equals(child.getName())) {
                return child;
            }
            if (child instanceof Container container && find(container, name) != null) {
                return find(container, name);
            }
        }
        return null;
    }
}
