package cl.almejo.vsim.core.computer.sm83;

/** The names of the opcodes 00–3F for {@link Sm83Disassembler}: one column of the table per case. */
final class Sm83BlockZeroNames {

    private Sm83BlockZeroNames() {
    }

    static String name(int opcode, Sm83Disassembler.Operands operands) {
        int middle = Sm83Opcode.middle(opcode);
        int pair = Sm83Opcode.pair(opcode);
        boolean odd = Sm83Opcode.odd(opcode);
        return switch (Sm83Opcode.low(opcode)) {
            case 0 -> columnZero(opcode, operands);
            case 1 -> odd ? "ADD HL," + Sm83Disassembler.pair(pair)
                    : "LD " + Sm83Disassembler.pair(pair) + "," + operands.word();
            case 2 -> odd ? "LD A," + Sm83Disassembler.throughPair(pair)
                    : "LD " + Sm83Disassembler.throughPair(pair) + ",A";
            case 3 -> (odd ? "DEC " : "INC ") + Sm83Disassembler.pair(pair);
            case 4 -> "INC " + Sm83Disassembler.register(middle);
            case 5 -> "DEC " + Sm83Disassembler.register(middle);
            case 6 -> "LD " + Sm83Disassembler.register(middle) + "," + operands.firstByte();
            default -> Sm83Disassembler.accumulatorOperation(middle);
        };
    }

    private static String columnZero(int opcode, Sm83Disassembler.Operands operands) {
        return switch (Sm83Opcode.middle(opcode)) {
            case 0 -> "NOP";
            case 1 -> "LD (" + operands.word() + "),SP";
            case 2 -> "STOP";
            case 3 -> "JR " + operands.signedByte();
            default -> "JR " + Sm83Disassembler.condition(opcode) + "," + operands.signedByte();
        };
    }
}
