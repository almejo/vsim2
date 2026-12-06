package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.FlipFlopKind;
import cl.almejo.vsim.core.machine.convert.StateEncoding;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Background;
import cl.almejo.vsim.ui.machine.MachineFixtures;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.core.bundled.BundledExamples;
import cl.almejo.vsim.core.io.CircuitFormatException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** «Convertir a circuito», step by step, on the mockup's «Detector 11». */
class ConversionAssistantTest {

    private final List<ComponentDefinition> created = new ArrayList<>();

    @BeforeEach
    void spanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private ConversionAssistant assistant(StateMachine machine) {
        ConversionAssistantModel model = new ConversionAssistantModel(machine, "Detector 11", "circuito-1",
                "Detector 11 · circuito", name -> name.isBlank() ? Optional.of("Escribe un nombre") : Optional.empty(),
                StandardComponentTypes.registry(), Background.inline());
        return new ConversionAssistant(model, created::add, () -> ColorScheme.LIGHT, () -> false);
    }

    @Test
    void stepOneSaysWhatTheMachineHas() {
        ConversionAssistant assistant = assistant(MachineFixtures.detector());

        assertThat(assistant.stepTitles()).containsExactly("1 Diagrama", "2 Código de estados",
                "3 Tabla de transición", "4 Ecuaciones", "5 Crear");
        assertThat(assistant.step()).isEqualTo(ConversionAssistant.Step.DIAGRAM);
        assertThat(assistant.diagramStep().texts()).contains("Entradas: x",
                "Salidas: Z (Moore: dependen solo del estado)", "Reloj: CLK, flanco de bajada",
                "RST vuelve a «S0» al tiro, sin esperar el reloj.");
    }

    @Test
    void stepFourIsCalledEquationsInEnglishToo() {
        Messages.initialize(Locale.ENGLISH);

        assertThat(ConversionAssistant.Step.EQUATIONS.title()).isEqualTo("4 Equations");
    }

    @Test
    void stepTwoShowsTheThreeCodesWithTheirCostsAndGrayIsTheCheapest() {
        ConversionAssistant assistant = assistant(MachineFixtures.detector());

        String gray = assistant.codesStep().card(StateEncoding.GRAY).getText();
        String oneHot = assistant.codesStep().card(StateEncoding.ONE_HOT).getText();

        assertThat(gray).contains("Gray", "la más barata", "S0 = 00 · S1 = 01 · S2 = 11",
                "2 flip-flops · 1 compuerta");
        assertThat(oneHot).contains("S0 = 000 · S1 = 110 · S2 = 101", "3 flip-flops · 5 compuertas");
        assertThat(assistant.codesStep().card(StateEncoding.GRAY).isSelected()).isTrue();
    }

    @Test
    void aCodeThatCannotBeBuiltIsDisabledWithItsReasonAndOneFlipFlopPerStateIsTaken() {
        ConversionAssistant assistant = assistant(bigMachine());

        assertThat(assistant.codesStep().card(StateEncoding.BINARY).isEnabled()).isFalse();
        assertThat(assistant.codesStep().card(StateEncoding.BINARY).getToolTipText())
                .isEqualTo(Messages.text("machine.convert.unavailable.tooManyVariables"));
        assertThat(assistant.model().options().encoding()).isEqualTo(StateEncoding.ONE_HOT);
        assertThat(assistant.codesStep().card(StateEncoding.ONE_HOT).isEnabled()).isTrue();
    }

    @Test
    void stepThreeListsEveryCodeWithTheUnusedOneAsNoImporta() {
        ConversionAssistant assistant = assistant(MachineFixtures.detector());
        assistant.show(ConversionAssistant.Step.TABLE);

        TransitionTableModel table = (TransitionTableModel) assistant.tableStep().table().getModel();

        assertThat(table.getRowCount()).isEqualTo(8);
        assertThat(columns(table)).containsExactly("estado", "Q1", "Q0", "x", "próximo", "Q1⁺", "Q0⁺", "Z");
        assertThat(row(table, 3)).containsExactly("S1", "0", "1", "1", "S2", "1", "1", "0");
        assertThat(row(table, 4)).containsExactly("no se usa", "1", "0", "0", "—", "X", "X", "X");
        assertThat(assistant.tableStep().noteText()).contains("El código 10 no es de ningún estado");
    }

    @Test
    void withJkFlipFlopsTheTableAddsTheJAndKOfEveryBit() {
        ConversionAssistant assistant = assistant(MachineFixtures.detector());

        assistant.model().chooseFlipFlops(FlipFlopKind.JK);

        assertThat(columns((TransitionTableModel) assistant.tableStep().table().getModel()))
                .containsSubsequence("Q0⁺", "J1", "K1", "J0", "K0", "Z");
    }

