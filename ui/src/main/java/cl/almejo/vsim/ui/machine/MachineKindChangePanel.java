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
 * The content of the Moore ⇄ Mealy preview dialog (flow E): the machine before and after as miniatures, the lines of
 * what joins, splits, is added or shifts ({@link MachineKindChangeText}) and the sentence about timing.
 */
final class MachineKindChangePanel {

    /** The name of the line that tells when the output comes (tests find it by it). */
    static final String TIMING_NAME = "machine.kindChange.timing";

    private MachineKindChangePanel() {
    }

    static JPanel of(KindChangePreview preview, boolean toMealy, Supplier<ColorScheme> scheme) {
        JPanel panel = new JPanel(new MigLayout("wrap 2, insets 0", "[grow, fill][grow, fill]"));
        panel.add(caption("machine.kindChange.before", preview.original()));
        panel.add(caption("machine.kindChange.after", preview.result()));
        panel.add(new MachineMiniature(preview.original(), scheme));
        panel.add(new MachineMiniature(preview.result(), scheme));
        for (String line : MachineKindChangeText.lines(preview, toMealy)) {
            panel.add(new MachineInspectorRows.Hint(line, false), "span 2, growx, wmin 0");
        }
        MachineInspectorRows.Hint timing = new MachineInspectorRows.Hint(MachineKindChangeText.timing(toMealy), true);
        timing.setName(TIMING_NAME);
        panel.add(timing, "span 2, growx, wmin 0, gaptop 8lp");
        return panel;
    }

    private static JLabel caption(String key, StateMachine machine) {
        return new JLabel(Messages.format(key, machine.states().size()));
    }
}
