package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.computer.sm83.Sm83HighRam;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.RefreshWhileShown;
import net.miginfocom.swing.MigLayout;

import javax.swing.JLabel;
import javax.swing.JPanel;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * IE (FFFF) in words: its title and a line for each of its five bits, naming the interrupt and whether it is enabled.
 * Under the «RAM alta interna» of a core, and in the «Sistema» of a part that has the core inside.
 */
final class GameBoyInterruptEnableLines {

    /** The component name of the title label. */
    private static final String TITLE_NAME = "gameBoyCore.highRam.interruptEnable";

    private static final int INTERRUPT_LINES = 5;
    private static final int REFRESH_MILLISECONDS = 200;

    private final List<JLabel> lines = new ArrayList<>();

    private GameBoyInterruptEnableLines() {
    }

    /** Adds the title, placed with {@code titleConstraints}, and the empty lines to {@code panel}. */
    static GameBoyInterruptEnableLines addTo(JPanel panel, String titleConstraints) {
        GameBoyInterruptEnableLines enable = new GameBoyInterruptEnableLines();
        JLabel title = new JLabel(Messages.text("gameBoyCore.inspector.interruptEnable"));
        title.setName(TITLE_NAME);
        panel.add(title, titleConstraints);
        for (int line = 0; line < INTERRUPT_LINES; line++) {
            JLabel label = new JLabel();
            enable.lines.add(label);
            panel.add(label);
        }
        return enable;
    }

    /** A panel of the lines that follows the core's state while it is on screen. */
    static JPanel live(Supplier<VisibleState> core) {
        JPanel panel = new JPanel(new MigLayout("insets 0, gap 0 0, wrap 1", "[]"));
        panel.setOpaque(false);
        GameBoyInterruptEnableLines enable = addTo(panel, "");
        Runnable refresh = () -> enable.show(core.get());
        refresh.run();
        RefreshWhileShown.attach(panel, REFRESH_MILLISECONDS, refresh);
        return panel;
    }

    /** IE as the core in {@code state} holds it: nothing enabled for a part nobody simulates. */
    private void show(VisibleState state) {
        Sm83HighRam highRam = state instanceof GameBoyCoreState core ? core.state().highRam() : null;
        show(highRam == null ? 0 : highRam.interruptEnable());
    }

    /** Sets every line from IE's value {@code enabled}. */
    void show(int enabled) {
        for (int bit = 0; bit < INTERRUPT_LINES; bit++) {
            lines.get(bit).setText(Messages.format("gameBoyCore.inspector.interruptEnableBit", bit,
                    interruptName(bit), Messages.text((enabled >> bit & 1) == 1
                            ? "gameBoyCore.inspector.enabled" : "gameBoyCore.inspector.disabled")));
        }
    }

    /** The name of bit {@code bit} of IE and IF: the interrupt it enables. */
    private static String interruptName(int bit) {
        return switch (bit) {
            case 0 -> Messages.text("gameBoyCore.interrupt.vblank");
            case 1 -> Messages.text("gameBoyCore.interrupt.lcd");
            case 2 -> Messages.text("gameBoyCore.interrupt.timer");
            case 3 -> Messages.text("gameBoyCore.interrupt.serial");
            default -> Messages.text("gameBoyCore.interrupt.buttons");
        };
    }
}
