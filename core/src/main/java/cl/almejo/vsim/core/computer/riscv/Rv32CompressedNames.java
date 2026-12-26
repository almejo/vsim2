package cl.almejo.vsim.core.computer.riscv;

/**
 * The names of the instructions of 16 bits: {@code c.} and their own operands, taken from the instruction of 32 bits
 * each one stands for.
 */
final class Rv32CompressedNames {

    private static final String[] SMALL_OPERATIONS = {"c.sub ", "c.xor ", "c.or ", "c.and "};
    private static final int STACK_POINTER = 2;

    private Rv32CompressedNames() {
    }

    /** The name of {@code half} at {@code address}; {@code word} is what it expands to, which must be legal. */
    static String name(int address, int half, int word) {
        return switch (half & 3) {
            case 0 -> quadrantZero(half, word);
            case 1 -> quadrantOne(address, half, word);
            default -> quadrantTwo(half, word);
        };
    }

    private static String quadrantZero(int half, int word) {
        return switch (half >>> 13) {
            case 0b000 -> "c.addi4spn " + target(word) + ",sp," + Rv32Word.immediate(word);
            case 0b010 -> "c.lw " + Rv32Disassembler.loadOperands(word);
            default -> "c.sw " + Rv32Disassembler.storeOperands(word);
        };
    }

    private static String quadrantOne(int address, int half, int word) {
        return switch (half >>> 13) {
            case 0b000 -> word == Rv32Word.OPCODE_IMMEDIATE ? "c.nop" : "c.addi " + withConstant(word);
            case 0b001 -> "c.jal " + jumpTarget(address, word);
            case 0b010 -> "c.li " + withConstant(word);
            case 0b011 -> Rv32Word.target(word) == STACK_POINTER ? "c.addi16sp " + withConstant(word)
                    : "c.lui " + Rv32Disassembler.upperOperands(word);
            case 0b100 -> smallOperation(half, word);
            case 0b101 -> "c.j " + jumpTarget(address, word);
            case 0b110 -> "c.beqz " + branchOperands(address, word);
            default -> "c.bnez " + branchOperands(address, word);
        };
    }

    private static String smallOperation(int half, int word) {
        return switch (half >>> 10 & 3) {
            case 0 -> "c.srli " + withAmount(word);
            case 1 -> "c.srai " + withAmount(word);
            case 2 -> "c.andi " + withConstant(word);
            default -> SMALL_OPERATIONS[half >>> 5 & 3] + twoRegisters(word);
        };
    }

    private static String quadrantTwo(int half, int word) {
        return switch (half >>> 13) {
            case 0b000 -> "c.slli " + withAmount(word);
            case 0b010 -> "c.lwsp " + Rv32Disassembler.loadOperands(word);
            case 0b100 -> moveJumpOrAdd(half, word);
            default -> "c.swsp " + Rv32Disassembler.storeOperands(word);
        };
    }

    private static String moveJumpOrAdd(int half, int word) {
        boolean second = (half >>> 12 & 1) != 0;
        return switch (Rv32Word.opcode(word)) {
            case Rv32Word.OPCODE_SYSTEM -> "c.ebreak";
            case Rv32Word.OPCODE_JALR -> (second ? "c.jalr " : "c.jr ") + source(word);
            default -> (second ? "c.add " : "c.mv ") + twoRegisters(word);
        };
    }

    private static String target(int word) {
        return Rv32Disassembler.register(Rv32Word.target(word));
    }

    private static String source(int word) {
        return Rv32Disassembler.register(Rv32Word.source1(word));
    }

    private static String twoRegisters(int word) {
        return target(word) + "," + Rv32Disassembler.register(Rv32Word.source2(word));
    }

    private static String withConstant(int word) {
        return target(word) + "," + Rv32Word.immediate(word);
    }

    private static String withAmount(int word) {
        return target(word) + "," + Rv32Word.source2(word);
    }

    private static String jumpTarget(int address, int word) {
        return Rv32Disassembler.hexadecimal(address + Rv32Word.jumpOffset(word));
    }

    private static String branchOperands(int address, int word) {
        return source(word) + "," + Rv32Disassembler.hexadecimal(address + Rv32Word.branchOffset(word));
    }
}
