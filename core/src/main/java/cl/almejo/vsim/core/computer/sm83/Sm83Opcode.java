package cl.almejo.vsim.core.computer.sm83;

/**
 * The fields of an opcode, read as the regular table it is: {@code block} (bits 7–6), {@code middle} (bits 5–3, a
 * register, an operation or a condition) and {@code low} (bits 2–0, a register or a kind). A row of 8 registers is one
 * family, so the decoder goes by these fields instead of one class per instruction.
 */
final class Sm83Opcode {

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
