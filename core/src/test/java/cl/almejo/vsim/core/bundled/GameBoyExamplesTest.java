package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.sm83.Sm83Disassembler;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.core.document.Component;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** «Una CPU que saluda» is wired and explained cleanly, writes «HOLA» and the digits to its Terminal and halts. */
class GameBoyExamplesTest {

    /** The clock of the example: 250 up, 250 down, one machine cycle every 500 units. */
    private static final long PERIOD = 500;
    private static final long CYCLES = 800;

    private static ExampleSimulation started() {
        return new ExampleSimulation(GameBoyExamples.greetingCpu(), Map.of());
    }

    private static String screen(ExampleSimulation simulation) {
        Component terminal = simulation.component("Terminal", StandardComponentTypes.TERMINAL);
        return simulation.engine().terminal(terminal.id().value()).orElseThrow().screen().frame().text()
                .stripTrailing();
    }

    private static Sm83State coreState(ExampleSimulation simulation) {
        Component core = simulation.component("Núcleo", StandardComponentTypes.GAME_BOY_CORE);
        return ((VisibleState.GameBoyCoreState) simulation.engine().snapshot().componentState(core.id().value()))
                .state();
    }

    @Test
    void theExampleIsWiredAndExplainedCleanly() {
        ExampleChecks.assertExample(GameBoyExamples.greetingCpu());
    }

    @Test
    void theProgramIsTheListingOfItsComments() {
        var contents = GameBoyExamples.programContents();
        assertThat(Sm83Disassembler.name((int) contents.word(0), false, (int) contents.word(1),
                (int) contents.word(2))).isEqualTo("LD SP,FFFE");
        assertThat(contents.word(0x30)).isEqualTo(0xEA);
        assertThat(contents.word(0x33)).isEqualTo(0xC9);
        assertThat(contents.word(0x40)).isEqualTo('H');
    }

    @Test
    void theCoreWritesHolaAndCountsOnTheTerminalAndThenHalts() {
        ExampleSimulation simulation = started();
        simulation.runUntil(PERIOD * CYCLES);
        assertThat(screen(simulation)).isEqualTo("HOLA\n0123456789");
        assertThat(coreState(simulation).mode()).isEqualTo(Sm83State.Mode.HALTED);
        assertThat(simulation.engine().snapshot().failure()).isEmpty();
        assertThat(simulation.engine().snapshot().problems()).isEmpty();
    }

    @Test
    void theStackAndTheCounterAreInTheRam() {
        ExampleSimulation simulation = started();
        simulation.runUntil(PERIOD * CYCLES);
        Component ram = simulation.component("RAM", StandardComponentTypes.RAM);
        var contents = simulation.engine().memory(ram.id().value()).orElseThrow().liveContents();
        assertThat(contents.word(0xC000)).as("the last digit kept by the counter").isEqualTo('9');
        // The last CALL (at 0015) left its return address, 0018, on the stack under SP = FFFE.
        assertThat(contents.word(0xFFFD)).isZero();
        assertThat(contents.word(0xFFFC)).isEqualTo(0x18);
    }
}
