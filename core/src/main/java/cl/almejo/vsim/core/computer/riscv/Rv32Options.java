package cl.almejo.vsim.core.computer.riscv;

import java.util.Objects;

/**
 * The properties of the processor that change how it starts and reads: «Dirección inicial» and «Lectura sin respuesta».
 *
 * @param startAddress   where the program counter starts after a reset: any even address of 32 bits
 * @param unansweredRead what a read that nobody answered does
 */
public record Rv32Options(int startAddress, UnansweredRead unansweredRead) {

    /** What happens when a byte the processor needs is not a defined value. */
    public enum UnansweredRead {
        /** The processor stops with an {@link Rv32Problem} until a reset. */
        STOP,
        /** The program gets the access fault of a real processor: of a fetch, a load, or a store or AMO. */
        ACCESS_FAULT
    }

    public Rv32Options {
        Objects.requireNonNull(unansweredRead, "unansweredRead");
        if ((startAddress & 1) != 0) {
            throw new IllegalArgumentException("The start address must be even: "
                    + Integer.toHexString(startAddress));
        }
    }

    /** The part's defaults: start at 0, an unanswered read stops. */
    public static Rv32Options defaults() {
        return new Rv32Options(0, UnansweredRead.STOP);
    }
}
