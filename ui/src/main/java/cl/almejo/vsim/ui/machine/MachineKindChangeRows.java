package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.MachineKind;
import cl.almejo.vsim.core.machine.MachineKindChange.Direction;
import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Background;
import net.miginfocom.swing.MigLayout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.JButton;
import javax.swing.JPanel;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * «⇄ Pasar a Mealy» and «⇄ Pasar a Moore» under «Tipo» in the machine's properties (spec §1, flow E): the one that
 * applies to the machine, both when it is mixed. A click computes the change off the EDT (a machine with many inputs
 * can take seconds), shows what it would do in a preview dialog and, on Aceptar, makes it one undo step. Refused while
 * the machine is tested, in this view or another (the buttons are disabled and a request says why): the draft is not
 * the circuit's machine.
 */
final class MachineKindChangeRows extends JPanel {

    private static final Logger LOGGER = LoggerFactory.getLogger(MachineKindChangeRows.class);
    private static final long serialVersionUID = 1L;
    /** The buttons' component names (tests find them by them). */
    static final String TO_MEALY_NAME = "machine.kindChange.toMealy";
    static final String TO_MOORE_NAME = "machine.kindChange.toMoore";
    private static final String REFUSED_TESTING = "machine.kindChange.refusedTesting";

    private final transient MachineCanvas canvas;
    private final transient Consumer<String> notices;
    private final transient Background background;
    private final JButton toMealy = new JButton(Messages.text("machine.kindChange.toMealy"));
    private final JButton toMoore = new JButton(Messages.text("machine.kindChange.toMoore"));
    private transient MachineKindChangeQuestions questions;
    private boolean testing;
    private boolean busy;

    /** @param notices the status line, which says why a change was refused or did nothing */
    MachineKindChangeRows(MachineCanvas canvas, Consumer<String> notices, Background background) {
        super(new MigLayout("insets 0, hidemode 3, wrap"));
        this.canvas = Objects.requireNonNull(canvas, "canvas");
        this.notices = Objects.requireNonNull(notices, "notices");
        this.background = Objects.requireNonNull(background, "background");
        this.questions = MachineKindChangeQuestions.dialog(canvas::colours);
        setOpaque(false);
        toMealy.setName(TO_MEALY_NAME);
        toMoore.setName(TO_MOORE_NAME);
        toMealy.addActionListener(event -> request(Direction.TO_MEALY));
        toMoore.addActionListener(event -> request(Direction.TO_MOORE));
        add(toMealy, "growx");
        add(toMoore, "growx");
        refresh();
    }

    JButton toMealyButton() {
        return toMealy;
    }

    JButton toMooreButton() {
        return toMoore;
    }

    /** Shows the preview through {@code replacement} from now on (tests answer without a dialog). */
    void askWith(MachineKindChangeQuestions replacement) {
        questions = Objects.requireNonNull(replacement, "replacement");
    }

    /** The test mode started or ended: the buttons are disabled while it runs, and say why. */
    void testingChanged(boolean nowTesting) {
        testing = nowTesting;
        refresh();
    }

    /** Shows the button(s) that apply to the machine now, and whether they can be pressed. */
    void refresh() {
        MachineKind kind = canvas.machine().map(MachineKind::of).orElse(MachineKind.of(StateMachine.initial()));
        boolean noOutputs = !kind.hasOutputs();
        toMealy.setVisible(kind.moore() || noOutputs);
        toMoore.setVisible(kind.mealy());
        boolean free = !tested() && !busy;
        toMealy.setEnabled(free && !noOutputs);
        toMoore.setEnabled(free);
        toMealy.setToolTipText(tooltip(noOutputs ? "machine.kind.none" : "machine.kindChange.toMealy.tooltip"));
        toMoore.setToolTipText(tooltip("machine.kindChange.toMoore.tooltip"));
    }

    private String tooltip(String key) {
        return Messages.text(tested() ? REFUSED_TESTING : key);
    }

    /** Whether the machine is tested here (told by {@link #testingChanged}) or in another view. */
    private boolean tested() {
        return testing || MachineTestsUnderWay.isTested(canvas.place(), canvas.definitionId());
    }

    /**
     * Starts the change {@code direction}, toward Mealy or Moore: computes the preview, asks, applies. Says why when it
     * is refused (the test mode); nothing when one is running already.
     */
    void request(Direction direction) {
        if (tested()) {
            notices.accept(Messages.text(REFUSED_TESTING));
            return;
        }
        Optional<StateMachine> machine = canvas.machine();
        if (busy || machine.isEmpty()) {
            return;
        }
        busy = true;
        refresh();
        StateMachine original = machine.get();
        background.run(() -> direction.preview(original, MachineDiagramGeometry::reachOf), this::previewed,
                this::failed);
    }

    /** On the EDT: the preview is ready. */
    private void previewed(KindChangePreview preview) {
        busy = false;
        refresh();
        if (tested()) {
            notices.accept(Messages.text(REFUSED_TESTING));
            return;
        }
        if (!preview.changes()) {
            notices.accept(Messages.text(switch (preview.direction()) {
                case TO_MEALY -> "machine.kindChange.nothing.toMealy";
                case TO_MOORE -> "machine.kindChange.nothing.toMoore";
            }));
            return;
        }
        if (questions.accept(this, preview)) {
            apply(preview);
        }
    }

    /** One undo step; nothing when the machine is no longer the one the preview was made for. */
    private void apply(KindChangePreview preview) {
        boolean refused = tested();
        boolean changed = !refused && canvas.edit(current ->
                current.equals(preview.original()) ? preview.result() : current);
        if (!changed) {
            notices.accept(Messages.text(refused ? REFUSED_TESTING : "machine.kindChange.stale"));
        }
        refresh();
    }

    private void failed(Throwable failure) {
        LOGGER.error("Could not compute the change of kind of the machine", failure);
        busy = false;
        refresh();
        notices.accept(Messages.text("machine.kindChange.failed"));
    }
}
