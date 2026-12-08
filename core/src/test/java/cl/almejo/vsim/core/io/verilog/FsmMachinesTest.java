package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.machine.MachineChecks;
import cl.almejo.vsim.core.machine.MachineConditions;
import cl.almejo.vsim.core.machine.MachineConditions.ParsedCondition;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static cl.almejo.vsim.core.io.verilog.FsmFixtures.row;
import static org.assertj.core.api.Assertions.assertThat;

class FsmMachinesTest {

    /** The fixtures whose JSON has a {@code $fsm} cell, with their sources. */
    private static final List<List<String>> MACHINE_FIXTURES = List.of(
            List.of("detector-101.bloques.json", "detector-101.v"),
            List.of("semaforo.bloques.json", "semaforo.v"),
            List.of("detector-101-sv.bloques.json", "detector-101-sv.sv"),
            List.of("detector-101-sv.read-verilog.json", "detector-101-sv.sv"),
            List.of("paquete-sv.bloques.json", "paquete-sv.sv"),
            List.of("maquina-sincrona.bloques.json", "maquina-sincrona.v"),
            List.of("maquina-reset-bajo.bloques.json", "maquina-reset-bajo.v"));

    private static FsmImport fixture(String jsonFile, String sourceFile) {
        YosysModule module = FsmFixtures.module(jsonFile);
        return FsmMachines.build(FsmFixtures.fsm(module), module, "maquina", "Máquina",
                List.of(FsmFixtures.source(sourceFile))).orElseThrow();
    }

    private static StateMachine machine(FsmImport imported) {
        return imported.definition().machine().orElseThrow();
    }

    private static Optional<FsmImport> handMade(YosysCell fsm, List<YosysBit> inputNets, int outputCount) {
        return FsmMachines.build(fsm, FsmFixtures.module(fsm, inputNets, outputCount), "maquina", "Máquina",
                List.of());
    }

    private static String stateName(StateMachine machine, String stateId) {
        return machine.state(stateId).orElseThrow().name();
    }

    private static List<String> arrows(StateMachine machine) {
        List<String> arrows = new ArrayList<>();
        for (MachineTransition transition : machine.transitions()) {
            arrows.add(stateName(machine, transition.fromId()) + " -" + transition.condition() + "-> "
                    + stateName(machine, transition.toId()) + " " + transition.outputs());
        }
        return arrows;
    }

    @Test
    void detectorHasThreeNamedStatesAndAMealyZ() {
        StateMachine machine = machine(fixture("detector-101.bloques.json", "detector-101.v"));

        assertThat(machine.states()).extracting(MachineState::name).containsExactly("S0", "S1", "S2");
        assertThat(machine.states()).allSatisfy(state -> assertThat(state.outputs()).isEmpty());
        assertThat(stateName(machine, machine.initialStateId().orElseThrow())).isEqualTo("S0");
        assertThat(machine.inputNames()).containsExactly("x");
        assertThat(machine.outputNames()).containsExactly("z");
        List<OutputAssignment> zIsOne = List.of(new OutputAssignment("z", true));
        assertThat(arrows(machine)).containsExactlyInAnyOrder(
                "S0 -x'-> S0 []", "S0 -x-> S1 []",
                "S1 -x-> S1 []", "S1 -x'-> S2 []",
                "S2 -x'-> S0 []", "S2 -x-> S1 " + zIsOne);
    }

    @Test
    void semaforoIsMoore() {
        FsmImport imported = fixture("semaforo.bloques.json", "semaforo.v");
        StateMachine machine = machine(imported);

        assertThat(machine.states()).extracting(MachineState::name).containsExactly("VERDE", "AMARILLO", "ROJO");
        assertThat(machine.states()).extracting(MachineState::outputs).containsExactly(
                List.of(new OutputAssignment("verde", true)),
                List.of(new OutputAssignment("amarillo", true)),
                List.of(new OutputAssignment("rojo", true)));
        assertThat(machine.transitions()).allSatisfy(transition -> {
            assertThat(transition.outputs()).isEmpty();
            assertThat(transition.isOtherwise()).isTrue();
        });
        assertThat(arrows(machine)).containsExactlyInAnyOrder("VERDE --> AMARILLO []", "AMARILLO --> ROJO []",
                "ROJO --> VERDE []");
        assertThat(machine.inputNames()).isEmpty();
        assertThat(imported.pinBits()).containsEntry("verde", List.of(new YosysBit.Net(4)))
                .containsEntry("CLK", List.of(new YosysBit.Net(2)))
                .containsEntry("RST", List.of(new YosysBit.Net(3)));
    }

