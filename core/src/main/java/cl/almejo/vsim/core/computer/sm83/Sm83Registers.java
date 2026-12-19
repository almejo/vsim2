package cl.almejo.vsim.core.computer.sm83;

/**
 * The registers of the processor while it runs, changed in place cycle by cycle; {@link Sm83State} is their immutable
 * copy. Registers are reached by the 3-bit code the opcodes use (B C D E H L (HL) A) and pairs by their 2-bit code
 * (BC DE HL SP, or BC DE HL AF for PUSH and POP).
 */
final class Sm83Registers {

    static final int FLAG_ZERO = 0x80;
    static final int FLAG_SUBTRACT = 0x40;
    static final int FLAG_HALF_CARRY = 0x20;
    static final int FLAG_CARRY = 0x10;
    /** The code of «(HL)» among the 8-bit registers: the byte in memory at HL, not a register. */
    static final int CODE_MEMORY = 6;
    /** The code of the stack pointer among the pairs (AF for PUSH and POP). */
    static final int CODE_STACK_POINTER = 3;

    private static final int BYTE = 0xFF;
    private static final int WORD = 0xFFFF;
    /** The low four bits of F do not exist: they always read 0. */
    private static final int FLAGS_MASK = 0xF0;

    int a;
    int f;
    int b;
    int c;
    int d;
    int e;
    int h;
    int l;
    int sp;
    int pc;

    /** The 8-bit register of {@code code}; never {@link #CODE_MEMORY}. */
    int get(int code) {
        return switch (code) {
            case 0 -> b;
            case 1 -> c;
            case 2 -> d;
            case 3 -> e;
            case 4 -> h;
            case 5 -> l;
            case 7 -> a;
            default -> throw new IllegalArgumentException("Not a register: " + code);
        };
    }

    void set(int code, int value) {
        int masked = value & BYTE;
        switch (code) {
            case 0 -> b = masked;
            case 1 -> c = masked;
            case 2 -> d = masked;
            case 3 -> e = masked;
            case 4 -> h = masked;
            case 5 -> l = masked;
            case 7 -> a = masked;
            default -> throw new IllegalArgumentException("Not a register: " + code);
        }
    }

    /** The pair of {@code code}: BC, DE, HL or SP. */
    int pair(int code) {
        return code == CODE_STACK_POINTER ? sp : get(code * 2) << 8 | get(code * 2 + 1);
    }

    void setPair(int code, int value) {
        if (code == CODE_STACK_POINTER) {
            sp = value & WORD;
        } else {
            set(code * 2, value >> 8);
            set(code * 2 + 1, value);
        }
    }

    /** The pair of {@code code} for PUSH and POP: BC, DE, HL or AF. */
    int stackPair(int code) {
        return code == CODE_STACK_POINTER ? a << 8 | f : pair(code);
    }

    void setStackPair(int code, int value) {
        if (code == CODE_STACK_POINTER) {
            a = value >> 8 & BYTE;
            f = value & FLAGS_MASK;
        } else {
            setPair(code, value);
        }
    }

    int hl() {
        return h << 8 | l;
    }

    void setHl(int value) {
        h = value >> 8 & BYTE;
        l = value & BYTE;
    }

    boolean flag(int mask) {
        return (f & mask) != 0;
    }

    int carry() {
        return flag(FLAG_CARRY) ? 1 : 0;
    }

    void setFlags(boolean zero, boolean subtract, boolean halfCarry, boolean carry) {
        f = (zero ? FLAG_ZERO : 0) | (subtract ? FLAG_SUBTRACT : 0) | (halfCarry ? FLAG_HALF_CARRY : 0)
                | (carry ? FLAG_CARRY : 0);
    }

    /** Whether the condition of {@code code} holds: NZ, Z, NC or C. */
    boolean condition(int code) {
        boolean flagSet = flag(code < 2 ? FLAG_ZERO : FLAG_CARRY);
        return flagSet == ((code & 1) == 1);
    }

    /** The byte at the program counter was read: it moves on. */
    void advance() {
        pc = pc + 1 & WORD;
    }
}
