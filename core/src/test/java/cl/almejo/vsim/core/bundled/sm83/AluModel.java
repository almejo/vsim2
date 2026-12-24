package cl.almejo.vsim.core.bundled.sm83;

/**
 * What the ALU's sheet must give, in plain Java and with the arithmetic of the books (a subtraction subtracts, a borrow
 * is a digit too small), not with the circuit's adder: a mistake of one is not a mistake of the other.
 */
final class AluModel {

    static final int ZERO = 0b1000;
    static final int SUBTRACT = 0b0100;
    static final int HALF_CARRY = 0b0010;
    static final int CARRY = 0b0001;

    private static final int BYTE = 0xFF;

    private final MicroRow row;
    private final Inputs inputs;

    /** The signals that enter the sheet; {@code flags} is Z N H C from bit 3 to bit 0. */
    record Inputs(int opcode, int data, int latch, int accumulator, int registerLow, int registerMiddle, int pair,
                  int pairHl, int programCounter, int stackPointer, int flags, int keptCarry) {
    }

    /** What leaves it. The carry is the adder's own: 1 after a subtraction that did not borrow. */
    record Outcome(int result, int flags, int carry) {
    }

    /** The result, and the carries as H and C would show them: a borrow is a 1. */
    private record Worked(int result, boolean halfCarry, boolean carry, boolean borrows) {

        static Worked logic(int result, boolean halfCarry) {
            return new Worked(result, halfCarry, false, false);
        }

        static Worked shifted(int result, int carry) {
            return new Worked(result & BYTE, false, carry != 0, false);
        }
    }

    private AluModel(MicroRow row, Inputs inputs) {
        this.row = row;
        this.inputs = inputs;
    }

    static Outcome of(MicroRow row, Inputs inputs) {
        return new AluModel(row, inputs).outcome();
    }

    private Outcome outcome() {
        Worked worked = work(left(), right());
        return new Outcome(worked.result, flags(worked), worked.carry != worked.borrows ? 1 : 0);
    }

    private boolean flag(int mask) {
        return (inputs.flags & mask) != 0;
    }

    private int operation() {
        return inputs.opcode / 8 % 8;
    }

    private int left() {
        return switch ((MicroSignals.OperandA) row.get(MicroField.OPERAND_A)) {
            case ZERO -> 0;
            case ONES -> BYTE;
            case ACCUMULATOR -> inputs.accumulator;
            case H -> inputs.pairHl / 256;
            case L -> inputs.pairHl % 256;
            case STACK_POINTER_LOW -> inputs.stackPointer % 256;
        };
    }

    private int right() {
        return switch ((MicroSignals.OperandB) row.get(MicroField.OPERAND_B)) {
            case DATA -> inputs.data;
            case LATCH -> inputs.latch;
            case REGISTER_LOW -> inputs.registerLow;
            case REGISTER_MIDDLE -> inputs.registerMiddle;
            case ACCUMULATOR -> inputs.accumulator;
            case PAIR_LOW -> inputs.pair % 256;
            case PAIR_HIGH -> inputs.pair / 256;
            case PROGRAM_COUNTER_LOW -> inputs.programCounter % 256;
            case PROGRAM_COUNTER_HIGH -> inputs.programCounter / 256;
            case DECIMAL_CORRECTION -> correction();
        };
    }

    private int correction() {
        boolean afterAddition = !flag(SUBTRACT);
        int correction = 0;
        if (flag(HALF_CARRY) || afterAddition && inputs.accumulator % 16 >= 10) {
            correction += 0x06;
        }
        if (flag(CARRY) || afterAddition && inputs.accumulator >= 0x9A) {
            correction += 0x60;
        }
        return correction;
    }

