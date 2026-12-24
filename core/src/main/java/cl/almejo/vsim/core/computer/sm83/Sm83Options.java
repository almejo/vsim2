package cl.almejo.vsim.core.computer.sm83;

import java.util.Objects;

/**
 * The properties of the processor that change how it starts and reads: the part's «Arranque» (where the program counter
 * starts and which registers it starts with, one choice in the part) and «Lectura sin respuesta».
 *
 * @param startAddress      where the program counter starts after a reset, 0–FFFF
 * @param startRegisters    the other registers after a reset
 * @param unansweredReadsFF whether a read nobody answered (Z) reads FF, as in many real machines, instead of stopping
 * @param internalHighRam   whether FF80–FFFE (127 bytes) and IE at FFFF live inside the core: «RAM alta interna»
 */
public record Sm83Options(int startAddress, StartRegisters startRegisters, boolean unansweredReadsFF,
                          boolean internalHighRam) {

    private static final int LAST_ADDRESS = 0xFFFF;

    /** The registers after a reset, except the program counter, which is always {@code startAddress}. */
    public enum StartRegisters {
        /** Every register at zero, the stack pointer too. */
        ZERO,
        /** As a Game Boy leaves them after its start: AF 01B0, BC 0013, DE 00D8, HL 014D, SP FFFE. */
        GAME_BOY
    }

    /** Options with no high RAM inside: everything is outside, as in the first version of the core. */
    public Sm83Options(int startAddress, StartRegisters startRegisters, boolean unansweredReadsFF) {
        this(startAddress, startRegisters, unansweredReadsFF, false);
    }

    public Sm83Options {
        Objects.requireNonNull(startRegisters, "startRegisters");
        if (startAddress < 0 || startAddress > LAST_ADDRESS) {
            throw new IllegalArgumentException("The start address must be 0000–FFFF: " + startAddress);
        }
    }

    /** The part's defaults: start at 0000, registers at zero, an unanswered read stops, no high RAM inside. */
    public static Sm83Options defaults() {
        return new Sm83Options(0, StartRegisters.ZERO, false, false);
    }
}
