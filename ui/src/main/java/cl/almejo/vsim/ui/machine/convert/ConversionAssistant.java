package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.StepFrame;
import cl.almejo.vsim.ui.panels.DialogButtons;
import cl.almejo.vsim.ui.panels.ModalDialogs;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.theme.ReadableColors;

import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * «Convertir a circuito» (hito 5, the mockup of 2026-11-24): five steps like the Karnaugh assistant's — «1 Diagrama ·
 * 2 Código de estados · 3 Tabla de transición · 4 Ecuaciones · 5 Crear» — with «Atrás» · «Siguiente» · «Crear» ·
 * «Cerrar». Every step shows the {@link ConversionAssistantModel}, so a choice in step 2 or 5 changes the others.
 * «Crear» hands the new component to the caller ({@code creator}), which puts it in the circuit in one undo step, and
 * closes. The window never scrolls as a whole: each step scrolls inside its own area, under the step bar and above
 * the buttons. The panel is shown by {@link #showDialog}, reached through an {@link Opener} so tests never show it.
 */
public final class ConversionAssistant extends JPanel {

    /** The five steps, in order. */
    public enum Step {
        DIAGRAM("machine.convert.step.diagram"),
        CODES("machine.convert.step.codes"),
        TABLE("machine.convert.step.table"),
        EQUATIONS("machine.convert.step.equations"),
        CREATE("machine.convert.step.create");

        private final String titleKey;

        Step(String titleKey) {
            this.titleKey = titleKey;
        }

        public String title() {
            return Messages.text(titleKey);
        }
    }

    /** Shows an assistant to the user; the real one opens {@link #showDialog}. */
    @FunctionalInterface
    public interface Opener {
        void open(Component parent, ConversionAssistant assistant);

        static Opener dialog() {
            return ConversionAssistant::showDialog;
        }
    }

    private final ConversionAssistantModel model;
    private final Consumer<ComponentDefinition> creator;
    private final DiagramStep diagramStep;
    private final CodesStep codesStep;
    private final TableStep tableStep;
    private final EquationsStep equationsStep;
    private final CreateStep createStep;
    private final JLabel status = new JLabel() {
        @Override
        public Color getForeground() {
            return ReadableColors.mutedText();
        }
    };
    private final Action createAction;
    private final StepFrame<Step> frame;
    private Runnable onClose = () -> { };

    /**
     * @param creator    puts the new component in the circuit (one undo step)
     * @param scheme     the diagram's colours, read at each paint
     * @param animations Preferencias ▸ «Animaciones», asked by the maps
     */
    public ConversionAssistant(ConversionAssistantModel model, Consumer<ComponentDefinition> creator,
                               Supplier<ColorScheme> scheme, BooleanSupplier animations) {
        super(new BorderLayout());
        this.model = model;
        this.creator = creator;
        diagramStep = new DiagramStep(model.machine(), scheme);
        codesStep = new CodesStep(model, scheme);
        tableStep = new TableStep(model, () -> show(Step.EQUATIONS));
        equationsStep = new EquationsStep(model, animations);
        createStep = new CreateStep(model);
        // each step scrolls by itself, so the step bar and the buttons never leave the window
        Map<Step, Component> panels = Map.of(Step.DIAGRAM, DialogButtons.scrolling(diagramStep),
                Step.CODES, DialogButtons.scrolling(codesStep), Step.TABLE, DialogButtons.scrolling(tableStep),
                Step.EQUATIONS, DialogButtons.scrolling(equationsStep), Step.CREATE,
                DialogButtons.scrolling(createStep));

        createAction = Actions.of(Messages.text("machine.convert.create"), this::create);
        Actions.disabledBecause(createAction, this::whyNotCreate);
        frame = new StepFrame<>(Step.class, Step::title, panels, this::goTo, this::close, status,
                new JButton(createAction));
        frame.layOut(this);
        model.addListener(this::modelChanged);
        show(Step.DIAGRAM);
    }

    public ConversionAssistantModel model() {
        return model;
    }

    public Step step() {
        return frame.step();
    }

    /** Shows {@code target}. */
    public void show(Step target) {
        frame.show(target);
        refresh();
    }

    /** Every step can be reached at any time: the model always has something to show. */
    private boolean goTo(Step target) {
        show(target);
        return true;
    }

    public void next() {
        frame.next();
    }

    public void back() {
        frame.back();
    }

    /** «Crear»: hands the component over and closes; nothing while it cannot be made. */
    public void create() {
        model.definitionToCreate().ifPresent(definition -> {
            creator.accept(definition);
            onClose.run();
        });
    }

    /** «Cerrar», Esc and the close box: nothing is lost but the choices. */
    public void close() {
        onClose.run();
    }

    /** What closing does (the dialog disposes itself). */
    public void setOnClose(Runnable action) {
        onClose = action;
    }

    private void modelChanged() {
        refresh();
    }

    private void refresh() {
        codesStep.refresh();
        tableStep.refresh();
        equationsStep.refresh();
        createStep.refresh();
        frame.updateNavigation(false, true);
        createAction.setEnabled(frame.step() == Step.CREATE && model.canCreate());
        status.setText(model.working() ? Messages.text("machine.convert.working") : "");
    }

    /** Why «Crear» is off: not on step 5, still working, the name, or the code cannot be built. */
    private String whyNotCreate() {
        if (frame.step() != Step.CREATE) {
            return Messages.text("machine.convert.createOnLastStep");
        }
        if (model.working()) {
            return Messages.text("machine.convert.working");
        }
        return model.nameProblem().orElseGet(() -> Messages.text("machine.convert.check.error"));
    }

    /** The texts of the step bar (tests). */
    List<String> stepTitles() {
        return frame.stepTitles();
    }

    DiagramStep diagramStep() {
        return diagramStep;
    }

    CodesStep codesStep() {
        return codesStep;
    }

    TableStep tableStep() {
        return tableStep;
    }

    EquationsStep equationsStep() {
        return equationsStep;
    }

    CreateStep createStep() {
        return createStep;
    }

    Action createAction() {
        return createAction;
    }

    /**
     * Shows {@code assistant} in a large dialog over {@code parent}'s window; «Cerrar», Esc and the close box close it.
     */
    public static void showDialog(Component parent, ConversionAssistant assistant) {
        JDialog dialog = ModalDialogs.over(parent, ConversionTexts.title(assistant.model().machineName()),
                Dialog.ModalityType.DOCUMENT_MODAL, assistant::close);
        dialog.setContentPane(assistant); // the steps scroll inside; the bar and the buttons stay
        assistant.setOnClose(dialog::dispose);
        assistant.refresh();
        StepFrame.place(dialog, parent);
        dialog.setVisible(true);
    }
}