    @Test
    void stepFourShowsTheMapsForGrayAndTheArrowsInWordsForOneFlipFlopPerState() {
        ConversionAssistant assistant = assistant(MachineFixtures.detector());
        assertThat(assistant.equationsStep().showsMaps()).isTrue();

        assistant.model().chooseEncoding(StateEncoding.ONE_HOT);

        assertThat(assistant.equationsStep().showsMaps()).isFalse();
        assertThat(assistant.equationsStep().texts()).contains("DS1", "Llegan a «S1»: desde «S0» con x.", "DS1 = QS0'·x",
                "«Z» vale 1: en «S2».", "Z = QS2");
        assertThat(assistant.equationsStep().texts()).anyMatch(text -> text.startsWith(
                "El flip-flop de «S0» guarda el negado, para que el circuito parta en «S0» al encender"));
    }

    @Test
    void stepFiveSaysWhatIsMadeAndThatVsimCheckedIt() {
        ConversionAssistant assistant = assistant(MachineFixtures.detector());
        assistant.show(ConversionAssistant.Step.CREATE);

        assertThat(assistant.createStep().createdLines()).containsExactly("2 × flip-flop D, con CLR = RST",
                "Compuertas: 1 AND (1 compuerta)");
        assertThat(assistant.createStep().pinNames()).containsExactly("CLK", "RST", "x", "Z");
        assertThat(assistant.createStep().checkText()).isEqualTo("✓ El circuito hace lo mismo que la máquina: VSim "
                + "probó los 3 estados con cada entrada, con RST y al encender.");
        assertThat(assistant.createAction().isEnabled()).isTrue();
    }

    @Test
    void createHandsOverTheComponentWithTheTypedNameAndABadNameStopsIt() {
        ConversionAssistant assistant = assistant(MachineFixtures.detector());
        assistant.show(ConversionAssistant.Step.CREATE);

        assistant.createStep().nameField().setText(" ");
        assertThat(assistant.createAction().isEnabled()).isFalse();
        assistant.createStep().nameField().setText("Mi detector");
        assistant.create();

        assertThat(created).singleElement().satisfies(definition -> {
            assertThat(definition.name()).isEqualTo("Mi detector");
            assertThat(definition.id()).isEqualTo("circuito-1");
            assertThat(definition.machine()).isEmpty();
        });
    }

    @Test
    void createIsOffBeforeTheLastStep() {
        ConversionAssistant assistant = assistant(MachineFixtures.detector());

        assertThat(assistant.createAction().isEnabled()).isFalse();
    }

    private static List<String> columns(TransitionTableModel table) {
        List<String> names = new ArrayList<>();
        for (int column = 0; column < table.getColumnCount(); column++) {
            names.add(table.getColumnName(column));
        }
        return names;
    }

    private static List<Object> row(TransitionTableModel table, int row) {
        List<Object> cells = new ArrayList<>();
        for (int column = 0; column < table.getColumnCount(); column++) {
            cells.add(table.getValueAt(row, column));
        }
        return cells;
    }

    /** 40 states in a ring, each read by its own one of 7 inputs: 6 state bits and 7 inputs, too many for a table. */
    /** Two states (one state bit) and ten inputs: the table has 2,048 rows, the condition is long. */
    private static StateMachine tenInputsMachine() {
        List<String> inputs = new ArrayList<>();
        for (int input = 0; input < 10; input++) {
            inputs.add("s" + input);
        }
        List<MachineState> states = List.of(
                new MachineState("a", "A", new DiagramPoint(0, 0), List.of()),
                new MachineState("b", "B", new DiagramPoint(160, 0), List.of(new OutputAssignment("Z", true))));
        List<MachineTransition> arrows = List.of(
                new MachineTransition("t1", "a", "b", String.join("+", inputs), List.of()),
                new MachineTransition("t2", "b", "a", "", List.of()));
        return new StateMachine(states, arrows, Optional.of("a"), inputs, List.of("Z"), false, false,
                StateMachine.EDGE_FALLING, List.of());
    }

    @Test
    void aTableTooLongToListShowsAWarningBannerInsteadOfTheEmptyGridAndItsButtonOpensTheEquations() {
        ConversionAssistant assistant = assistant(tenInputsMachine());
        assistant.show(ConversionAssistant.Step.TABLE);

        TableStep step = assistant.tableStep();

        assertThat(step.warningBanner().isVisible()).isTrue();
        assertThat(step.noteText()).contains("⚠", "filas", "ecuaciones");
        assertThat(step.tableScroll().isVisible()).isFalse();
        step.equationsButton().doClick(0);
        assertThat(assistant.step()).isEqualTo(ConversionAssistant.Step.EQUATIONS);
    }

