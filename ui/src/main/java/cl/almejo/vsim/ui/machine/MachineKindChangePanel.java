package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import net.miginfocom.swing.MigLayout;

import javax.swing.JLabel;
import javax.swing.JPanel;
import java.util.function.Supplier;

/**
 * The content of the Moore ⇄ Mealy preview dialog (flow E): the machine before and after as miniatures of the same
 * size, which take the room the dialog gains when it grows, the gestures that move them in one quiet line under both,
 * the lines of what joins, splits, is added or shifts ({@link MachineKindChangeText}) and the sentence about timing.
 */
final class MachineKindChangePanel {

    /** The name of the line that tells when the output comes (tests find it by it). */
    static final String TIMING_NAME = "machine.kindChange.timing";
    /** The name of the gestures line under the miniatures (tests find it by it). */
    static final String GESTURES_NAME = "machine.kindChange.gestures";
    private static final String SMALL_STYLE = "small";

    private MachineKindChangePanel() {
    }

    static JPanel of(KindChangePreview preview, Supplier<ColorScheme> scheme) {
        JPanel panel = new JPanel(new MigLayout("wrap 2, insets 8",
                "[grow, fill, sizegroup preview][grow, fill, sizegroup preview]"));
        panel.add(caption("machine.kindChange.before", preview.original()));
        panel.add(caption("machine.kindChange.after", preview.result()));
        panel.add(new MachineMiniature(preview.original(), scheme), "grow, push");
        panel.add(new MachineMiniature(preview.result(), scheme), "grow, push");
        JLabel gestures = new MutedLabel(Messages.text("machine.viewer.hint"));
        gestures.setName(GESTURES_NAME);
        gestures.putClientProperty("FlatLaf.styleClass", SMALL_STYLE);
        panel.add(gestures, "span 2, wmin 0, gapbottom 6lp");
        for (String line : MachineKindChangeText.lines(preview)) {
            panel.add(new MachineInspectorRows.Hint(line, false), "span 2, growx, wmin 0");
        }
        MachineInspectorRows.Hint timing = new MachineInspectorRows.Hint(MachineKindChangeText.timing(preview.direction()), true);
        timing.setName(TIMING_NAME);
        panel.add(timing, "span 2, growx, wmin 0, gaptop 8lp");
        return panel;
    }

    private static JLabel caption(String key, StateMachine machine) {
        return new JLabel(Messages.format(key, machine.states().size()));
    }
}
