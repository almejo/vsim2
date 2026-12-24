package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.component.VisibleState.Cpu6502State;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.w65c02.W65c02Disassembler;
import cl.almejo.vsim.core.computer.w65c02.W65c02Opcode;
import cl.almejo.vsim.core.computer.w65c02.W65c02State;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** «Un computador con 6502» is wired and explained cleanly, greets, and counts each press of its button once. */
class Cpu6502ExampleTest {

    /** The clock of the example: 250 up, 250 down. */
    private static final long PERIOD = 500;
    private static final long GREETING_CYCLES = 450;
    private static final long PRESS_CYCLES = 60;
    private static final Pattern INSTRUCTION =
            Pattern.compile("([0-9A-F]{4})  ((?:[0-9A-F]{2} )+) *(?:[a-z]+: )?([A-Z]{3}(?: [^ ;]+)?).*");

    private long now;

    private ExampleSimulation greeted() {
        ExampleSimulation simulation = new ExampleSimulation(Cpu6502Example.computer(), Map.of());
        run(simulation, GREETING_CYCLES);
        return simulation;
    }

    private void run(ExampleSimulation simulation, long cycles) {
        now += cycles * PERIOD;
        simulation.runUntil(now);
    }

    private static String screen(ExampleSimulation simulation) {
        String terminal = simulation.component("Terminal", StandardComponentTypes.TERMINAL).id().value();
        return simulation.engine().terminal(terminal).orElseThrow().screen().frame().text().stripTrailing();
    }

    private static W65c02State cpu(ExampleSimulation simulation) {
        String cpu = simulation.component("CPU", StandardComponentTypes.CPU_6502).id().value();
        return ((Cpu6502State) simulation.engine().snapshot().componentState(cpu)).state();
    }

    private void press(ExampleSimulation simulation, long cyclesHeld) {
        String button = simulation.component("Botón", StandardComponentTypes.PUSH_BUTTON).id().value();
        simulation.engine().setInput(button, Value.ONE);
        run(simulation, cyclesHeld);
        simulation.engine().setInput(button, Value.ZERO);
        run(simulation, PRESS_CYCLES);
    }

    @Test
    void theExampleIsWiredAndExplainedCleanly() {
        ExampleChecks.assertExample(Cpu6502Example.computer());
    }

    @Test
    void theListingIsWhatTheRomHolds() {
        MemoryContents rom = Cpu6502Example.programContents();
        int instructions = 0;
        for (String line : Cpu6502Example.SOURCE.split("\n")) {
            Matcher matcher = INSTRUCTION.matcher(line);
            if (!matcher.matches()) {
                continue;
            }
            int address = Integer.parseInt(matcher.group(1), 16);
            String[] bytes = matcher.group(2).trim().split(" ");
            for (int index = 0; index < bytes.length; index++) {
                assertThat(rom.word(address + index)).as(line).isEqualTo(Integer.parseInt(bytes[index], 16));
            }
            int code = (int) rom.word(address);
            assertThat(W65c02Opcode.of(code).mode().bytes()).as(line).isEqualTo(bytes.length);
            String text = W65c02Disassembler.text(address, code, (int) rom.word(address + 1),
                    (int) rom.word(address + 2));
            assertThat(text).as(line).startsWith(matcher.group(3).split(" ")[0]);
            instructions++;
        }
        assertThat(instructions).isEqualTo(24);
    }

    @Test
    void itGreetsAndSleeps() {
        ExampleSimulation simulation = greeted();

        assertThat(screen(simulation)).isEqualTo("HOLA MUNDO");
        assertThat(cpu(simulation).mode()).isEqualTo(W65c02State.Mode.WAITING);
        assertThat(simulation.engine().snapshot().failure()).isEmpty();
        assertThat(simulation.engine().snapshot().problems()).isEmpty();
    }

    @Test
    void eachPressCountsOnceHoweverLongItLastsAndTenGoesBackToZero() {
        ExampleSimulation simulation = greeted();
        press(simulation, 5);
        press(simulation, 200);
        assertThat(screen(simulation)).isEqualTo("HOLA MUNDO\n12");
        for (int press = 0; press < 8; press++) {
            press(simulation, 5);
        }
        assertThat(screen(simulation)).isEqualTo("HOLA MUNDO\n1234567890");
        assertThat(simulation.engine().snapshot().problems()).isEmpty();
    }
}