    @Test
    void edgeIsRisingForPosedge() {
        assertThat(machine(fixture("detector-101.bloques.json", "detector-101.v")).edge())
                .isEqualTo(StateMachine.EDGE_RISING);
        assertThat(machine(fixture("maquina-sincrona.bloques.json", "maquina-sincrona.v")).edge())
                .isEqualTo(StateMachine.EDGE_FALLING);
    }

    @Test
    void synchronousResetStaysAnInput() {
        FsmImport imported = fixture("maquina-sincrona.bloques.json", "maquina-sincrona.v");

        assertThat(machine(imported).inputNames()).contains("rst_n");
        assertThat(imported.pinBits()).doesNotContainKey("RST").containsEntry("rst_n",
                List.of(new YosysBit.Net(3)));
        // From every state, rst_n = 0 (or the CLK input at 0) goes back to A.
        assertThat(machine(imported).transitions()).hasSize(6).anySatisfy(transition ->
                assertThat(transition.condition()).isEqualTo("CLK_2' + rst_n'"));
    }

    @Test
    void asyncResetBecomesRst() {
        FsmImport activeHigh = fixture("detector-101.bloques.json", "detector-101.v");
        FsmImport activeLow = fixture("maquina-reset-bajo.bloques.json", "maquina-reset-bajo.v");

        assertThat(activeHigh.pinBits()).containsEntry("RST", List.of(new YosysBit.Net(3)));
        assertThat(activeHigh.resetActiveLow()).isFalse();
        assertThat(machine(activeHigh).inputNames()).doesNotContain("reset");
        assertThat(activeLow.pinBits()).containsEntry("RST", List.of(new YosysBit.Net(3)));
        assertThat(activeLow.resetActiveLow()).isTrue();
    }

    @Test
    void busBitsArePinsNamedWithTheirIndex() {
        FsmImport imported = fixture("maquina-reset-bajo.bloques.json", "maquina-reset-bajo.v");

        assertThat(machine(imported).inputNames()).containsExactlyInAnyOrder("a0", "a1");
        assertThat(imported.pinBits()).containsEntry("a0", List.of(new YosysBit.Net(4)))
                .containsEntry("a1", List.of(new YosysBit.Net(5)));
    }

    @Test
    void conditionsAreMinimised() {
        // Two cubes a·b and a·b' to state 1 are a alone; the rest (a') stays.
        List<YosysBit> inputs = FsmFixtures.inputNets(3);
        YosysCell fsm = FsmFixtures.cell(2, 1, inputs, 1, List.of(
                row(0, "-11", 1, "0"), row(0, "-01", 1, "0"), row(0, "--0", 0, "0"),
                row(1, "1--", 0, "0"), row(1, "0-1", 0, "0"), row(1, "0-0", 1, "0")));

        StateMachine machine = machine(handMade(fsm, inputs, 1).orElseThrow());

        assertThat(arrows(machine)).containsExactlyInAnyOrder("S0 -a0-> S1 []", "S0 -a0'-> S0 []",
                "S1 -a0 + a2-> S0 []", "S1 -a0'·a2'-> S1 []");
    }

    @Test
    void elevenInputsKeepThePlainOr() {
        List<YosysBit> inputs = FsmFixtures.inputNets(11);
        YosysCell fsm = FsmFixtures.cell(2, 1, inputs, 1, List.of(
                row(0, "1----------", 1, "0"), row(0, "01---------", 1, "0"), row(0, "00---------", 0, "0"),
                row(1, "-----------", 0, "0")));

        FsmImport imported = handMade(fsm, inputs, 1).orElseThrow();

        assertThat(arrows(machine(imported))).contains("S0 -a10 + a9·a10'-> S1 []");
        assertThat(imported.notes()).anySatisfy(note -> {
            assertThat(note.messageKey()).isEqualTo(FsmMachines.CONDITIONS_NOT_MINIMISED);
            assertThat(note.kind()).isEqualTo(ImportNote.Kind.APPROXIMATED);
            assertThat(note.arguments()).containsExactly("Máquina", "11", "10");
        });
    }

    @Test
    void constantInputBitsAreNotPins() {
        // CTRL_IN is [a0, constant 1, a0 again]: one pin a0; the rows that need the constant at 0 never happen.
        YosysBit netFour = new YosysBit.Net(4);
        List<YosysBit> inputs = List.of(netFour, new YosysBit.Constant('1'), netFour);
        // "101" needs the constant at 0 and "011" needs a0 at 0 and 1 at once: neither can happen.
        YosysCell fsm = FsmFixtures.cell(2, 1, inputs, 1, List.of(
                row(0, "111", 1, "0"), row(0, "101", 1, "1"), row(0, "011", 0, "1"), row(0, "-10", 0, "0"),
                row(1, "---", 0, "0")));

        StateMachine machine = machine(handMade(fsm, List.of(netFour), 1).orElseThrow());

        assertThat(machine.inputNames()).containsExactly("a");
        assertThat(arrows(machine)).containsExactlyInAnyOrder("S0 -a-> S1 []", "S0 -a'-> S0 []", "S1 --> S0 []");
        assertThat(machine.states()).allSatisfy(state -> assertThat(state.outputs()).isEmpty());
    }