    @Test
    void aTableThatIsListedShowsTheGridAndNoBanner() {
        ConversionAssistant assistant = assistant(MachineFixtures.detector());
        assistant.show(ConversionAssistant.Step.TABLE);

        assertThat(assistant.tableStep().warningBanner().isVisible()).isFalse();
        assertThat(assistant.tableStep().tableScroll().isVisible()).isTrue();
    }

    private static StateMachine example(String exampleId) throws CircuitFormatException {
        return BundledExamples.open(exampleId, StandardComponentTypes.registry()).definitions().stream()
                .flatMap(definition -> definition.machine().stream()).findFirst().orElseThrow();
    }

    /** What Swing does when a window is shown, without showing it: every container laid out, top down. */
    private static void layOut(Component component) {
        if (component instanceof Container container) {
            container.invalidate();
            container.doLayout();
            if (container instanceof StepArea) {
                return; // lays its step out by itself
            }
            for (Component child : container.getComponents()) {
                layOut(child);
            }
        }
    }

    /** The step on show: the visible {@link StepArea}. */
    private static Optional<StepArea> shownArea(Component component) {
        if (!component.isVisible()) {
            return Optional.empty();
        }
        if (component instanceof StepArea area) {
            return Optional.of(area);
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                Optional<StepArea> found = shownArea(child);
                if (found.isPresent()) {
                    return found;
                }
            }
        }
        return Optional.empty();
    }

    /**
     * What is wrong with the laid out {@code component} inside {@code area}: a part outside the area, or a text whose
     * lines do not fit its height. The inside of a scroll pane (a list by nature) is its own business.
     */
    private static void problems(Component component, Rectangle area, Point origin, List<String> found) {
        if (!component.isVisible() || component instanceof JScrollPane) {
            return;
        }
        Rectangle bounds = new Rectangle(origin.x + component.getX(), origin.y + component.getY(),
                component.getWidth(), component.getHeight());
        if (!area.contains(bounds)) {
            found.add(component.getClass().getSimpleName() + " outside: " + bounds + " in " + area);
        }
        if (component instanceof JTextArea text && text.getHeight() < text.getPreferredSize().height) {
            found.add("text cut: " + text.getHeight() + " < " + text.getPreferredSize().height + " "
                    + text.getText().substring(0, Math.min(30, text.getText().length())));
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                problems(child, area, bounds.getLocation(), found);
            }
        }
    }

    @Test
    void everyStepFitsItsAreaAtTheDialogSizeAndAtASmallScreenWhateverTheMachine()
            throws CircuitFormatException {
        List<StateMachine> machines = List.of(MachineFixtures.detector(), example("semaforo"), example("porton"),
                example("cerradura"), tenInputsMachine(), bigMachine());
        for (Dimension size : List.of(new Dimension(1000, 680), new Dimension(1366, 700))) {
            for (StateMachine machine : machines) {
                ConversionAssistant assistant = assistant(machine);
                assistant.setSize(size);
                for (ConversionAssistant.Step step : ConversionAssistant.Step.values()) {
                    assistant.show(step);
                    layOut(assistant);
                    StepArea area = shownArea(assistant).orElseThrow();
                    List<String> found = new ArrayList<>();
                    problems(area, new Rectangle(0, 0, area.getWidth(), area.getHeight()),
                            new Point(-area.getX(), -area.getY()), found);
                    assertThat(found).as("%s at %s with %s states", step, size, machine.states().size()).isEmpty();
                }
            }
        }
    }

    private static StateMachine bigMachine() {
        int stateCount = 40;
        int inputCount = 7;
        List<MachineState> states = new ArrayList<>();
        List<MachineTransition> arrows = new ArrayList<>();
        List<String> inputs = new ArrayList<>();
        for (int input = 0; input < inputCount; input++) {
            inputs.add("a" + input);
        }
        for (int state = 0; state < stateCount; state++) {
            List<OutputAssignment> outputs = state == stateCount - 1 ? List.of(new OutputAssignment("Z", true))
                    : List.of();
            states.add(new MachineState("r" + state, "R" + state, new DiagramPoint(state * 100, 0), outputs));
            arrows.add(new MachineTransition("t" + state, "r" + state, "r" + ((state + 1) % stateCount),
                    inputs.get(state % inputCount), List.of()));
        }
        return new StateMachine(states, arrows, Optional.of("r0"), inputs, List.of("Z"), false, false,
                StateMachine.EDGE_FALLING, List.of());
    }
}
