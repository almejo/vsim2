package cl.almejo.vsim.core.computer.sm83;

/**
 * The fields of an opcode, read as the regular table it is: {@code block} (bits 7–6), {@code middle} (bits 5–3, a
 * register, an operation or a condition) and {@code low} (bits 2–0, a register or a kind). A row of 8 registers is one
 * family, so the decoder goes by these fields instead of one class per instruction.
 */
final class Sm83Opcode {

    /** The opcode that announces a second opcode from the CB table. */
    static final int PREFIX = 0xCB;
    static final int HALT = 0x76;
    static final int JUMP = 0xC3;
    static final int CALL = 0xCD;
    static final int RETURN = 0xC9;
    static final int RETURN_FROM_INTERRUPT = 0xD9;
    static final int JUMP_TO_HL = 0xE9;
    static final int ADD_STACK_POINTER = 0xE8;
    static final int LOAD_HL_STACK_POINTER = 0xF8;
    /** The vectors of RST and of the interrupts are this far apart: 00 08 10 ... and 40 48 50 ... */
    static final int VECTOR_SPACING = 8;

    private Sm83Opcode() {
    }

    static int block(int opcode) {
        return opcode >> 6;
    }

    static int middle(int opcode) {
        return opcode >> 3 & 7;
    }

    static int low(int opcode) {
        return opcode & 7;
    }

    /** The register pair (BC DE HL SP/AF) of bits 5–4. */
    static int pair(int opcode) {
        return opcode >> 4 & 3;
    }

    /** Bit 3: in a pair column, the second instruction of the two (ADD HL after LD rr, POP family and so on). */
    static boolean odd(int opcode) {
        return (opcode & 8) != 0;
    }

    /** The condition (NZ Z NC C) of bits 4–3. */
    static int condition(int opcode) {
        return opcode >> 3 & 3;
    }
}
