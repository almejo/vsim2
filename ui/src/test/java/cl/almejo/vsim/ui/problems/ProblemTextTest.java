package cl.almejo.vsim.ui.problems;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.simulation.DisplayBusOverride;
import cl.almejo.vsim.core.simulation.DriverRef;
import cl.almejo.vsim.core.simulation.FlatPinRef;
import cl.almejo.vsim.core.simulation.Cpu6502Problem;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;
import cl.almejo.vsim.core.simulation.GameBoySoundProblem;
import cl.almejo.vsim.core.simulation.GameBoySystemProblem;
import cl.almejo.vsim.core.simulation.GameBoyVideoProblem;
import cl.almejo.vsim.core.simulation.Problem;
import cl.almejo.vsim.core.simulation.ShortCircuit;
import cl.almejo.vsim.core.simulation.TunnelProblem;
import cl.almejo.vsim.core.simulation.WidthMismatch;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.core.simulation.ConnectivityProblem;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.tree.CircuitTreeModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ProblemTextTest {

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final CircuitDocument document = new CircuitDocument();
    private final Component andGate = place(StandardComponentTypes.AND, 0, 0, "U3");
    private final Component notGate = place(StandardComponentTypes.BUFFER, 10, 0, "",
            Map.of(StandardComponentTypes.NEGATE, true));

    @Test
    void anUnsupportedDrawingIsToldWithTheComponentNameInSpanishAndEnglish() {
        document.putDefinition(new ComponentDefinition("dibujo", "Dibujo", "", new GridSize(4, 4), List.of(),
                new CircuitFragment(List.of(), List.of(), List.of())));
        ConnectivityProblem problem = new ConnectivityProblem("drawing:dibujo", "c9", -1, GridPoint.ORIGIN,
                ConnectivityProblem.Cause.UNSUPPORTED_DRAWING);

        assertThat(ProblemText.describe(problem, document, registry)).isEqualTo(
                "El dibujo de «Dibujo» usa un trazo que VSim no puede leer; se muestra la caja por omisión");
        Messages.initialize(Locale.ENGLISH);
        assertThat(ProblemText.describe(problem, document, registry)).doesNotContain("problem.unsupportedDrawing")
                .contains("Dibujo");
    }

    @Test
    void aStoppedGameBoyCoreIsToldWithItsNameAndTheAddressInSpanishAndEnglish() {
        Component core = place(StandardComponentTypes.GAME_BOY_CORE, 0, 20, "CPU");
        GameBoyCoreProblem problem = GameBoyCoreProblem.of(core.id().value(),
                GameBoyCoreProblem.Cause.UNANSWERED_READ, 0x1234);

        assertThat(ProblemText.describe(problem, document, registry)).isEqualTo("CPU: se detuvo porque nadie "
                + "respondió a su lectura en 1234 (DI en Z). RST = 1 en un flanco lo hace partir de nuevo");
        Messages.initialize(Locale.ENGLISH);
        assertThat(ProblemText.describe(problem, document, registry)).contains("CPU", "1234", "nobody answered");
    }

    @Test
    void everyCauseOfAGameBoyVideoHasItsOwnTextWithTheNameAndTheAddressInBothLanguages() {
        Component video = place(StandardComponentTypes.GAME_BOY_VIDEO, 0, 20, "PPU");
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            List<String> texts = new ArrayList<>();
            for (GameBoyVideoProblem.Cause cause : GameBoyVideoProblem.Cause.values()) {
                texts.add(ProblemText.describe(GameBoyVideoProblem.of(video.id().value(), cause, 0x8123), document,
                        registry));
            }
            assertThat(texts).doesNotHaveDuplicates().allMatch(text -> text.startsWith("PPU")
                    && text.contains("8123") && !text.contains("gameBoyVideo."));
        }
    }

    @Test
    void everyCauseOfAGameBoySystemHasItsOwnTextWithTheNameInBothLanguages() {
        Component system = place(StandardComponentTypes.GAME_BOY_SYSTEM, 0, 20, "SYS");
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            List<String> texts = new ArrayList<>();
            for (GameBoySystemProblem.Cause cause : GameBoySystemProblem.Cause.values()) {
                texts.add(ProblemText.describe(GameBoySystemProblem.of(system.id().value(), cause), document,
                        registry));
            }
            assertThat(texts).doesNotHaveDuplicates().allMatch(text -> text.startsWith("SYS")
                    && !text.contains("gameBoySystem."));
        }
    }

    @Test
    void everyCauseOfAGameBoySoundHasItsOwnTextWithTheNameInBothLanguages() {
        Component sound = place(StandardComponentTypes.GAME_BOY_SOUND, 0, 20, "SND");
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            List<String> texts = new ArrayList<>();
            for (GameBoySoundProblem.Cause cause : GameBoySoundProblem.Cause.values()) {
                texts.add(ProblemText.describe(GameBoySoundProblem.of(sound.id().value(), cause), document,
                        registry));
            }
            assertThat(texts).doesNotHaveDuplicates().allMatch(text -> text.startsWith("SND")
                    && !text.contains("gameBoySound."));
        }
    }

    @Test
    void everyCauseOfAGameBoyCoreHasItsOwnTextInBothLanguages() {
        Component core = place(StandardComponentTypes.GAME_BOY_CORE, 0, 20, "CPU");
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            List<String> texts = new ArrayList<>();
            for (GameBoyCoreProblem.Cause cause : GameBoyCoreProblem.Cause.values()) {
                texts.add(ProblemText.describe(GameBoyCoreProblem.of(core.id().value(), cause, 0x40), document,
                        registry));
            }
            assertThat(texts).doesNotHaveDuplicates().allMatch(text -> text.startsWith("CPU")
                    && !text.contains("gameBoyCore."));
        }
    }

    @Test
    void everyCauseOfA6502HasItsOwnTextWithItsNameInBothLanguages() {
        Component cpu = place(StandardComponentTypes.CPU_6502, 0, 20, "CPU");
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            List<String> texts = new ArrayList<>();
            for (Cpu6502Problem.Cause cause : Cpu6502Problem.Cause.values()) {
                texts.add(ProblemText.describe(Cpu6502Problem.at(cpu.id().value(), cause, 0x9000), document,
                        registry));
            }
            assertThat(texts).doesNotHaveDuplicates().allMatch(text -> text.startsWith("CPU: ")
                    && text.contains("9000") && !text.contains("cpu6502."));
            assertThat(ProblemText.describe(Cpu6502Problem.ofInput(cpu.id().value(),
                    Cpu6502Problem.Cause.LOOSE_INPUT, "RDY"), document, registry)).startsWith("CPU: RDY ");
        }
    }

    @Test
    void aStopped6502SortsBeforeItsWarnings() {
        Cpu6502Problem error = Cpu6502Problem.at("c1", Cpu6502Problem.Cause.UNDEFINED_READ, 0);
        Cpu6502Problem warning = Cpu6502Problem.ofInput("c1", Cpu6502Problem.Cause.LOOSE_INPUT, "RDY");

        assertThat(ProblemText.ordered(List.of(warning, error))).containsExactly(error, warning);
    }

    @Test
    void aStoppedCoreSortsBeforeItsWarnings() {
        GameBoyCoreProblem error = GameBoyCoreProblem.of("c1", GameBoyCoreProblem.Cause.ILLEGAL_OPCODE, 0);
        GameBoyCoreProblem warning = GameBoyCoreProblem.of("c1", GameBoyCoreProblem.Cause.UNDEFINED_CLOCK, -1);

        assertThat(ProblemText.ordered(List.of(warning, error))).containsExactly(error, warning);
    }

    @AfterEach
    void restoreSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private Component place(String typeId, int x, int y, String label) {
        return place(typeId, x, y, label, Map.of());
    }

    private Component place(String typeId, int x, int y, String label, Map<String, Object> parameters) {
        Component component = registry.require(typeId).newComponent(document.newComponentId(), new GridPoint(x, y),
                Rotation.R0, parameters, label);
        document.add(component);
        return component;
    }

    private ShortCircuit fight() {
        return new ShortCircuit("n", List.of(new DriverRef(andGate.id().value(), 2, Value.ONE),
                new DriverRef(notGate.id().value(), 1, Value.ZERO)), 5);
    }

    @Test
    void twoUnlabeledGatesWithDifferentInputCountsGiveDistinctTexts() {
        Component three = place(StandardComponentTypes.AND, 0, 10, "", Map.of(StandardComponentTypes.GATE_INPUTS, 3));
        Component four = place(StandardComponentTypes.AND, 0, 20, "", Map.of(StandardComponentTypes.GATE_INPUTS, 4));
        ConnectivityProblem pinThree = new ConnectivityProblem("n", three.id().value(), 2, new GridPoint(0, 0),
                ConnectivityProblem.Cause.LOOSENED_BY_SHAPE_CHANGE);
        ConnectivityProblem pinFour = new ConnectivityProblem("n", four.id().value(), 2, new GridPoint(0, 0),
                ConnectivityProblem.Cause.LOOSENED_BY_SHAPE_CHANGE);

        String textThree = ProblemText.describe(pinThree, document, registry);
        String textFour = ProblemText.describe(pinFour, document, registry);

        assertThat(textThree).isEqualTo("Pin desconectado al cambiar la forma: AND de 3 entradas · entrada 3");
        assertThat(textFour).isEqualTo("Pin desconectado al cambiar la forma: AND de 4 entradas · entrada 3");
    }

    @Test
    void anUnconnectedGateInputIsCountedFromOneAndEnglishSaysInput() {
        ConnectivityProblem problem = new ConnectivityProblem("n", andGate.id().value(), 1, new GridPoint(0, 0),
                ConnectivityProblem.Cause.LOOSENED_BY_SHAPE_CHANGE);
        Messages.initialize(Locale.ENGLISH);

        assertThat(ProblemText.describe(problem, document, registry)).contains("input 2")
                .doesNotContain("in1");
    }

    @Test
    void aLooseInnerPinOrWireEndHasNoTextBecauseTheCanvasRuleNeverPublishesOne() {
        ConnectivityProblem pin = new ConnectivityProblem("n", andGate.id().value(), 1, new GridPoint(0, 0),
                ConnectivityProblem.Cause.INNER_PIN);
        ConnectivityProblem wire = new ConnectivityProblem("n", andGate.id().value(), -1, new GridPoint(0, 0),
                ConnectivityProblem.Cause.LOOSE_WIRE_END);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ProblemText.describe(pin, document, registry))
                .isInstanceOf(IllegalStateException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ProblemText.describe(wire, document, registry))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aLabeledGateUsesItsLabelInProblems() {
        ConnectivityProblem problem = new ConnectivityProblem("n", andGate.id().value(), 1, new GridPoint(0, 0),
                ConnectivityProblem.Cause.LOOSENED_BY_SHAPE_CHANGE);

        assertThat(ProblemText.describe(problem, document, registry))
                .isEqualTo("Pin desconectado al cambiar la forma: U3 · entrada 2");
    }

    @Test
    void anUnlabeledGateIsNamedAlikeInTheTreeAndInProblems() {
        Component three = place(StandardComponentTypes.AND, 0, 10, "", Map.of(StandardComponentTypes.GATE_INPUTS, 3));
        ConnectivityProblem problem = new ConnectivityProblem("n", three.id().value(), 0, new GridPoint(0, 0),
                ConnectivityProblem.Cause.LOOSENED_BY_SHAPE_CHANGE);

        String treeText = CircuitTreeModel.build("Circuito", document, registry).children().stream()
                .filter(node -> node.path().equals(three.id().value())).findFirst().orElseThrow().name();

        assertThat(treeText).isEqualTo("AND de 3 entradas");
        assertThat(ProblemText.describe(problem, document, registry)).contains(": " + treeText + " · ");
    }

    @Test
    void aSubcircuitDriverIsNamedAfterItsDefinition() {
        document.putDefinition(ExampleDefinitions.inverter());
        ComponentTypeRegistry withDefinitions = registry.copy();
        withDefinitions.addResolver(SubcircuitTypes.resolverFor(document));
        Component instance = withDefinitions.require(SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER))
                .newComponent(document.newComponentId(), new GridPoint(20, 0), Rotation.R0, Map.of(), "X1");
        document.add(instance);
        ShortCircuit shortCircuit = new ShortCircuit("n",
                List.of(new DriverRef(instance.id().value(), 1, Value.ONE)), 5);
        assertThat(ProblemText.drivers(shortCircuit, document)).isEqualTo("Inversor 'X1' → 1");
    }

    @Test
    void driversAreNamedByTypeAndLabelWithTheValueTheyImpose() {
        assertThat(ProblemText.drivers(fight(), document)).isEqualTo("AND 'U3' → 1 · NOT → 0");
        Messages.initialize(Locale.ENGLISH);
        assertThat(ProblemText.drivers(fight(), document)).isEqualTo("AND 'U3' → 1 · NOT → 0");
    }

    @Test
    void describesAShortCircuitWithItsStartTime() {
        assertThat(ProblemText.describe(fight(), document, registry))
                .isEqualTo("⚠ Cortocircuito desde t = 5: AND 'U3' → 1 · NOT → 0");
    }

    @Test
    void describesAWidthMismatchWithThePinWidths() {
        WidthMismatch mismatch = new WidthMismatch("n", List.of(new FlatPinRef(notGate.id().value(), 0),
                new FlatPinRef(andGate.id().value(), 0)));
        assertThat(ProblemText.describe(mismatch, document, registry))
                .isEqualTo("⚠ Anchos incompatibles: NOT (1 bit) · AND 'U3' (1 bit)");
    }

    @Test
    void driverOfADeletedComponentFallsBackToItsId() {
        ShortCircuit stale = new ShortCircuit("n", List.of(new DriverRef("c99", 0, Value.ZERO)), 1);
        assertThat(ProblemText.drivers(stale, document)).isEqualTo("c99 → 0");
        WidthMismatch staleMismatch = new WidthMismatch("n", List.of(new FlatPinRef("c99", 3)));
        assertThat(ProblemText.describe(staleMismatch, document, registry)).isEqualTo("⚠ Anchos incompatibles: c99");
    }

    @Test
    void shortCircuitsComeFirstOldestFirstThenWidthMismatches() {
        Problem mismatch = new WidthMismatch("n:a", List.of());
        Problem late = new ShortCircuit("n:z", List.of(), 9);
        Problem lateTie = new ShortCircuit("n:b", List.of(), 9);
        Problem early = new ShortCircuit("n:c", List.of(), 2);
        assertThat(ProblemText.ordered(List.of(mismatch, late, lateTie, early)))
                .containsExactly(early, lateTie, late, mismatch);
    }

    @Test
    void displayWarningsComeAfterShortCircuitsAndWidthMismatches() {
        Problem display = new DisplayBusOverride("n:0", "c1");
        Problem mismatch = new WidthMismatch("n:z", List.of());
        Problem shortCircuit = new ShortCircuit("n:y", List.of(), 9);
        assertThat(ProblemText.ordered(List.of(display, mismatch, shortCircuit)))
                .containsExactly(shortCircuit, mismatch, display);
    }

    @Test
    void aDisplayWarningSaysTheBusWinsAndNamesTheDisplayByItsLabel() {
        Component display = place(StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY, 20, 0, "");
        Component labeled = place(StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY_DOUBLE, 30, 0, "Total");
        assertThat(ProblemText.describe(new DisplayBusOverride("n", display.id().value()), document, registry))
                .isEqualTo("Display: se usa el bus; los cables de bit se ignoran");
        assertThat(ProblemText.describe(new DisplayBusOverride("n", labeled.id().value()), document, registry))
                .isEqualTo("Display 'Total': se usa el bus; los cables de bit se ignoran");
        assertThat(ProblemText.describe(new DisplayBusOverride("c5/n", "c5/c2"), nestedDocument(), registry))
                .isEqualTo("Display (U1 › U3 (NOT)): se usa el bus; los cables de bit se ignoran");
        Messages.initialize(Locale.ENGLISH);
        assertThat(ProblemText.describe(new DisplayBusOverride("n", display.id().value()), document, registry))
                .isEqualTo("Display: the bus is used; the bit wires are ignored");
    }

    @Test
    void aDriverInsideATemplateIsDescribedByItsPath() {
        CircuitDocument document = new CircuitDocument();
        ShortCircuit shortCircuit = new ShortCircuit("c5/n:p:c2#1",
                List.of(new DriverRef("c5/c2", 1, Value.ONE), new DriverRef("c5/c9", 0, Value.ZERO)), 3);
        String text = ProblemText.describe(shortCircuit, document, StandardComponentTypes.registry());
        assertThat(text).contains("c5/c2").contains("c5/c9");
    }

    /** Instances c5 "U1" and c6 (unlabeled) of an inverter whose NOT is labeled U3, and c7 "D" of a double inverter. */
    private CircuitDocument nestedDocument() {
        ComponentDefinition inverter = ExampleDefinitions.inverter();
        List<Component> body = new ArrayList<>(inverter.body().components());
        body.set(1, body.get(1).withLabel("U3"));
        CircuitDocument nested = new CircuitDocument();
        nested.putDefinition(new ComponentDefinition(inverter.id(), inverter.name(), "", inverter.size(),
                inverter.pinout(), new CircuitFragment(body, List.of(), List.of())));
        nested.putDefinition(ExampleDefinitions.doubleInverter());
        nested.add(new Component(new ElementId("c5"), SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER),
                GridPoint.ORIGIN, Rotation.R0, Map.of(), "U1"));
        nested.add(new Component(new ElementId("c6"), SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER),
                new GridPoint(10, 0), Rotation.R0, Map.of(), ""));
        nested.add(new Component(new ElementId("c7"), SubcircuitTypes.typeIdOf(ExampleDefinitions.DOUBLE_INVERTER),
                new GridPoint(20, 0), Rotation.R0, Map.of(), "D"));
        return nested;
    }

    @Test
    void driversInsideTemplatesAreDescribedByTheirPath() {
        ShortCircuit shortCircuit = new ShortCircuit("c5/n", List.of(
                new DriverRef("c5/c2", 1, Value.ONE),
                new DriverRef("c6/c2", 1, Value.ZERO),
                new DriverRef("c7/c2/c2", 1, Value.ONE),
                new DriverRef("c9/c2", 1, Value.ZERO)), 4);

        assertThat(ProblemText.drivers(shortCircuit, nestedDocument())).isEqualTo(
                "U1 › U3 (NOT) → 1 · Inversor › U3 (NOT) → 0 · D › Inversor · copia 1 › U3 (NOT) → 1 · c9/c2 → 0");
    }

    @Test
    void pinsInsideTemplatesAreDescribedByTheirPath() {
        CircuitDocument nested = nestedDocument();
        ComponentTypeRegistry types = StandardComponentTypes.registry();
        types.addResolver(SubcircuitTypes.resolverFor(nested));
        WidthMismatch mismatch = new WidthMismatch("n", List.of(new FlatPinRef("c5/c2", 0)));

        assertThat(ProblemText.describe(mismatch, nested, types))
                .isEqualTo("⚠ Anchos incompatibles: U1 › U3 (NOT) (1 bit)");
    }

    @Test
    void aMismatchNamesTheWidthOfEachPinAsItsComponentHasIt() {
        Component splitter = registry.require(StandardComponentTypes.BUS_SPLITTER).newComponent(
                document.newComponentId(), new GridPoint(20, 0), Rotation.R0,
                Map.of(StandardComponentTypes.WIDTH, 4), "");
        document.add(splitter);
        WidthMismatch mismatch = new WidthMismatch("n:1", List.of(new FlatPinRef(splitter.id().value(), 0),
                new FlatPinRef(notGate.id().value(), 0)));
        assertThat(ProblemText.describe(mismatch, document, registry))
                .isEqualTo("⚠ Anchos incompatibles: Separador de bus (4 bits) · NOT (1 bit)");
    }

    @Test
    void tunnelErrorsComeBeforeTheDisplayWarningsAndTunnelWarningsLast() {
        Problem tunnelWarning = new TunnelProblem("n:a", TunnelProblem.Kind.ENTRANCE_WITHOUT_EXITS, "A", List.of("c1"));
        Problem display = new DisplayBusOverride("n:b", "c2");
        Problem tunnelError = new TunnelProblem("n:c", TunnelProblem.Kind.EXIT_WITHOUT_ENTRANCE, "C", List.of("c3"));
        Problem mismatch = new WidthMismatch("n:d", List.of());
        assertThat(ProblemText.ordered(List.of(tunnelWarning, display, tunnelError, mismatch)))
                .containsExactly(mismatch, tunnelError, display, tunnelWarning);
    }

    @Test
    void eachTunnelProblemSaysWhatIsWrongWithTheName() {
        assertThat(ProblemText.describe(new TunnelProblem("n", TunnelProblem.Kind.DUPLICATE_ENTRANCE, "CLK",
                List.of("c1", "c2")), document, registry))
                .isEqualTo("Hay 2 entradas «CLK»: un nombre tiene una sola entrada.");
        assertThat(ProblemText.describe(new TunnelProblem("n", TunnelProblem.Kind.EXIT_WITHOUT_ENTRANCE, "CLK",
                List.of("c1")), document, registry)).isEqualTo("La salida «CLK» no tiene entrada.");
        assertThat(ProblemText.describe(new TunnelProblem("n", TunnelProblem.Kind.ENTRANCE_WITHOUT_EXITS, "CLK",
                List.of("c1")), document, registry)).isEqualTo("La entrada «CLK» no tiene salidas.");
        assertThat(ProblemText.describe(new TunnelProblem("n", TunnelProblem.Kind.EXIT_DRIVEN, "CLK",
                List.of("c1")), document, registry))
                .isEqualTo("La salida «CLK» recibe una señal: ¿querías una entrada?");
        assertThat(ProblemText.describe(new TunnelProblem("n", TunnelProblem.Kind.LONE_TUNNEL, "CLK",
                List.of("c1")), document, registry))
                .isEqualTo("El túnel sin dirección «CLK» está solo: no hay otro túnel con su nombre.");
    }

    @Test
    void aTunnelProblemInsideAComponentSaysWhichInstanceItIsIn() {
        String text = ProblemText.describe(new TunnelProblem("c5/n", TunnelProblem.Kind.EXIT_WITHOUT_ENTRANCE, "CLK",
                List.of("c5/c2")), nestedDocument(), registry);

        assertThat(text).startsWith("Dentro de U1").endsWith(": La salida «CLK» no tiene entrada.");
    }

    @Test
    void anUnreadableLinkedFileNamesTheFileOnceAndPutsTheDetailOnItsOwnLine() {
        Component memory = place(StandardComponentTypes.AND, 20, 0, "Programa", Map.of());
        String text = ProblemText.describe(new cl.almejo.vsim.core.simulation.LinkedFileProblem(memory.id().value(),
                "rom.hex", cl.almejo.vsim.core.simulation.LinkedFileProblem.Kind.UNREADABLE,
                "Detalle técnico: rom.hex (Permission denied)"), document, registry);
        assertThat(text.lines().findFirst().orElseThrow()).contains("rom.hex, que no se puede leer")
                .doesNotContain("(");
        assertThat(text.lines().toList()).hasSize(2);
        assertThat(text.lines().toList().get(1)).isEqualTo("Detalle técnico: rom.hex (Permission denied)");
    }
}
