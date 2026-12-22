package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.computer.sm83.Sm83HighRam;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.GameBoyCoreTexts;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.Timer;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The «RAM alta interna» of a «Núcleo Game Boy (SM83)» in Propiedades: its 127 bytes as a hex dump, a memory's way
 * (address, then eight bytes a row), and IE with its five bits named. It follows the simulation with a timer and
 * redraws only when the high RAM changed, so a long run costs nothing here.
 */
final class GameBoyCoreHighRamPanel extends JPanel {

    /** The names of the parts, for tests. */
    static final String DUMP_NAME = "gameBoyCore.highRam.dump";
    static final String ENABLE_NAME = "gameBoyCore.highRam.interruptEnable";

    private static final int REFRESH_MILLISECONDS = 200;
    private static final int BYTES_PER_ROW = 8;
    private static final int FONT_SIZE = 11;
    private static final int INTERRUPT_LINES = 5;
    private static final int ADDRESS_DIGITS = 4;
    private static final int BYTE_DIGITS = 2;

    private final transient Supplier<VisibleState> state;
    private final JTextArea dump = new JTextArea();
    private final List<JLabel> enableLines = new ArrayList<>();
    private final Timer refresh = new Timer(REFRESH_MILLISECONDS, event -> refresh());
    private transient Sm83HighRam shown;

    /** {@code state} gives the part's latest visible state each time (a fixed one in a test). */
    GameBoyCoreHighRamPanel(Supplier<VisibleState> state) {
        super(new MigLayout("insets 0, gap 0 2, wrap 1, fillx", "[grow]"));
        this.state = Objects.requireNonNull(state, "state");
        setOpaque(false);
        dump.setName(DUMP_NAME);
        dump.setEditable(false);
        dump.setOpaque(false);
        dump.setFont(new Font(Font.MONOSPACED, Font.PLAIN, UIScale.scale(FONT_SIZE)));
        dump.getAccessibleContext().setAccessibleName(Messages.text("gameBoyCore.inspector.highRam"));
        add(dump, "growx");
        JLabel title = new JLabel(Messages.text("gameBoyCore.inspector.interruptEnable"));
        title.setName(ENABLE_NAME);
        add(title, "gaptop 6");
        for (int line = 0; line < INTERRUPT_LINES; line++) {
            JLabel label = new JLabel();
            enableLines.add(label);
            add(label);
        }
        refresh();
    }

    /** The dump of {@code highRam}: «FF80  00 3C …», eight bytes a row, the last row shorter (FFFF is IE). */
    static String dumpOf(Sm83HighRam highRam) {
        StringBuilder text = new StringBuilder();
        for (int row = Sm83HighRam.FIRST_ADDRESS; row <= Sm83HighRam.LAST_RAM_ADDRESS; row += BYTES_PER_ROW) {
            if (row > Sm83HighRam.FIRST_ADDRESS) {
                text.append('\n');
            }
            text.append(GameBoyCoreTexts.hex(row, ADDRESS_DIGITS)).append(' ');
            int last = Math.min(row + BYTES_PER_ROW - 1, Sm83HighRam.LAST_RAM_ADDRESS);
            for (int address = row; address <= last; address++) {
                text.append(' ').append(GameBoyCoreTexts.hex(highRam.at(address), BYTE_DIGITS));
            }
        }
        return text.toString();
    }

    /** Takes the latest state and redraws, only when the high RAM is not the one already shown. */
    void refresh() {
        if (!(state.get() instanceof GameBoyCoreState core) || core.state().highRam() == null) {
            return;
        }
        Sm83HighRam highRam = core.state().highRam();
        if (highRam.equals(shown)) {
            return;
        }
        shown = highRam;
        dump.setText(dumpOf(highRam));
        int enabled = highRam.interruptEnable();
        for (int bit = 0; bit < INTERRUPT_LINES; bit++) {
            enableLines.get(bit).setText(Messages.format("gameBoyCore.inspector.interruptEnableBit", bit,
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

    @Override
    public void addNotify() {
        super.addNotify();
        refresh.start();
    }

    @Override
    public void removeNotify() {
        refresh.stop();
        super.removeNotify();
    }
}
