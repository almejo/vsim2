package cl.almejo.vsim.core.computer.riscv;

import java.util.Arrays;

/** The 32 registers while the core runs, and which one the last edge wrote. */
final class Rv32RegisterFile {

    private final int[] values = new int[Rv32Registers.COUNT];
    private int changed;

    void beginEdge() {
        changed = 0;
    }

    int get(int index) {
        return values[index];
    }

    /** Writes {@code x<index>}; {@code x0} stays 0. */
    void set(int index, int value) {
        if (index != 0) {
            values[index] = value;
            changed = index;
        }
    }

    /** The register the last edge wrote, 0 when none. */
    int changed() {
        return changed;
    }

    void clear() {
        Arrays.fill(values, 0);
        changed = 0;
    }

    Rv32Registers copy() {
        return new Rv32Registers(values);
    }

    void restore(Rv32Registers registers, int changedRegister) {
        registers.copyTo(values);
        changed = changedRegister;
    }
}
