package cl.almejo.vsim.core.computer.riscv;

/**
 * The instructions of 16 bits (the C extension): each one is the short form of one of 32, so {@link #expand} gives that
 * one and there is only one execution. The hints (forms that change nothing) come out as instructions that write
 * {@code x0} or keep a value.
 */
final class Rv32Compressed {

    /** What {@link #expand} answers for a reserved pattern: a word that is illegal too. */
    static final int ILLEGAL = 0;

    private static final int RETURN_ADDRESS = 1;
    private static final int STACK_POINTER = 2;
    /** The eight registers of the short fields start at x8. */
    private static final int FIRST_SMALL_REGISTER = 8;
    private static final int FUNCTION_ADD = 0;
    private static final int FUNCTION_SHIFT_LEFT = 1;
    private static final int FUNCTION_WORD = 2;
    private static final int FUNCTION_SHIFT_RIGHT = 5;
    private static final int FUNCTION_AND = 7;
    private static final int FUNCTION_EQUAL = 0;
    private static final int FUNCTION_NOT_EQUAL = 1;
    /** The bit of a shift's immediate that keeps the sign. */
    private static final int KEEP_SIGN = 0x400;
    private static final int EBREAK = 0x00100073;

    private Rv32Compressed() {
    }

    /** The two lowest bits are 11 only in an instruction of 32 bits. */
    static boolean isCompressed(int bits) {
        return (bits & 3) != 3;
    }

    /** The instruction of 32 bits that {@code half} stands for, or {@link #ILLEGAL}. */
    static int expand(int half) {
        return switch (half & 3) {
            case 0 -> quadrantZero(half);
            case 1 -> quadrantOne(half);
            case 2 -> quadrantTwo(half);
            default -> throw new IllegalArgumentException("Not 16 bits: " + Integer.toHexString(half));
        };
    }

    private static int quadrantZero(int half) {
        int low = small(half, 2);
        int high = small(half, 7);
        return switch (half >>> 13) {
            case 0b000 -> addToStackPointer(low, stackOffset(half));
            case 0b010 -> loadWord(low, high, smallOffset(half));
            case 0b110 -> Rv32Word.ofStoreWord(smallOffset(half), low, high);
            default -> ILLEGAL;
        };
    }

    private static int addToStackPointer(int target, int offset) {
        return offset == 0 ? ILLEGAL : add(target, STACK_POINTER, offset);
    }

    private static int quadrantOne(int half) {
        int register = register(half, 7);
        int immediate = signedImmediate(half);
        return switch (half >>> 13) {
            case 0b000 -> add(register, register, immediate);
            case 0b001 -> Rv32Word.ofJump(jumpOffset(half), RETURN_ADDRESS);
            case 0b010 -> add(register, 0, immediate);
            case 0b011 -> register == STACK_POINTER ? addToStackPointer(STACK_POINTER, stackAdjustment(half))
                    : loadUpper(register, immediate);
            case 0b100 -> smallOperation(half);
            case 0b101 -> Rv32Word.ofJump(jumpOffset(half), 0);
            case 0b110 -> Rv32Word.ofBranchOnZero(branchOffset(half), small(half, 7), FUNCTION_EQUAL);
            default -> Rv32Word.ofBranchOnZero(branchOffset(half), small(half, 7), FUNCTION_NOT_EQUAL);
        };
    }

    private static int loadUpper(int target, int immediate) {
        return immediate == 0 ? ILLEGAL : immediate << 12 | target << 7 | Rv32Word.OPCODE_LUI;
    }

    private static int smallOperation(int half) {
        int target = small(half, 7);
        return switch (half >>> 10 & 3) {
            case 0 -> shift(half, target, FUNCTION_SHIFT_RIGHT, 0);
            case 1 -> shift(half, target, FUNCTION_SHIFT_RIGHT, KEEP_SIGN);
            case 2 -> operationImmediate(target, target, FUNCTION_AND, signedImmediate(half));
            default -> onSmallRegisters(half, target, small(half, 2));
        };
    }

    private static int onSmallRegisters(int half, int target, int source) {
        if (highBit(half) != 0) {
            return ILLEGAL;
        }
        return switch (half >>> 5 & 3) {
            case 0 -> Rv32Word.ofRegisters(0x20, source, target, 0, target);
            case 1 -> Rv32Word.ofRegisters(0, source, target, 4, target);
            case 2 -> Rv32Word.ofRegisters(0, source, target, 6, target);
            default -> Rv32Word.ofRegisters(0, source, target, 7, target);
        };
    }

