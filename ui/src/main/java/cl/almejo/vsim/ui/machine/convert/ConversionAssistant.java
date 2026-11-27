package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.DialogButtons;
import cl.almejo.vsim.ui.panels.ModalDialogs;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.theme.ReadableColors;
import net.miginfocom.swing.MigLayout;

import javax.swing.Action;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JToggleButton;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * «Convertir a circuito» (hito 5, the mockup of 2026-11-24): five steps like the Karnaugh assistant's — «1 Diagrama ·
 * 2 Código de estados · 3 Tabla de transición · 4 Mapas · 5 Crear» — with «Atrás» · «Siguiente» · «Crear» ·
 * «Cerrar». Every step shows the {@link ConversionAssistantModel}, so a choice in step 2 or 5 changes the others.
 * «Crear» hands the new component to the caller ({@code creator}), which puts it in the circuit in one undo step, and
 * closes. The panel is shown by {@link #showDialog}, reached through an {@link Opener} so tests never show it.
 */
public final class ConversionAssistant extends JPanel {

    /** The five steps, in order. */
    public enum Step {
        DIAGRAM("machine.convert.step.diagram"),
        CODES("machine.convert.step.codes"),
        TABLE("machine.convert.step.table"),
        MAPS("machine.convert.step.maps"),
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

    private static final Dimension DIALOG_SIZE = new Dimension(1000, 680);

    private final ConversionAssistantModel model;
    private final Consumer<ComponentDefinition> creator;
    private final DiagramStep diagramStep;
    private final CodesStep codesStep;
    private final TableStep tableStep;
    private final MapsStep mapsStep;
    private final CreateStep createStep;
    private final Map<Step, JToggleButton> stepButtons = new EnumMap<>(Step.class);
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final JLabel status = new JLabel() {
        @Override
        public Color getForeground() {
            return ReadableColors.mutedText();
        }
    };
    private final Action backAction;
    private final Action nextAction;
    private final Action createAction;
    private final Action closeAction;
    private final JButton nextButton;
    private final JButton createButton;
    private Runnable onClose = () -> { };
    private Step step = Step.DIAGRAM;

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
        tableStep = new TableStep(model);
        mapsStep = new MapsStep(model, animations);
        createStep = new CreateStep(model);
        Map<Step, Component> panels = Map.of(Step.DIAGRAM, diagramStep, Step.CODES, codesStep, Step.TABLE, tableStep,
                Step.MAPS, mapsStep, Step.CREATE, createStep);

        JPanel bar = new JPanel(new MigLayout("insets 8 12 4 12, gap 4"));
        ButtonGroup barGroup = new ButtonGroup();
        for (Step each : Step.values()) {
            JToggleButton button = new JToggleButton(each.title());
            button.addActionListener(event -> show(each));
            barGroup.add(button);
            bar.add(button);
            stepButtons.put(each, button);
            content.add(panels.get(each), each.name());
        }
        backAction = Actions.of(Messages.text("karnaugh.back"), this::back);
        nextAction = Actions.of(Messages.text("karnaugh.next"), this::next);
        createAction = Actions.of(Messages.text("machine.convert.create"), this::create);
        Actions.disabledBecause(createAction, this::whyNotCreate);
        closeAction = Actions.of(Messages.text("karnaugh.close"), this::close);
        nextButton = new JButton(nextAction);
        createButton = new JButton(createAction);
        JPanel buttons = new JPanel(new MigLayout("insets 6 12 10 12, fillx", "[grow, fill][][][][]"));
        buttons.add(status, "wmin 0");
        buttons.add(new JButton(backAction));
        buttons.add(nextButton);
        buttons.add(createButton);
        buttons.add(new JButton(closeAction), "gapleft 12");
        add(bar, BorderLayout.NORTH);
        add(content, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        model.addListener(this::modelChanged);
        show(Step.DIAGRAM);
    }

    public ConversionAssistantModel model() {
        return model;
    }

    public Step step() {
        return step;
    }

    /** Shows {@code target}. */
    public void show(Step target) {
        step = target;
        cards.show(content, target.name());
        stepButtons.get(target).setSelected(true);
        refresh();
    }

    public void next() {
        if (step.ordinal() < Step.values().length - 1) {
            show(Step.values()[step.ordinal() + 1]);
        }
    }

    public void back() {
        if (step.ordinal() > 0) {
            show(Step.values()[step.ordinal() - 1]);
        }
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
        mapsStep.refresh();
        createStep.refresh();
        backAction.setEnabled(step.ordinal() > 0);
        nextAction.setEnabled(step.ordinal() < Step.values().length - 1);
        createAction.setEnabled(step == Step.CREATE && model.canCreate());
        status.setText(model.working() ? Messages.text("machine.convert.working") : "");
        JRootPane root = getRootPane();
        if (root != null) {
            root.setDefaultButton(step == Step.CREATE ? createButton : nextButton);
        }
    }

    /** Why «Crear» is off: not on step 5, still working, the name, or the code cannot be built. */
    private String whyNotCreate() {
        if (step != Step.CREATE) {
            return Messages.text("machine.convert.createOnLastStep");
        }
        if (model.working()) {
            return Messages.text("machine.convert.working");
        }
        return model.nameProblem().orElseGet(() -> Messages.text("machine.convert.check.error"));
    }

    /** The texts of the step bar (tests). */
    List<String> stepTitles() {
        return stepButtons.values().stream().map(JToggleButton::getText).toList();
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

    MapsStep mapsStep() {
        return mapsStep;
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
        dialog.setContentPane(DialogButtons.scrolling(assistant));
        assistant.setOnClose(dialog::dispose);
        assistant.refresh();
        dialog.setSize(DIALOG_SIZE);
        DialogButtons.fitToScreen(dialog);
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }
}
