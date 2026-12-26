package cl.almejo.vsim.core.computer.riscv;

/** What the instructions compute, apart from where the operands come from. */
final class Rv32Alu {

    private Rv32Alu() {
    }

    /** The result of an operation on two registers, or on a register and a constant. */
    static int compute(Rv32Operation operation, int first, int second) {
        return switch (operation) {
            case ADD, ADDI -> first + second;
            case SUB -> first - second;
            case SLL, SLLI -> first << second;
            case SLT, SLTI -> first < second ? 1 : 0;
            case SLTU, SLTIU -> below(first, second) ? 1 : 0;
            case XOR, XORI -> first ^ second;
            case SRL, SRLI -> first >>> second;
            case SRA, SRAI -> first >> second;
            case OR, ORI -> first | second;
            case AND, ANDI -> first & second;
            default -> multiplyOrDivide(operation, first, second);
        };
    }

    /**
     * The M extension. Dividing by 0 gives all ones and leaves the dividend as the remainder; the lowest number by -1
     * gives itself and 0, which is what Java does too.
     */
    private static int multiplyOrDivide(Rv32Operation operation, int first, int second) {
        return switch (operation) {
            case MUL -> first * second;
            case MULH -> upper((long) first * second);
            case MULHSU -> upper(first * Integer.toUnsignedLong(second));
            case MULHU -> upper(Integer.toUnsignedLong(first) * Integer.toUnsignedLong(second));
            case DIV -> second == 0 ? -1 : first / second;
            case DIVU -> second == 0 ? -1 : Integer.divideUnsigned(first, second);
            case REM -> second == 0 ? first : first % second;
            case REMU -> second == 0 ? first : Integer.remainderUnsigned(first, second);
            default -> throw new IllegalArgumentException("Not a computation: " + operation);
        };
    }

    private static int upper(long product) {
        return (int) (product >>> Integer.SIZE);
    }

    private static boolean below(int first, int second) {
        return Integer.compareUnsigned(first, second) < 0;
    }

    static boolean isTaken(Rv32Operation branch, int first, int second) {
        return switch (branch) {
            case BEQ -> first == second;
            case BNE -> first != second;
            case BLT -> first < second;
            case BGE -> first >= second;
            case BLTU -> below(first, second);
            case BGEU -> !below(first, second);
            default -> throw new IllegalArgumentException("Not a branch: " + branch);
        };
    }

    /** The word an AMO writes back. */
    static int combine(Rv32Operation atomic, int memory, int operand) {
        return switch (atomic) {
            case AMOSWAP_W -> operand;
            case AMOADD_W -> memory + operand;
            case AMOXOR_W -> memory ^ operand;
            case AMOAND_W -> memory & operand;
            case AMOOR_W -> memory | operand;
            case AMOMIN_W -> Math.min(memory, operand);
            case AMOMAX_W -> Math.max(memory, operand);
            case AMOMINU_W -> below(memory, operand) ? memory : operand;
            case AMOMAXU_W -> below(memory, operand) ? operand : memory;
            default -> throw new IllegalArgumentException("Not an AMO: " + atomic);
        };
    }
}
