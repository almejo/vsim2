package cl.almejo.vsim.core.computer.sm83;

import java.util.Locale;

/**
 * The name of an instruction as the part shows it, in the usual assembler words with hexadecimal operands: «LD A,(HL)»,
 * «JP 0150», «JR -02», «LDH (FF40),A», «BIT 7,H». An operand not read yet is «??»; an opcode that does not exist is a
 * data byte, «DB D3». The words are the same in every language, so they are not in the bundles.
 */
public final class Sm83Disassembler {

    private static final String[] REGISTERS = {"B", "C", "D", "E", "H", "L", "(HL)", "A"};
    private static final String[] PAIRS = {"BC", "DE", "HL", "SP"};
    private static final String[] STACK_PAIRS = {"BC", "DE", "HL", "AF"};
    private static final String[] THROUGH_PAIRS = {"(BC)", "(DE)", "(HL+)", "(HL-)"};
    private static final String[] CONDITIONS = {"NZ", "Z", "NC", "C"};
    private static final String[] ALU = {"ADD A,", "ADC A,", "SUB ", "SBC A,", "AND ", "XOR ", "OR ", "CP "};
    private static final String[] ACCUMULATOR = {"RLCA", "RRCA", "RLA", "RRA", "DAA", "CPL", "SCF", "CCF"};
    private static final String[] ROTATIONS = {"RLC ", "RRC ", "RL ", "RR ", "SLA ", "SRA ", "SWAP ", "SRL "};
    private static final String[] BIT_OPERATIONS = {"", "BIT ", "RES ", "SET "};
    /** Column 1 of block 3 with bit 3 set: C9 D9 E9 F9. */
    private static final String[] RETURNS_AND_HL = {"RET", "RETI", "JP HL", "LD SP,HL"};
    private static final String UNKNOWN_BYTE = "??";

    private Sm83Disassembler() {
    }

    /**
     * The name of {@code opcode} (with {@code prefixed}, the byte after CB) whose bytes after the opcode are
     * {@code operand1} and {@code operand2}, each -1 when not read yet.
     */
    public static String name(int opcode, boolean prefixed, int operand1, int operand2) {
        if (prefixed) {
            return prefixedName(opcode);
        }
        Operands operands = new Operands(operand1, operand2);
        return switch (Sm83Opcode.block(opcode)) {
            case 0 -> Sm83BlockZeroNames.name(opcode, operands);
            case 1 -> opcode == Sm83Opcode.HALT ? "HALT" : "LD " + register(Sm83Opcode.middle(opcode)) + ","
                    + register(Sm83Opcode.low(opcode));
            case 2 -> ALU[Sm83Opcode.middle(opcode)] + register(Sm83Opcode.low(opcode));
            default -> blockThree(opcode, operands);
        };
    }

    /** The name of the instruction of {@code state}, with what it has read so far, or «INT 40» while serving one. */
    public static String name(Sm83State state) {
        if (state.servedInterrupt() != 0) {
            return "INT " + hexByte(Sm83ControlFlow.interruptVector(state.servedInterrupt()));
        }
        Sm83State.Instruction instruction = state.instruction();
        return name(instruction.opcode(), instruction.prefixed(), state.progress().operand1(),
                state.progress().operand2());
    }

    private static String prefixedName(int opcode) {
        int block = Sm83Opcode.block(opcode);
        String target = register(Sm83Opcode.low(opcode));
        if (block == 0) {
            return ROTATIONS[Sm83Opcode.middle(opcode)] + target;
        }
        return BIT_OPERATIONS[block] + Sm83Opcode.middle(opcode) + "," + target;
    }

    private static String blockThree(int opcode, Operands operands) {
        int middle = Sm83Opcode.middle(opcode);
        return switch (Sm83Opcode.low(opcode)) {
            case 0 -> blockThreeColumnZero(opcode, operands);
            case 1 -> Sm83Opcode.odd(opcode) ? RETURNS_AND_HL[Sm83Opcode.pair(opcode)]
                    : "POP " + STACK_PAIRS[Sm83Opcode.pair(opcode)];
            case 2 -> blockThreeColumnTwo(opcode, operands);
            case 3 -> blockThreeColumnThree(opcode, operands);
            case 4 -> middle < 4 ? "CALL " + condition(opcode) + "," + operands.word() : dataByte(opcode);
            case 5 -> blockThreeColumnFive(opcode, operands);
            case 6 -> ALU[middle] + operands.firstByte();
            default -> "RST " + hexByte(middle * Sm83Opcode.VECTOR_SPACING);
        };
    }

    private static String blockThreeColumnZero(int opcode, Operands operands) {
        return switch (Sm83Opcode.middle(opcode)) {
            case 4 -> "LDH (FF" + operands.firstByte() + "),A";
            case 5 -> "ADD SP," + operands.signedByte();
            case 6 -> "LDH A,(FF" + operands.firstByte() + ")";
            case 7 -> "LD HL,SP" + operands.signedByte();
            default -> "RET " + condition(opcode);
        };
    }

    private static String blockThreeColumnTwo(int opcode, Operands operands) {
        return switch (Sm83Opcode.middle(opcode)) {
            case 4 -> "LDH (C),A";
            case 5 -> "LD (" + operands.word() + "),A";
            case 6 -> "LDH A,(C)";
            case 7 -> "LD A,(" + operands.word() + ")";
            default -> "JP " + condition(opcode) + "," + operands.word();
        };
    }

    private static String blockThreeColumnThree(int opcode, Operands operands) {
        return switch (Sm83Opcode.middle(opcode)) {
            case 0 -> "JP " + operands.word();
            case 1 -> "CB";
            case 6 -> "DI";
            case 7 -> "EI";
            default -> dataByte(opcode);
        };
    }

    private static String blockThreeColumnFive(int opcode, Operands operands) {
        if (!Sm83Opcode.odd(opcode)) {
            return "PUSH " + STACK_PAIRS[Sm83Opcode.pair(opcode)];
        }
        return Sm83Opcode.pair(opcode) == 0 ? "CALL " + operands.word() : dataByte(opcode);
    }

    static String register(int code) {
        return REGISTERS[code];
    }

    static String pair(int code) {
        return PAIRS[code];
    }

    static String throughPair(int code) {
        return THROUGH_PAIRS[code];
    }

    static String accumulatorOperation(int code) {
        return ACCUMULATOR[code];
    }

    static String condition(int opcode) {
        return CONDITIONS[Sm83Opcode.condition(opcode)];
    }

    private static String dataByte(int opcode) {
        return "DB " + hexByte(opcode);
    }

    static String hexByte(int value) {
        return String.format(Locale.ROOT, "%02X", value);
    }

    /** The bytes after the opcode, each -1 when not read yet, as the name shows them. */
    record Operands(int first, int second) {

        String firstByte() {
            return byteOrUnknown(first);
        }

        /** The 16-bit operand, high byte first as it is written. */
        String word() {
            return byteOrUnknown(second) + byteOrUnknown(first);
        }

        /** A signed offset with its sign: «+05», «-02». */
        String signedByte() {
            if (first < 0) {
                return UNKNOWN_BYTE;
            }
            int offset = (byte) first;
            return (offset < 0 ? "-" : "+") + hexByte(Math.abs(offset));
        }

        private static String byteOrUnknown(int value) {
            return value < 0 ? UNKNOWN_BYTE : hexByte(value);
        }
    }
}
