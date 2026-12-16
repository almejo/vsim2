package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import net.miginfocom.swing.MigLayout;

import javax.swing.JLabel;
import javax.swing.JPanel;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The content of the Moore ⇄ Mealy preview dialog (flow E): the machine before and after side by side, as miniatures
 * of the same size that move together ({@link MachineDiagramViewer#moveTogether}) and take the room the dialog gains or
 * loses first, the gestures that move them in one quiet line under both, the lines of what joins, splits, is added or
 * shifts ({@link MachineKindChangeText}) and the sentence about timing. {@link MachineKindChangeSizing} chooses the
 * miniatures' size for the screen.
 */
final class MachineKindChangePanel {

    /** The name of the line that tells when the output comes (tests find it by it). */
    static final String TIMING_NAME = "machine.kindChange.timing";
    /** The name of the gestures line under the miniatures (tests find it by it). */
    static final String GESTURES_NAME = "machine.kindChange.gestures";
    private static final String SMALL_STYLE = "small";
    /** The texts never give up their height: the miniatures shrink first when the dialog is made smaller. */
    private static final String TEXT_ROW = "spanx, growx, wmin 0, hmin pref";

    /** The panel and its two miniatures, which the dialog sizes. */
    record Parts(JPanel panel, MachineMiniature before, MachineMiniature after) {
        Parts {
            Objects.requireNonNull(panel, "panel");
            Objects.requireNonNull(before, "before");
            Objects.requireNonNull(after, "after");
        }
    }

    private MachineKindChangePanel() {
    }

    static Parts build(KindChangePreview preview, Supplier<ColorScheme> scheme) {
        MachineMiniature before = new MachineMiniature(preview.original(), scheme);
        MachineMiniature after = new MachineMiniature(preview.result(), scheme);
        MachineDiagramViewer.moveTogether(before, after);
        JPanel panel = new JPanel(new MigLayout("wrap 2, insets 8",
                "[grow, fill, sizegroup preview][grow, fill, sizegroup preview]", "[][grow, fill][]"));
        panel.add(caption("machine.kindChange.before", preview.original()));
        panel.add(caption("machine.kindChange.after", preview.result()));
        panel.add(before, "grow, push, wmin 0, hmin 0");
        panel.add(after, "grow, push, wmin 0, hmin 0");
        JLabel gestures = new MutedLabel(Messages.text("machine.viewer.hint"));
        gestures.setName(GESTURES_NAME);
        gestures.putClientProperty("FlatLaf.styleClass", SMALL_STYLE);
        panel.add(gestures, "spanx, wmin 0, hmin pref, gapbottom 6lp");
        for (String line : MachineKindChangeText.lines(preview)) {
            panel.add(new MachineInspectorRows.Hint(line, false), TEXT_ROW);
        }
        MachineInspectorRows.Hint timing =
                new MachineInspectorRows.Hint(MachineKindChangeText.timing(preview.direction()), true);
        timing.setName(TIMING_NAME);
        panel.add(timing, TEXT_ROW + ", gaptop 8lp");
        return new Parts(panel, before, after);
    }

    private static JLabel caption(String key, StateMachine machine) {
        return new JLabel(Messages.format(key, machine.states().size()));
    }
}
