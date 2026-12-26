package cl.almejo.vsim.core.computer.riscv;

import static cl.almejo.vsim.core.computer.riscv.Rv32Operation.ILLEGAL;

/**
 * Says which instruction a word of 32 bits is. It is the only place that knows what is legal: the execution and the
 * disassembler both ask here. The operands are taken from the word itself (see {@link Rv32Word}), so running an
 * instruction allocates nothing.
 */
final class Rv32Decoder {

    private static final Rv32Operation[] BRANCHES = {Rv32Operation.BEQ, Rv32Operation.BNE, ILLEGAL, ILLEGAL,
        Rv32Operation.BLT, Rv32Operation.BGE, Rv32Operation.BLTU, Rv32Operation.BGEU};
    private static final Rv32Operation[] LOADS = {Rv32Operation.LB, Rv32Operation.LH, Rv32Operation.LW, ILLEGAL,
        Rv32Operation.LBU, Rv32Operation.LHU, ILLEGAL, ILLEGAL};
    private static final Rv32Operation[] STORES = {Rv32Operation.SB, Rv32Operation.SH, Rv32Operation.SW, ILLEGAL,
        ILLEGAL, ILLEGAL, ILLEGAL, ILLEGAL};
    /** With a constant; the two shifts look at the upper bits too. */
    private static final Rv32Operation[] IMMEDIATES = {Rv32Operation.ADDI, Rv32Operation.SLLI, Rv32Operation.SLTI,
        Rv32Operation.SLTIU, Rv32Operation.XORI, Rv32Operation.SRLI, Rv32Operation.ORI, Rv32Operation.ANDI};
    private static final Rv32Operation[] REGISTERS = {Rv32Operation.ADD, Rv32Operation.SLL, Rv32Operation.SLT,
        Rv32Operation.SLTU, Rv32Operation.XOR, Rv32Operation.SRL, Rv32Operation.OR, Rv32Operation.AND};
    private static final Rv32Operation[] MULTIPLICATIONS = {Rv32Operation.MUL, Rv32Operation.MULH,
        Rv32Operation.MULHSU, Rv32Operation.MULHU, Rv32Operation.DIV, Rv32Operation.DIVU, Rv32Operation.REM,
        Rv32Operation.REMU};

    /** On a control register; the first function is for the instructions without operands. */
    private static final Rv32Operation[] CONTROLS = {ILLEGAL, Rv32Operation.CSRRW, Rv32Operation.CSRRS,
        Rv32Operation.CSRRC, ILLEGAL, Rv32Operation.CSRRWI, Rv32Operation.CSRRSI, Rv32Operation.CSRRCI};

    private static final int SHIFT_LEFT = 1;
    private static final int SHIFT_RIGHT = 5;
    private static final int FUNCTION_MULTIPLY = 0x01;
    /** The upper bits that turn an addition into a subtraction and a right shift into the one that keeps the sign. */
    private static final int FUNCTION_ALTERNATE = 0x20;
    private static final int FUNCTION_WORD = 2;

    private static final int ECALL = 0x00000073;
    private static final int EBREAK = 0x00100073;
    private static final int WFI = 0x10500073;
    private static final int MRET = 0x30200073;

    private Rv32Decoder() {
    }

    static Rv32Operation operation(int word) {
        int function3 = Rv32Word.function3(word);
        return switch (Rv32Word.opcode(word)) {
            case Rv32Word.OPCODE_LUI -> Rv32Operation.LUI;
            case Rv32Word.OPCODE_AUIPC -> Rv32Operation.AUIPC;
            case Rv32Word.OPCODE_JAL -> Rv32Operation.JAL;
            case Rv32Word.OPCODE_JALR -> function3 == 0 ? Rv32Operation.JALR : ILLEGAL;
            case Rv32Word.OPCODE_BRANCH -> BRANCHES[function3];
            case Rv32Word.OPCODE_LOAD -> LOADS[function3];
            case Rv32Word.OPCODE_STORE -> STORES[function3];
            case Rv32Word.OPCODE_IMMEDIATE -> withImmediate(function3, Rv32Word.function7(word));
            case Rv32Word.OPCODE_REGISTERS -> onRegisters(function3, Rv32Word.function7(word));
            case Rv32Word.OPCODE_ATOMIC -> function3 == FUNCTION_WORD ? atomic(word) : ILLEGAL;
            case Rv32Word.OPCODE_FENCE -> fence(function3);
            case Rv32Word.OPCODE_SYSTEM -> function3 == 0 ? withoutOperands(word) : CONTROLS[function3];
            default -> ILLEGAL;
        };
    }

    private static Rv32Operation withImmediate(int function3, int function7) {
        if (function3 == SHIFT_RIGHT && function7 == FUNCTION_ALTERNATE) {
            return Rv32Operation.SRAI;
        }
        boolean shift = function3 == SHIFT_LEFT || function3 == SHIFT_RIGHT;
        return shift && function7 != 0 ? ILLEGAL : IMMEDIATES[function3];
    }

    private static Rv32Operation onRegisters(int function3, int function7) {
        return switch (function7) {
            case 0 -> REGISTERS[function3];
            case FUNCTION_MULTIPLY -> MULTIPLICATIONS[function3];
            case FUNCTION_ALTERNATE -> switch (function3) {
                case 0 -> Rv32Operation.SUB;
                case SHIFT_RIGHT -> Rv32Operation.SRA;
                default -> ILLEGAL;
            };
            default -> ILLEGAL;
        };
    }

    /** The two lowest bits of the function (acquire and release) order several harts: here they change nothing. */
    private static Rv32Operation atomic(int word) {
        return switch (Rv32Word.function7(word) >>> 2) {
            case 0x00 -> Rv32Operation.AMOADD_W;
            case 0x01 -> Rv32Operation.AMOSWAP_W;
            case 0x02 -> Rv32Word.source2(word) == 0 ? Rv32Operation.LR_W : ILLEGAL;
            case 0x03 -> Rv32Operation.SC_W;
            case 0x04 -> Rv32Operation.AMOXOR_W;
            case 0x08 -> Rv32Operation.AMOOR_W;
            case 0x0C -> Rv32Operation.AMOAND_W;
            case 0x10 -> Rv32Operation.AMOMIN_W;
            case 0x14 -> Rv32Operation.AMOMAX_W;
            case 0x18 -> Rv32Operation.AMOMINU_W;
            case 0x1C -> Rv32Operation.AMOMAXU_W;
            default -> ILLEGAL;
        };
    }

    /** The other fields of a fence are for finer ones: whatever they hold, it is a fence. */
    private static Rv32Operation fence(int function3) {
        return switch (function3) {
            case 0 -> Rv32Operation.FENCE;
            case 1 -> Rv32Operation.FENCE_I;
            default -> ILLEGAL;
        };
    }

    private static Rv32Operation withoutOperands(int word) {
        return switch (word) {
            case ECALL -> Rv32Operation.ECALL;
            case EBREAK -> Rv32Operation.EBREAK;
            case WFI -> Rv32Operation.WFI;
            case MRET -> Rv32Operation.MRET;
            default -> ILLEGAL;
        };
    }
}
