package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.component.VisibleState.UartState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.riscv.Rv32Disassembler;
import cl.almejo.vsim.core.computer.riscv.Rv32State.Instruction;
import cl.almejo.vsim.core.memory.MemoryContents;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** «Un computador con RISC-V» is wired and explained cleanly, greets by name, and says how to run Linux in it. */
class RiscvExampleTest {

    private static final long PERIOD = 2L * RiscvExample.HALF_PERIOD;
    private static final long PRINTING_CLOCKS = 4_000;
    private static final String GREETING = "Hola desde la CPU RISC-V\n¿Cómo te llamas?";

    private long now;

    private ExampleSimulation started() {
        ExampleSimulation simulation = new ExampleSimulation(RiscvExample.computer(), Map.of());
        run(simulation);
        return simulation;
    }

    private void run(ExampleSimulation simulation) {
        now += PRINTING_CLOCKS * PERIOD;
        simulation.runUntil(now);
    }

    private static String console(ExampleSimulation simulation) {
        return simulation.component(RiscvExample.CONSOLE_NAME, StandardComponentTypes.UART_16550).id().value();
    }

    private static String screen(ExampleSimulation simulation) {
        UartState state = (UartState) simulation.engine().snapshot().componentState(console(simulation));
        return state.screen().orElseThrow().frame().text().replaceAll(" +\n", "\n").stripTrailing();
    }

    private void type(ExampleSimulation simulation, String text) {
        simulation.engine().typeBytes(console(simulation), text.getBytes(StandardCharsets.UTF_8));
        run(simulation);
    }

    @Test
    void theExampleIsWiredAndExplainedCleanly() {
        ExampleChecks.assertExample(RiscvExample.computer());
    }

    @Test
    void theListingIsWhatTheRamHolds() {
        MemoryContents ram = RiscvExampleProgram.ram();
        String[] lines = RiscvExampleProgram.SOURCE.split("\n");
        for (int index = 0; index < lines.length; index++) {
            int address = 0x80000000 + index * 4;
            assertThat(lines[index]).startsWith(String.format("%08X  %08X  ", address, ram.word(index)));
            String written = lines[index].substring(20).replaceFirst("^[a-z]+: *", "").replaceFirst(";.*", "").strip();
            assertThat(written).as(lines[index]).isEqualTo(Rv32Disassembler.name(
                    new Instruction(address, (int) ram.word(index), Instruction.Form.FULL)));
        }
        assertThat(ram.word(lines.length)).as("the program ends before its texts").isZero();
    }

    @Test
    void itAsksForANameAndGreetsEachTime() {
        ExampleSimulation simulation = started();
        assertThat(screen(simulation)).isEqualTo(GREETING);

        type(simulation, "Ana\n");
        type(simulation, "José\n");

        assertThat(screen(simulation)).isEqualTo(GREETING + " Ana\n¡Hola, Ana!\n¿Cómo te llamas? José\n"
                + "¡Hola, José!\n¿Cómo te llamas?");
        assertThat(simulation.engine().snapshot().failure()).isEmpty();
        assertThat(simulation.engine().snapshot().problems()).isEmpty();
    }

    @Test
    void backspaceErasesTheLastLetterAndNeverTheQuestion() {
        ExampleSimulation simulation = started();

        type(simulation, "\u007FAnb\u007Fa\n");

        assertThat(screen(simulation)).isEqualTo(GREETING + " Ana\n¡Hola, Ana!\n¿Cómo te llamas?");
    }

    @Test
    void backspaceErasesALetterOfSeveralBytesWhole() {
        ExampleSimulation simulation = started();

        type(simulation, "Bego\u00F1\u007F\u00F1a\u007F\u007F\n");

        assertThat(screen(simulation)).isEqualTo(GREETING + " Bego\n¡Hola, Bego!\n¿Cómo te llamas?");
    }

    @Test
    void theNoteSaysHowToRunLinuxAndTheRomDescribesTheComputerToIt() {
        assertThat(RiscvExample.computer().document().labels()).anySatisfy(label -> assertThat(label.text())
                .contains("https://github.com/cnlohr/mini-rv32ima-images").contains("Importar…").contains("root"));
        assertThat(RiscvExampleProgram.rom().word(0x40)).as("the device tree's mark, highest byte first")
                .isEqualTo(0xEDFE0DD0L);
        assertThat(RiscvExampleProgram.rom().highestAddress()).isLessThan(512);
    }
}
