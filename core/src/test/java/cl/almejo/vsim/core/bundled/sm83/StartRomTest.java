package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.computer.sm83.Sm83State;
import org.junit.jupiter.api.Test;

/** The program of the Start ROM, run by both processors. */
class StartRomTest {

    private static final int ENTRY = 0x100;
    private static final int ADDRESSES = 0x10000;
    private static final int MOST_CYCLES = 100;

    /** Both processors together, from everything at zero to the cartridge's first instruction. */
    @Test
    void itLeavesTheRegistersAsTheBiosDoes() {
        int[] memory = new int[ADDRESSES];
        System.arraycopy(StartRom.bytes(), 0, memory, 0, StartRom.SIZE);
        CoreComparison comparison = new CoreComparison(memory);
        int cycles = 0;
        while (comparison.state().instruction().address() < ENTRY) {
            comparison.run(1);
            cycles++;
            assertThat(cycles).as("cycles to reach 0100").isLessThan(MOST_CYCLES);
        }
        Sm83State.Registers registers = comparison.state().registers();
        assertThat(comparison.state().instruction().address()).isEqualTo(ENTRY);
        assertThat(new int[] {registers.a(), registers.f(), registers.b(), registers.c(), registers.d(),
                registers.e(), registers.h(), registers.l(), registers.sp()})
                .containsExactly(0x01, 0xB0, 0x00, 0x13, 0x00, 0xD8, 0x01, 0x4D, 0xFFFE);
    }
}