    @Test
    void inputCalledClkIsRenamed() {
        FsmImport imported = fixture("maquina-sincrona.bloques.json", "maquina-sincrona.v");

        assertThat(machine(imported).inputNames()).contains("CLK_2").doesNotContain("CLK");
        assertThat(imported.pinBits()).containsEntry("CLK_2", List.of(new YosysBit.Net(4)))
                .containsEntry("CLK", List.of(new YosysBit.Net(2)));
        assertThat(imported.notes()).anySatisfy(note -> {
            assertThat(note.messageKey()).isEqualTo(FsmMachines.RESERVED_NAME_RENAMED);
            assertThat(note.arguments()).containsExactly("CLK", "CLK_2", "Máquina");
            assertThat(note.where()).contains("maquina-sincrona.v:13");
        });
    }

    @Test
    void overLimitsIsEmpty() {
        List<YosysBit> seventeen = FsmFixtures.inputNets(17);
        YosysCell tooManyInputs = FsmFixtures.cell(2, 1, seventeen, 1,
                List.of(row(0, "-".repeat(17), 1, "0"), row(1, "-".repeat(17), 0, "0")));
        List<YosysBit> one = FsmFixtures.inputNets(1);
        YosysCell tooManyStates = FsmFixtures.cell(65, 7, one, 1, List.of(row(0, "-", 1, "0")));

        assertThat(handMade(tooManyInputs, seventeen, 1)).isEmpty();
        assertThat(handMade(tooManyStates, one, 1)).isEmpty();
    }

    @Test
    void everyConditionParses() {
        for (List<String> fixture : MACHINE_FIXTURES) {
            StateMachine machine = machine(fixture(fixture.get(0), fixture.get(1)));
            for (MachineTransition transition : machine.transitions()) {
                ParsedCondition parsed = MachineConditions.parse(transition.condition());
                assertThat(parsed.problem()).as(fixture + " " + transition).isEmpty();
                assertThat(machine.inputNames()).as(fixture + " " + transition).containsAll(parsed.names());
            }
        }
    }

    @Test
    void importedMachinesHaveNoProblems() {
        for (List<String> fixture : MACHINE_FIXTURES) {
            StateMachine machine = machine(fixture(fixture.get(0), fixture.get(1)));
            assertThat(MachineChecks.check(machine)).as(fixture.toString()).isEmpty();
        }
    }

    @Test
    void stateNamesFromNowhereAreNoted() {
        YosysModule module = FsmFixtures.module("semaforo.bloques.json");

        FsmImport imported = FsmMachines.build(FsmFixtures.fsm(module), module, "maquina", "Máquina", List.of())
                .orElseThrow();

        assertThat(machine(imported).states()).extracting(MachineState::name).containsExactly("S0", "S1", "S2");
        assertThat(imported.notes()).anySatisfy(note ->
                assertThat(note.messageKey()).isEqualTo(FsmMachines.STATE_NAMES_NUMBERED));
    }

    @Test
    void initialStateIsOnTheLeftOfACircle() {
        StateMachine machine = machine(fixture("detector-101.bloques.json", "detector-101.v"));
        MachineState initial = machine.state(machine.initialStateId().orElseThrow()).orElseThrow();

        assertThat(machine.states()).allSatisfy(state ->
                assertThat(state.position().x()).isGreaterThanOrEqualTo(initial.position().x()));
        assertThat(machine.states().stream().map(MachineState::position).distinct()).hasSize(3);
    }

    @Test
    void definitionIsAMachineWithTheGivenIdAndName() {
        FsmImport imported = fixture("detector-101.bloques.json", "detector-101.v");

        assertThat(imported.definition().id()).isEqualTo("maquina");
        assertThat(imported.definition().name()).isEqualTo("Máquina");
        assertThat(imported.definition().pinIndexOf("x")).isPresent();
        assertThat(imported.definition().pinIndexOf("z")).isPresent();
        assertThat(imported.pinBits()).containsEntry("x", List.of(new YosysBit.Net(4)))
                .containsEntry("z", List.of(new YosysBit.Net(5)));
    }

    @Test
    void svDetectorMatchesTheVerilogOne() {
        StateMachine verilog = machine(fixture("detector-101.bloques.json", "detector-101.v"));

        assertThat(machine(fixture("detector-101-sv.bloques.json", "detector-101-sv.sv"))).isEqualTo(verilog);
        assertThat(machine(fixture("detector-101-sv.read-verilog.json", "detector-101-sv.sv"))).isEqualTo(verilog);
    }
}
