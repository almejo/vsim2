package cl.almejo.vsim.core.computer.riscv;

import java.util.Arrays;

/** The 32 registers at one instant, as an immutable copy. */
public final class Rv32Registers {

    /** How many registers there are, {@code x0} (always 0) included. */
    public static final int COUNT = 32;

    private final int[] values;

    /** A copy of {@code values}, one per register. */
    public Rv32Registers(int[] values) {
        if (values.length != COUNT || values[0] != 0) {
            throw new IllegalArgumentException("There must be 32 registers and x0 must be 0");
        }
        this.values = values.clone();
    }

    /** The value of {@code x<index>}. */
    public int get(int index) {
        return values[index];
    }

    void copyTo(int[] target) {
        System.arraycopy(values, 0, target, 0, COUNT);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Rv32Registers registers && Arrays.equals(values, registers.values);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(values);
    }

    @Override
    public String toString() {
        return Arrays.toString(values);
    }
}
