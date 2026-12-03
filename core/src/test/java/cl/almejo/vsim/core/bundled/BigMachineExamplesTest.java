package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.machine.MachineKind;
import cl.almejo.vsim.core.machine.MachineTestRun;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.ConversionOptions;
import cl.almejo.vsim.core.machine.convert.MachineConversion;
import cl.almejo.vsim.core.machine.convert.StateEncoding;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Portón» (5 variables once converted) and «Cerradura» (6): the examples that show the two sides of «Máquinas
 * grandes» (a Karnaugh map in two halves, then only the explained equations).
 */
class BigMachineExamplesTest {

    private static final long FIRST_FALLING_EDGE = 2000;
    private static final long PERIOD = 2000;

    private static List<CircuitBuilder> both() {
        return List.of(BigMachineExamples.porton(), BigMachineExamples.cerradura());
    }

    private static StateMachine machineOf(CircuitDocument document) {
        return document.definitions().stream().flatMap(definition -> definition.machine().stream()).findFirst()
                .orElseThrow();
    }

    private static int variables(StateMachine machine, StateEncoding encoding) {
        return MachineConversion.plan(machine, ConversionOptions.DEFAULTS.withEncoding(encoding)).table()
                .variableCount();
    }

    @Test
    void bothAreWiredAndExplainedCleanly() {
        both().forEach(ExampleChecks::assertExample);
    }

    @Test
    void theirTestsAllPassAndEachHasItsStickyNoteAndTheMachinesNote() {
        for (CircuitBuilder builder : both()) {
            StateMachine machine = machineOf(builder.document());
            MachineTestRun.TestSummary summary = MachineTestRun.summary(machine);
            assertThat(summary.tests()).as(builder.document().name()).isGreaterThanOrEqualTo(2);
            assertThat(summary.passing()).as("%s: %s", builder.document().name(), summary).isEqualTo(summary.tests());
            assertThat(summary.nothingExpected()).isZero();
            assertThat(builder.document().stickyNotes()).hasSize(1);
            assertThat(machine.notes()).hasSize(1);
            assertThat(MachineKind.of(machine).moore()).isTrue();
        }
    }

    @Test
    void theVariableCountsOfTheExamplesShowEachCaseOfBigMachines() {
        StateMachine semaforo = machineOf(StateMachineExamples.semaforo().document());
        StateMachine detector = machineOf(StateMachineExamples.detector11().document());
        StateMachine porton = machineOf(BigMachineExamples.porton().document());
        StateMachine cerradura = machineOf(BigMachineExamples.cerradura().document());

        assertThat(variables(semaforo, StateEncoding.BINARY)).isEqualTo(2);
        assertThat(variables(detector, StateEncoding.GRAY)).isEqualTo(3);
        assertThat(variables(porton, StateEncoding.GRAY)).isEqualTo(5);
        assertThat(variables(cerradura, StateEncoding.GRAY)).isEqualTo(6);
        assertThat(variables(cerradura, StateEncoding.ONE_HOT)).isEqualTo(5 + 3);
    }

    @Test
    void thePortonOpensWhenTheOrderComesAndTheLimitStopsItAndACarKeepsItFromClosing() {
        ExampleSimulation simulation = new ExampleSimulation(BigMachineExamples.porton(), Map.of());
        // Orden, Auto, Tope on every column; the motor shown before the edge of that column
        int[][] inputs = {{1, 0, 0}, {0, 0, 0}, {0, 0, 1}, {1, 1, 0}, {1, 0, 0}, {0, 0, 0}, {0, 0, 1}, {0, 0, 0}};
        List<String> motor = new ArrayList<>();
        for (int edge = 0; edge < inputs.length; edge++) {
            long edgeTime = FIRST_FALLING_EDGE + PERIOD * edge;
            simulation.runUntil(edgeTime - 600);
            simulation.setSwitch("Orden", inputs[edge][0]);
            simulation.setSwitch("Auto", inputs[edge][1]);
            simulation.setSwitch("Tope", inputs[edge][2]);
            simulation.runUntil(edgeTime - 100);
            motor.add((simulation.led("Sube").equals(Value.ONE) ? "sube" : "")
                    + (simulation.led("Baja").equals(Value.ONE) ? "baja" : ""));
        }

        assertThat(motor).containsExactly("", "sube", "sube", "", "", "baja", "baja", "");
    }

    @Test
    void theCerraduraOpensOnlyWithTheRightButtonsInOrder() {
        ExampleSimulation simulation = new ExampleSimulation(BigMachineExamples.cerradura(), Map.of());
        // A B C A opens, C closes it; later A and then A again (B was due) starts over
        int[][] inputs = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {1, 0, 0}, {0, 0, 0}, {0, 0, 1}, {0, 0, 0}, {1, 0, 0},
                {1, 0, 0}, {0, 0, 0}};
        List<Integer> opens = new ArrayList<>();
        for (int edge = 0; edge < inputs.length; edge++) {
            long edgeTime = FIRST_FALLING_EDGE + PERIOD * edge;
            simulation.runUntil(edgeTime - 600);
            simulation.setSwitch("A", inputs[edge][0]);
            simulation.setSwitch("B", inputs[edge][1]);
            simulation.setSwitch("C", inputs[edge][2]);
            simulation.runUntil(edgeTime - 100);
            opens.add(simulation.led("Abre").equals(Value.ONE) ? 1 : 0);
        }
        assertThat(opens).containsExactly(0, 0, 0, 0, 1, 1, 0, 0, 0, 0);
    }

    @Test
    void theCommittedFilesOpenAndConvertWithTheirCounts() throws Exception {
        for (String id : List.of("porton", "cerradura")) {
            CircuitDocument document = BundledExamples.open(id, StandardComponentTypes.registry());
            assertThat(BundledExamples.stateMachineIds()).contains(id);
            assertThat(machineOf(document).tests()).as(id).hasSizeGreaterThanOrEqualTo(2);
        }
    }
}
