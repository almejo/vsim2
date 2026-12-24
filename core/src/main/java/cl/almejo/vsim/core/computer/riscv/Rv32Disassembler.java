package cl.almejo.vsim.core.computer.riscv;

import java.util.Locale;

/**
 * The name of an instruction as the part shows it: the official mnemonic, the ABI names of the registers and the
 * address where a jump goes: «addi sp,sp,-16», «lw a0,4(sp)», «beq a0,zero,0x1020», «c.jr ra». What is not an
 * instruction is «illegal» and its bits. The words are the same in every language, so they are not in the bundles.
 */
public final class Rv32Disassembler {

    private static final String[] REGISTERS = {"zero", "ra", "sp", "gp", "tp", "t0", "t1", "t2", "s0", "s1", "a0",
        "a1", "a2", "a3", "a4", "a5", "a6", "a7", "s2", "s3", "s4", "s5", "s6", "s7", "s8", "s9", "s10", "s11", "t3",
        "t4", "t5", "t6"};
    /** Acquire and release, the two lowest bits of an atomic instruction's function. */
    private static final String[] ORDERS = {"", ".rl", ".aq", ".aqrl"};
    /** What a fence orders: devices read and written, memory read and written. */
    private static final String FENCED = "iorw";
    private static final int FENCED_BITS = 0xF;

    private Rv32Disassembler() {
    }

    /** The name of {@code instruction}, empty when there is none or an interrupt took its place. */
    public static String name(Rv32State.Instruction instruction) {
        int bits = instruction.bits();
        return switch (instruction.form()) {
            case NONE, INTERRUPT -> "";
            case FULL -> fullName(instruction.address(), bits);
            case COMPRESSED -> {
                int word = Rv32Compressed.expand(bits);
                yield word == Rv32Compressed.ILLEGAL ? String.format(Locale.ROOT, "illegal 0x%04x", bits)
                        : Rv32CompressedNames.name(instruction.address(), bits, word);
            }
        };
    }

    /** The ABI name of {@code x<index>}: «zero», «ra», «sp»… */
    public static String register(int index) {
        return REGISTERS[index];
    }

    private static String fullName(int address, int word) {
        Rv32Operation operation = Rv32Decoder.operation(word);
        String mnemonic = operation.name().toLowerCase(Locale.ROOT).replace('_', '.');
        String target = register(Rv32Word.target(word));
        String first = register(Rv32Word.source1(word));
        String second = register(Rv32Word.source2(word));
        String operands = switch (operation.format()) {
            case UPPER -> upperOperands(word);
            case JUMP -> target + "," + hexadecimal(address + Rv32Word.jumpOffset(word));
            case JUMP_REGISTER, LOAD -> loadOperands(word);
            case BRANCH -> first + "," + second + "," + hexadecimal(address + Rv32Word.branchOffset(word));
            case STORE -> storeOperands(word);
            case IMMEDIATE -> target + "," + first + "," + Rv32Word.immediate(word);
            case SHIFT -> target + "," + first + "," + Rv32Word.source2(word);
            case REGISTERS -> target + "," + first + "," + second;
            case LOAD_RESERVED -> target + ",(" + first + ")";
            case STORE_CONDITIONAL, ATOMIC -> target + "," + second + ",(" + first + ")";
            case CONTROL -> target + "," + Rv32Csr.name(Rv32Word.control(word)) + "," + first;
            case CONTROL_IMMEDIATE -> target + "," + Rv32Csr.name(Rv32Word.control(word)) + ","
                    + Rv32Word.source1(word);
            case FENCE -> fenced(word >>> 24) + "," + fenced(word >>> 20);
            case PLAIN -> "";
            case ILLEGAL -> String.format(Locale.ROOT, "0x%08x", word);
        };
        return operands.isEmpty() ? mnemonic : mnemonic + order(operation, word) + " " + operands;
    }

    private static String order(Rv32Operation operation, int word) {
        return switch (operation.format()) {
            case LOAD_RESERVED, STORE_CONDITIONAL, ATOMIC -> ORDERS[Rv32Word.function7(word) & 3];
            default -> "";
        };
    }

    private static String fenced(int bits) {
        if ((bits & FENCED_BITS) == 0) {
            return "0";
        }
        StringBuilder letters = new StringBuilder();
        for (int index = 0; index < FENCED.length(); index++) {
            if ((bits >>> FENCED.length() - 1 - index & 1) != 0) {
                letters.append(FENCED.charAt(index));
            }
        }
        return letters.toString();
    }

    static String upperOperands(int word) {
        return register(Rv32Word.target(word)) + "," + hexadecimal(word >>> 12);
    }

    static String loadOperands(int word) {
        return register(Rv32Word.target(word)) + "," + Rv32Word.immediate(word) + "("
                + register(Rv32Word.source1(word)) + ")";
    }

    static String storeOperands(int word) {
        return register(Rv32Word.source2(word)) + "," + Rv32Word.storeOffset(word) + "("
                + register(Rv32Word.source1(word)) + ")";
    }

    static String hexadecimal(int value) {
        return "0x" + Integer.toHexString(value);
    }
}
