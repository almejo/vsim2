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
import javax.swing.JTextArea;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** The inspector's view of the «RAM alta interna»: a hex dump like a memory's and IE with its five bits named. */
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

    @Test
    void theDumpHasEightBytesARowFromFF80AndTheLastRowStopsBeforeIe() {
        Sm83HighRam highRam = Sm83HighRam.empty().with(0xFF80, 0x3C).with(0xFF85, 0xAB).with(0xFFFE, 0x77)
                .with(0xFFFF, 0x1F);

        String[] rows = GameBoyCoreHighRamPanel.dumpOf(highRam).split("\n");

        assertThat(rows).hasSize(16);
        assertThat(rows[0]).isEqualTo("FF80  3C 00 00 00 00 AB 00 00");
        assertThat(rows[15]).isEqualTo("FFF8  00 00 00 00 00 00 77");
    }

    @Test
    void thePanelShowsTheBytesAndNamesTheFiveBitsOfIe() {
        shown.set(withHighRam(Sm83HighRam.empty().with(0xFF90, 0x42).with(0xFFFF, 0b00101)));
        GameBoyCoreHighRamPanel panel = new GameBoyCoreHighRamPanel(shown::get);

        JTextArea dump = (JTextArea) find(panel, GameBoyCoreHighRamPanel.DUMP_NAME);

        assertThat(dump.getText()).contains("FF90  42 00");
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

        assertThat(((JTextArea) find(panel, GameBoyCoreHighRamPanel.DUMP_NAME)).getText()).contains("FF80  00 09");
        assertThat(labels(panel)).contains("bit 4 · Buttons: yes", "bit 0 · VBlank: no");
    }

    @Test
    void aPartWithoutHighRamLeavesTheViewAsItWas() {
        shown.set(withHighRam(Sm83HighRam.empty().with(0xFF80, 0x11)));
        GameBoyCoreHighRamPanel panel = new GameBoyCoreHighRamPanel(shown::get);

        shown.set(VisibleState.NONE);
        panel.refresh();

        assertThat(((JTextArea) find(panel, GameBoyCoreHighRamPanel.DUMP_NAME)).getText()).contains("FF80  11");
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
