package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.io.importing.ImportResult;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.machine.MachineLimits;
import cl.almejo.vsim.core.tunnel.Tunnels;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.core.io.verilog.VerilogImporterTest.output;
import static cl.almejo.vsim.core.io.verilog.VerilogImporterTest.set;
import static cl.almejo.vsim.core.io.verilog.VerilogImporterTest.simulation;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Yosys's {@code $fsm} cells become real VSim state machines inside the imported circuit, and behave like the source.
 */
class VerilogMachinesImportTest {

    private static final List<Integer> SEQUENCE = List.of(1, 0, 1, 1, 0, 1, 0, 0, 1, 0, 1, 1, 1, 0, 1);

    private static Imported machineCircuit(String name) {
        return VerilogTestImports.imported(name, VerilogLevel.BLOCKS);
    }

    private static void tick(ExampleSimulation simulation, String clock) {
        set(simulation, Map.of(clock, Value.ONE));
        set(simulation, Map.of(clock, Value.ZERO));
    }

    private static void resetPulse(ExampleSimulation simulation) {
        set(simulation, Map.of("clk", Value.ZERO, "reset", Value.ONE));
        set(simulation, Map.of("reset", Value.ZERO));
    }

    @ParameterizedTest
    @ValueSource(strings = {"detector-101", "detector-101-sv"})
    void detectorImportsAsAMachineAndDetects101(String name) {
        ExampleSimulation simulation = simulation(machineCircuit(name));
        set(simulation, Map.of("x", Value.ZERO));
        resetPulse(simulation);
        int state = 0;
        for (int bit : SEQUENCE) {
            set(simulation, Map.of("x", bit == 1 ? Value.ONE : Value.ZERO));
            long expected = state == 2 && bit == 1 ? 1 : 0;
            assertThat(output(simulation, "z")).as("z with x=%d in state %d", bit, state).isEqualTo(expected);
            tick(simulation, "clk");
            state = bit == 1 ? 1 : (state == 1 ? 2 : 0);
        }
    }

    @Test
    void detectorResetNeedsNoClockEdge() {
        ExampleSimulation simulation = simulation(machineCircuit("detector-101"));
        set(simulation, Map.of("x", Value.ONE, "clk", Value.ZERO, "reset", Value.ZERO));
        tick(simulation, "clk");
        set(simulation, Map.of("x", Value.ZERO));
        tick(simulation, "clk");
        set(simulation, Map.of("x", Value.ONE));
        assertThat(output(simulation, "z")).isEqualTo(1);
        set(simulation, Map.of("reset", Value.ONE));
        assertThat(output(simulation, "z")).as("an asynchronous reset needs no edge").isZero();
    }

    @Test
    void semaforoCyclesItsStates() {
        ExampleSimulation simulation = simulation(machineCircuit("semaforo"));
        resetPulse(simulation);
        List<String> lights = List.of("verde", "amarillo", "rojo");
        for (int step = 0; step < 7; step++) {
            String lit = lights.get(step % 3);
            for (String light : lights) {
                assertThat(output(simulation, light)).as("%s at step %d", light, step)
                        .isEqualTo(light.equals(lit) ? 1 : 0);
            }
            tick(simulation, "clk");
        }
    }

    @Test
    void enumFromAPackageMachineRuns() {
        ExampleSimulation simulation = simulation(machineCircuit("paquete-sv"));
        set(simulation, Map.of("start", Value.ZERO));
        resetPulse(simulation);
        assertThat(output(simulation, "ocupado")).isZero();
        set(simulation, Map.of("start", Value.ONE));
        tick(simulation, "clk");
        assertThat(output(simulation, "ocupado")).as("RUN").isEqualTo(1);
        tick(simulation, "clk");
        assertThat(output(simulation, "ocupado")).as("DONE").isZero();
        tick(simulation, "clk");
        assertThat(output(simulation, "ocupado")).as("IDLE").isZero();
        tick(simulation, "clk");
        assertThat(output(simulation, "ocupado")).as("RUN again").isEqualTo(1);
    }

