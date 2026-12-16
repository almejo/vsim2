package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.DialogButtons;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The frame of a step-by-step assistant, shared by «Circuito desde tabla de verdad» ({@link KarnaughWizard}) and
 * «Convertir a circuito»: the step bar on top (one toggle per step, «1 Tabla · 2 Mapa · …»), the steps' panels as
 * cards in the middle, and «Atrás» · «Siguiente» · «Crear» · «Cerrar» at the bottom after a status or reason text.
 * <p>
 * The assistant keeps the rules: every move (a click on the bar, «Atrás», «Siguiente») asks its {@code goTo}, which
 * shows the step with {@link #show} or refuses (the bar then keeps the current step chosen). The frame applies the
 * common enable rules ({@link #updateNavigation}): «Crear» is the default button (Enter) on the last step,
 * «Siguiente» before it.
 *
 * @param <S> the steps, in order
 */
public final class StepFrame<S extends Enum<S>> {

    /** The dialog's size at 100 %; it follows the interface size and is cut to the screen. */
    private static final int DIALOG_WIDTH = 1000;
    private static final int DIALOG_HEIGHT = 680;

    private final List<S> steps;
    private final Predicate<S> goTo;
    private final Map<S, JToggleButton> stepButtons;
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final JPanel bar = new JPanel(new MigLayout("insets 8 12 4 12, gap 4"));
    private final JPanel buttonBar = new JPanel(new MigLayout("insets 6 12 10 12, fillx", "[grow, fill][][][][]"));
    private final Action backAction;
    private final Action nextAction;
    private final Action closeAction;
    private final JButton nextButton;
    private final JButton createButton;
    private S step;

    /**
     * @param stepType     the steps' enum; the first constant is shown until {@link #show} says otherwise
     * @param title        a step's title on the bar
     * @param panels       each step's panel
     * @param goTo         shows the step asked for (with {@link #show}) or refuses it (false)
     * @param close        «Cerrar»
     * @param status       what reads left of the buttons (why «Siguiente» is off, «Calculando…»)
     * @param createButton «Crear», which the assistant builds and enables
     */
    public StepFrame(Class<S> stepType, Function<S, String> title, Map<S, ? extends Component> panels,
                     Predicate<S> goTo, Runnable close, Component status, JButton createButton) {
        this.steps = List.of(stepType.getEnumConstants());
        this.goTo = Objects.requireNonNull(goTo, "goTo");
        this.createButton = Objects.requireNonNull(createButton, "createButton");
        this.stepButtons = new EnumMap<>(stepType);
        ButtonGroup barGroup = new ButtonGroup();
        for (S each : steps) {
            JToggleButton button = new JToggleButton(title.apply(each));
            button.addActionListener(event -> barClicked(each));
            barGroup.add(button);
            bar.add(button);
            stepButtons.put(each, button);
            content.add(Objects.requireNonNull(panels.get(each), each.name()), each.name());
        }
        backAction = Actions.of(Messages.text("karnaugh.back"), this::back);
        nextAction = Actions.of(Messages.text("karnaugh.next"), this::next);
        closeAction = Actions.of(Messages.text("karnaugh.close"), close);
        nextButton = new JButton(nextAction);
        buttonBar.add(status, "wmin 0");
        buttonBar.add(new JButton(backAction));
        buttonBar.add(nextButton);
        buttonBar.add(createButton);
        buttonBar.add(new JButton(closeAction), "gapleft 12");
        step = steps.getFirst();
    }

    /** Puts the bar, the steps and the buttons in {@code owner}, a panel with a {@link BorderLayout}. */
    public void layOut(JPanel owner) {
        owner.add(bar, BorderLayout.NORTH);
        owner.add(content, BorderLayout.CENTER);
        owner.add(buttonBar, BorderLayout.SOUTH);
    }

    /** Shows {@code target}'s panel and chooses its toggle; the assistant's {@code goTo} calls it. */
    public void show(S target) {
        step = target;
        cards.show(content, target.name());
        stepButtons.get(target).setSelected(true);
    }

    public S step() {
        return step;
    }

    public boolean onLastStep() {
        return step == steps.getLast();
    }

    /** «Siguiente»: asks for the next step; nothing on the last one. */
    public void next() {
        if (!onLastStep()) {
            goTo.test(steps.get(step.ordinal() + 1));
        }
    }

    /** «Atrás»: asks for the step before; nothing on the first one. */
    public void back() {
        if (step.ordinal() > 0) {
            goTo.test(steps.get(step.ordinal() - 1));
        }
    }

    private void barClicked(S target) {
        if (!goTo.test(target)) {
            stepButtons.get(step).setSelected(true);
        }
    }

    /**
     * «Atrás» and «Siguiente» are off while {@code busy}, at the ends, and «Siguiente» also while the step may not be
     * left ({@code mayGoOn} false); the default button is «Crear» on the last step and «Siguiente» before it.
     */
    public void updateNavigation(boolean busy, boolean mayGoOn) {
        backAction.setEnabled(!busy && step.ordinal() > 0);
        nextAction.setEnabled(!busy && !onLastStep() && mayGoOn);
        JRootPane root = SwingUtilities.getRootPane(bar);
        if (root != null) {
            root.setDefaultButton(onLastStep() ? createButton : nextButton);
        }
    }

    public Action backAction() {
        return backAction;
    }

    public Action nextAction() {
        return nextAction;
    }

    public Action closeAction() {
        return closeAction;
    }

    public JButton nextButton() {
        return nextButton;
    }

    public AbstractButton stepButton(S target) {
        return stepButtons.get(target);
    }

    /** The bar's texts, in order. */
    public List<String> stepTitles() {
        return steps.stream().map(each -> stepButtons.get(each).getText()).toList();
    }

    /** The texts of the buttons at the bottom, in order. */
    public List<String> buttonTexts() {
        List<String> texts = new ArrayList<>();
        for (Component each : buttonBar.getComponents()) {
            if (each instanceof AbstractButton button) {
                texts.add(button.getText());
            }
        }
        return texts;
    }

    /** The assistants' dialog size at the current interface size. */
    public static Dimension dialogSize() {
        return new Dimension(UIScale.scale(DIALOG_WIDTH), UIScale.scale(DIALOG_HEIGHT));
    }

    /**
     * Sizes {@code dialog} like every assistant ({@link #dialogSize}, cut to the screen) and centres it on its parent.
     */
    public static void place(JDialog dialog, Component parent) {
        dialog.setSize(dialogSize());
        DialogButtons.fitToScreen(dialog);
        dialog.setLocationRelativeTo(parent);
    }
}