    private static int quadrantTwo(int half) {
        int register = register(half, 7);
        return switch (half >>> 13) {
            case 0b000 -> shift(half, register, FUNCTION_SHIFT_LEFT, 0);
            case 0b010 -> register == 0 ? ILLEGAL : loadWord(register, STACK_POINTER, stackLoadOffset(half));
            case 0b100 -> moveJumpOrAdd(half, register, register(half, 2));
            case 0b110 -> Rv32Word.ofStoreWord(stackStoreOffset(half), register(half, 2), STACK_POINTER);
            default -> ILLEGAL;
        };
    }

    private static int moveJumpOrAdd(int half, int register, int source) {
        boolean second = highBit(half) != 0;
        if (source != 0) {
            return Rv32Word.ofRegisters(0, source, second ? register : 0, FUNCTION_ADD, register);
        }
        if (register == 0) {
            return second ? EBREAK : ILLEGAL;
        }
        return Rv32Word.ofImmediate(0, register, 0, second ? RETURN_ADDRESS : 0, Rv32Word.OPCODE_JALR);
    }

    /** A shift by 32 or more is not of this processor: its patterns are free for others. */
    private static int shift(int half, int register, int function3, int kind) {
        return highBit(half) != 0 ? ILLEGAL
                : operationImmediate(register, register, function3, kind | register(half, 2));
    }

    private static int add(int target, int source, int immediate) {
        return operationImmediate(target, source, FUNCTION_ADD, immediate);
    }

    private static int operationImmediate(int target, int source, int function3, int immediate) {
        return Rv32Word.ofImmediate(immediate, source, function3, target, Rv32Word.OPCODE_IMMEDIATE);
    }

    private static int loadWord(int target, int base, int offset) {
        return Rv32Word.ofImmediate(offset, base, FUNCTION_WORD, target, Rv32Word.OPCODE_LOAD);
    }

    private static int register(int half, int shift) {
        return half >>> shift & 0x1F;
    }

    private static int small(int half, int shift) {
        return FIRST_SMALL_REGISTER + (half >>> shift & 7);
    }

    private static int highBit(int half) {
        return half >>> 12 & 1;
    }

    /** The {@code width} bits of {@code half} from bit {@code from}, moved to bit {@code to} of an immediate. */
    private static int field(int half, int from, int width, int to) {
        return (half >>> from & (1 << width) - 1) << to;
    }

    /** All ones above bit {@code to} when the immediate is negative: its sign is always bit 12. */
    private static int sign(int half, int to) {
        return -highBit(half) << to;
    }

    private static int signedImmediate(int half) {
        return sign(half, 5) | field(half, 2, 5, 0);
    }

    private static int stackOffset(int half) {
        return field(half, 11, 2, 4) | field(half, 7, 4, 6) | field(half, 6, 1, 2) | field(half, 5, 1, 3);
    }

    private static int smallOffset(int half) {
        return field(half, 10, 3, 3) | field(half, 6, 1, 2) | field(half, 5, 1, 6);
    }

    private static int stackAdjustment(int half) {
        return sign(half, 9) | field(half, 6, 1, 4) | field(half, 5, 1, 6) | field(half, 3, 2, 7)
                | field(half, 2, 1, 5);
    }

    private static int stackLoadOffset(int half) {
        return field(half, 12, 1, 5) | field(half, 4, 3, 2) | field(half, 2, 2, 6);
    }

    private static int stackStoreOffset(int half) {
        return field(half, 9, 4, 2) | field(half, 7, 2, 6);
    }

    private static int jumpOffset(int half) {
        return sign(half, 11) | field(half, 11, 1, 4) | field(half, 9, 2, 8) | field(half, 8, 1, 10)
                | field(half, 7, 1, 6) | field(half, 6, 1, 7) | field(half, 3, 3, 1) | field(half, 2, 1, 5);
    }

    private static int branchOffset(int half) {
        return sign(half, 8) | field(half, 10, 2, 3) | field(half, 5, 2, 6) | field(half, 3, 2, 1)
                | field(half, 2, 1, 5);
    }
}