    @Test
    void fallingEdgeMachineWithSynchronousResetAndAnInputCalledClk() {
        Imported imported = machineCircuit("maquina-sincrona");
        assertThat(imported.result().notes()).anySatisfy(note -> {
            assertThat(note.messageKey()).isEqualTo(FsmMachines.RESERVED_NAME_RENAMED);
            assertThat(note.arguments()).contains("CLK", "CLK_2");
        });
        ExampleSimulation simulation = simulation(imported);
        set(simulation, Map.of("reloj", Value.ONE, "rst_n", Value.ZERO, "CLK", Value.ONE));
        set(simulation, Map.of("reloj", Value.ZERO));
        assertThat(output(simulation, "z")).as("the synchronous reset took it to A").isZero();
        set(simulation, Map.of("rst_n", Value.ONE));
        for (int step = 1; step <= 2; step++) {
            set(simulation, Map.of("reloj", Value.ONE));
            assertThat(output(simulation, "z")).as("nothing on the rising edge").isZero();
            set(simulation, Map.of("reloj", Value.ZERO));
        }
        assertThat(output(simulation, "z")).as("A, B, C on two falling edges with CLK=1").isEqualTo(1);
        set(simulation, Map.of("CLK", Value.ZERO));
        tick(simulation, "reloj");
        assertThat(output(simulation, "z")).isZero();
    }

    @Test
    void activeLowAsynchronousResetGoesThroughANot() {
        ExampleSimulation simulation = simulation(machineCircuit("maquina-reset-bajo"));
        set(simulation, Map.of("clk", Value.ZERO, "rst_n", Value.ZERO, "a", Value.of(2, 2)));
        set(simulation, Map.of("rst_n", Value.ONE));
        tick(simulation, "clk");
        set(simulation, Map.of("a", Value.of(2, 3)));
        tick(simulation, "clk");
        assertThat(output(simulation, "z")).as("TRES with a[0]").isEqualTo(1);
        set(simulation, Map.of("rst_n", Value.ZERO));
        assertThat(output(simulation, "z")).as("low reset, no edge").isZero();
        set(simulation, Map.of("rst_n", Value.ONE));
        assertThat(output(simulation, "z")).as("stays in UNO").isZero();
    }

    @ParameterizedTest
    @EnumSource(VerilogLevel.class)
    void contadorCounts(VerilogLevel level) {
        Imported imported = VerilogTestImports.imported("contador", level);
        assertThat(imported.result().document().definitions()).as("a counter is no machine").isEmpty();
        ExampleSimulation simulation = simulation(imported);
        set(simulation, Map.of("clk", Value.ZERO, "reset", Value.ONE, "en", Value.ONE));
        set(simulation, Map.of("reset", Value.ZERO));
        for (int count = 1; count <= 5; count++) {
            tick(simulation, "clk");
            assertThat(output(simulation, "cuenta")).isEqualTo(count);
        }
        set(simulation, Map.of("reset", Value.ONE));
        assertThat(output(simulation, "cuenta")).isZero();
    }