    private Worked work(int left, int right) {
        return switch ((MicroSignals.Operation) row.get(MicroField.OPERATION)) {
            case ADD -> add(left, right, 0);
            case ADD_ONE -> add(left, right, 1);
            case ADD_KEPT_CARRY -> add(left, right, inputs.keptCarry);
            case XOR -> Worked.logic(left ^ right, false);
            case DECIMAL -> new Worked(left + (flag(SUBTRACT) ? -right : right) & BYTE, false, right >= 0x60, false);
            case OPCODE -> arithmetic(left, right);
            case ROTATE -> rotate(right);
            case BITS -> changeBit(right);
        };
    }

    private static Worked add(int left, int right, int carry) {
        return new Worked((left + right + carry) % 256, left % 16 + right % 16 + carry > 15,
                left + right + carry > BYTE, false);
    }

    private static Worked subtract(int left, int right, int borrow) {
        return new Worked(Math.floorMod(left - right - borrow, 256), left % 16 < right % 16 + borrow,
                left < right + borrow, true);
    }

    private Worked arithmetic(int left, int right) {
        int carry = flag(CARRY) ? 1 : 0;
        return switch (operation()) {
            case 0 -> add(left, right, 0);
            case 1 -> add(left, right, carry);
            case 3 -> subtract(left, right, carry);
            case 4 -> Worked.logic(left & right, true);
            case 5 -> Worked.logic(left ^ right, false);
            case 6 -> Worked.logic(left | right, false);
            default -> subtract(left, right, 0);
        };
    }

    private Worked rotate(int value) {
        int carry = flag(CARRY) ? 1 : 0;
        int top = value / 128;
        int bottom = value % 2;
        return switch (operation()) {
            case 0 -> Worked.shifted(2 * value + top, top);
            case 1 -> Worked.shifted(value / 2 + 128 * bottom, bottom);
            case 2 -> Worked.shifted(2 * value + carry, top);
            case 3 -> Worked.shifted(value / 2 + 128 * carry, bottom);
            case 4 -> Worked.shifted(2 * value, top);
            case 5 -> Worked.shifted(value / 2 + 128 * top, bottom);
            case 6 -> Worked.shifted(value / 16 + 16 * (value % 16), 0);
            default -> Worked.shifted(value / 2, bottom);
        };
    }

    private Worked changeBit(int value) {
        int bit = 1 << operation();
        boolean set = (value & bit) != 0;
        return Worked.logic(switch (inputs.opcode / 64) {
            case 1 -> set ? bit : 0;
            case 2 -> set ? value - bit : value;
            default -> set ? value : value + bit;
        }, false);
    }

    private int flags(Worked worked) {
        boolean zero = switch ((MicroSignals.ZeroFlag) row.get(MicroField.ZERO_FLAG)) {
            case KEEP -> flag(ZERO);
            case CLEAR -> false;
            case RESULT -> worked.result == 0;
        };
        boolean subtract = switch ((MicroSignals.SubtractFlag) row.get(MicroField.SUBTRACT_FLAG)) {
            case KEEP -> flag(SUBTRACT);
            case CLEAR -> false;
            case SET -> true;
            case RESULT -> worked.borrows;
        };
        boolean halfCarry = switch ((MicroSignals.HalfCarryFlag) row.get(MicroField.HALF_CARRY_FLAG)) {
            case KEEP -> flag(HALF_CARRY);
            case CLEAR -> false;
            case SET -> true;
            case RESULT -> halfCarry(worked, subtract);
        };
        boolean carry = switch ((MicroSignals.CarryFlag) row.get(MicroField.CARRY_FLAG)) {
            case KEEP -> flag(CARRY);
            case SET -> true;
            case FLIP -> !flag(CARRY);
            case RESULT -> worked.carry;
        };
        return (zero ? ZERO : 0) + (subtract ? SUBTRACT : 0) + (halfCarry ? HALF_CARRY : 0) + (carry ? CARRY : 0);
    }

    /** DEC adds FF and says N = 1: its H is the borrow, the opposite of that sum's carry. */
    private static boolean halfCarry(Worked worked, boolean subtract) {
        return worked.halfCarry != (subtract && !worked.borrows);
    }
}