    /** Written so Yosys does not see a machine: a register and logic, which still count (and show no machine). */
    @ParameterizedTest
    @EnumSource(VerilogLevel.class)
    void unrecognisedMachineStillCounts(VerilogLevel level) {
        Imported imported = VerilogTestImports.imported("maquina-rara", level);
        assertThat(imported.result().document().definitions()).isEmpty();
        ExampleSimulation simulation = simulation(imported);
        set(simulation, Map.of("clk", Value.ZERO, "reset", Value.ONE, "go", Value.ZERO));
        tick(simulation, "clk");
        set(simulation, Map.of("reset", Value.ZERO, "go", Value.ONE));
        for (int step = 1; step <= 5; step++) {
            tick(simulation, "clk");
            assertThat(output(simulation, "fase")).isEqualTo(step & 3);
            assertThat(output(simulation, "listo")).isEqualTo((step & 3) == 3 ? 1 : 0);
        }
        set(simulation, Map.of("go", Value.ZERO));
        tick(simulation, "clk");
        assertThat(output(simulation, "fase")).as("holds without go").isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"detector-101", "detector-101-sv", "semaforo", "paquete-sv", "maquina-sincrona",
            "maquina-reset-bajo"})
    void machineIsOneDefinitionAndOneInstance(String name) {
        Imported imported = machineCircuit(name);
        CircuitDocument document = imported.result().document();
        assertThat(document.definitions()).hasSize(1);
        ComponentDefinition definition = document.definitions().getFirst();
        assertThat(definition.machine()).isPresent();
        List<Component> instances = document.components().stream()
                .filter(component -> component.typeId().equals(SubcircuitTypes.typeIdOf(definition.id()))).toList();
        assertThat(instances).hasSize(1);
        assertThat(document.components()).noneMatch(component -> Tunnels.isTunnel(component.typeId()));
        assertThat(imported.result().notes()).extracting(ImportNote::messageKey)
                .doesNotContain(VerilogNotes.UNSUPPORTED_CELL, FsmMachines.TOO_BIG);
        assertThat(document.labels()).isEmpty();
    }

    /** A machine over the limits stays what it was before machines: a note that says what to do, and a text. */
    @Test
    void machineOverTheLimitsIsANoteWithItsAdviceAndAText() {
        List<YosysBit> one = FsmFixtures.inputNets(1);
        YosysCell tooManyStates = FsmFixtures.cell(MachineLimits.MAXIMUM_STATES + 1, 7, one, 1,
                List.of(FsmFixtures.row(0, "-", 1, "0")));
        YosysModule module = FsmFixtures.module(tooManyStates, one, 1);
        ImportResult result = VerilogImporter.importModule(new YosysNetlist(Map.of(module.name(), module)),
                module.name(), StandardComponentTypes.registry(), List.of(), type -> "No se pudo traducir: " + type);
        ImportNote note = result.notes().stream()
                .filter(candidate -> candidate.messageKey().equals(FsmMachines.TOO_BIG)).findFirst().orElseThrow();
        assertThat(note.kind()).isEqualTo(ImportNote.Kind.UNSUPPORTED);
        assertThat(note.element()).isPresent();
        assertThat(result.notes()).extracting(ImportNote::messageKey).doesNotContain(VerilogNotes.UNSUPPORTED_CELL);
        assertThat(result.document().definitions()).isEmpty();
        assertThat(result.document().labels()).extracting(TextLabel::text)
                .containsExactly("No se pudo traducir: $fsm");
    }

    /**
     * A module's only machine is named after the module (not «state», the register's usual name), and its box shows
     * that name once: the instance has no label repeating it.
     */
    @ParameterizedTest
    @ValueSource(strings = {"semaforo", "detector-101", "detector-101-sv"})
    void aModulesOnlyMachineIsNamedAfterTheModule(String name) {
        CircuitDocument document = machineCircuit(name).result().document();
        assertThat(document.definitions()).extracting(ComponentDefinition::name).containsExactly(document.name());
        assertThat(machineInstances(document)).hasSize(1).extracting(Component::label).containsOnly("");
    }

    /** Several machines in a module are told apart by their registers' names, again without a repeated label. */
    @Test
    void severalMachinesAreNamedAfterTheirRegisters() {
        CircuitDocument document = machineCircuit("dos-maquinas").result().document();
        assertThat(document.definitions()).extracting(ComponentDefinition::name)
                .containsExactlyInAnyOrder("luz", "busca");
        assertThat(machineInstances(document)).hasSize(2).extracting(Component::label).containsOnly("");
    }

    private static List<Component> machineInstances(CircuitDocument document) {
        return document.components().stream()
                .filter(component -> component.typeId().startsWith(SubcircuitTypes.PREFIX)).toList();
    }
}
