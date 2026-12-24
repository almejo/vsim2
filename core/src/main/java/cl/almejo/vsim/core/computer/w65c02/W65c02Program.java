package cl.almejo.vsim.core.computer.w65c02;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The microprogram: the steps of every opcode and of the interrupts after their first cycle, and the seven of the
 * reset. They are the
 * addressing mode's steps, which end with the address known, and then the operation's.
 */
final class W65c02Program {

    static final List<W65c02Step> INTERRUPT = List.of(W65c02Step.IDLE, W65c02Step.PUSH_PC_HIGH, W65c02Step.PUSH_PC_LOW,
            W65c02Step.PUSH_STATUS, W65c02Step.VECTOR_LOW, W65c02Step.VECTOR_HIGH);
    static final List<W65c02Step> RESET = List.of(W65c02Step.IDLE, W65c02Step.IDLE, W65c02Step.PUSH_NOTHING,
            W65c02Step.PUSH_NOTHING, W65c02Step.PUSH_NOTHING, W65c02Step.VECTOR_LOW, W65c02Step.VECTOR_HIGH);

    private static final int OPCODES = 256;
    /** The reserved opcode 5C reads three bytes and then takes its time: eight cycles (datasheet, table 7-1). */
    private static final int LONG_RESERVED = 0x5C;
    private static final int LONG_RESERVED_IDLE_CYCLES = 5;

    private static final List<List<W65c02Step>> STEPS = new ArrayList<>();

    static {
        for (int code = 0; code < OPCODES; code++) {
            STEPS.add(List.copyOf(build(W65c02Opcode.of(code))));
        }
    }

    private W65c02Program() {
    }

    /** The steps of the opcode {@code code} after its fetch; some only take a cycle when their condition holds. */
    static List<W65c02Step> of(int code) {
        return STEPS.get(code);
    }

    private static List<W65c02Step> build(W65c02Opcode opcode) {
        return switch (opcode.operation().use()) {
            case FLOW -> flow(opcode);
            case BRANCH -> List.of(W65c02Step.BRANCH_OFFSET, W65c02Step.BRANCH, W65c02Step.BRANCH_TO_OTHER_PAGE);
            case BIT_BRANCH -> List.of(W65c02Step.ZERO_PAGE, W65c02Step.READ_BIT, W65c02Step.READ_NOTHING,
                    W65c02Step.BRANCH_OFFSET, W65c02Step.BRANCH, W65c02Step.BIT_BRANCH_TO_OTHER_PAGE);
            case PUSH -> List.of(W65c02Step.IDLE, W65c02Step.PUSH_REGISTER);
            case PULL -> List.of(W65c02Step.IDLE, W65c02Step.READ_STACK_FOR_NOTHING, W65c02Step.PULL_REGISTER);
            case INSIDE -> List.of(W65c02Step.WORK_INSIDE);
            case RESERVED -> reserved(opcode);
            case READ, WRITE, MODIFY -> onMemory(opcode);
        };
    }

    private static List<W65c02Step> flow(W65c02Opcode opcode) {
        return switch (opcode.operation()) {
            case BRK -> List.of(W65c02Step.SKIP_BYTE, W65c02Step.PUSH_PC_HIGH, W65c02Step.PUSH_PC_LOW,
                    W65c02Step.PUSH_STATUS_WITH_BREAK, W65c02Step.VECTOR_LOW, W65c02Step.VECTOR_HIGH);
            case JSR -> List.of(W65c02Step.ADDRESS_LOW, W65c02Step.READ_STACK_FOR_NOTHING, W65c02Step.PUSH_PC_HIGH,
                    W65c02Step.PUSH_PC_LOW, W65c02Step.JUMP);
            case RTS -> List.of(W65c02Step.IDLE, W65c02Step.READ_STACK_FOR_NOTHING, W65c02Step.PULL_PC_LOW,
                    W65c02Step.PULL_PC_HIGH, W65c02Step.STEP_OVER_CALL);
            case RTI -> List.of(W65c02Step.IDLE, W65c02Step.READ_STACK_FOR_NOTHING, W65c02Step.PULL_STATUS,
                    W65c02Step.PULL_PC_LOW, W65c02Step.PULL_PC_HIGH);
            case WAI -> List.of(W65c02Step.IDLE, W65c02Step.WAIT);
            case STP -> List.of(W65c02Step.IDLE, W65c02Step.STOP);
            default -> jump(opcode.mode());
        };
    }

    private static List<W65c02Step> jump(W65c02Mode mode) {
        return switch (mode) {
            case ABSOLUTE_INDIRECT -> List.of(W65c02Step.ADDRESS_LOW, W65c02Step.ADDRESS_HIGH, W65c02Step.POINTER_LOW,
                    W65c02Step.JUMP_POINTER_IN_PAGE, W65c02Step.JUMP_POINTER_HIGH);
            case ABSOLUTE_X_INDIRECT -> List.of(W65c02Step.ADDRESS_LOW, W65c02Step.ADDRESS_HIGH_PLUS_X,
                    W65c02Step.INDEX_JUMP, W65c02Step.POINTER_LOW, W65c02Step.JUMP_POINTER_HIGH);
            default -> List.of(W65c02Step.ADDRESS_LOW, W65c02Step.JUMP);
        };
    }

    /** The reserved opcodes read what their length says and do nothing with it. */
    private static List<W65c02Step> reserved(W65c02Opcode opcode) {
        if (opcode.code() == LONG_RESERVED) {
            List<W65c02Step> steps = new ArrayList<>(addressing(W65c02Mode.ABSOLUTE, W65c02Step.INDEX));
            steps.addAll(Collections.nCopies(LONG_RESERVED_IDLE_CYCLES, W65c02Step.INDEX));
            return steps;
        }
        return switch (opcode.mode()) {
            case IMMEDIATE -> List.of(W65c02Step.SKIP_BYTE);
            case ZERO_PAGE, ZERO_PAGE_X -> followedBy(addressing(opcode.mode(), W65c02Step.INDEX),
                    W65c02Step.READ_NOTHING);
            case ABSOLUTE -> followedBy(addressing(opcode.mode(), W65c02Step.INDEX), W65c02Step.INDEX);
            default -> List.of();
        };
    }

    private static List<W65c02Step> onMemory(W65c02Opcode opcode) {
        W65c02Operation operation = opcode.operation();
        if (opcode.mode() == W65c02Mode.ACCUMULATOR) {
            return List.of(W65c02Step.WORK_INSIDE);
        }
        if (opcode.mode() == W65c02Mode.IMMEDIATE) {
            return operation.isDecimalWithFlag()
                    ? List.of(W65c02Step.IMMEDIATE, W65c02Step.CORRECT_DECIMAL_IMMEDIATE)
                    : List.of(W65c02Step.IMMEDIATE);
        }
        List<W65c02Step> steps = addressing(opcode.mode(), indexStep(operation));
        return switch (operation.use()) {
            case WRITE -> followedBy(steps, W65c02Step.WRITE_REGISTER);
            case MODIFY -> followedBy(steps, W65c02Step.READ_LOCKED, W65c02Step.WORK_LOCKED, W65c02Step.WRITE_LOCKED);
            default -> operation.isDecimalWithFlag()
                    ? followedBy(steps, W65c02Step.READ_AND_WORK, W65c02Step.CORRECT_DECIMAL)
                    : followedBy(steps, W65c02Step.READ_AND_WORK);
        };
    }

    /** The index costs a cycle only across a page, except in the stores, INC and DEC, where it always does. */
    private static W65c02Step indexStep(W65c02Operation operation) {
        boolean always = operation.use() == W65c02Operation.Use.WRITE || operation == W65c02Operation.INC
                || operation == W65c02Operation.DEC;
        return always ? W65c02Step.INDEX : W65c02Step.INDEX_IF_CROSSED;
    }

    /** The steps that put the address together; {@code index} is the cycle of an index that may cross a page. */
    private static List<W65c02Step> addressing(W65c02Mode mode, W65c02Step index) {
        return switch (mode) {
            case ZERO_PAGE -> List.of(W65c02Step.ZERO_PAGE);
            case ZERO_PAGE_X -> List.of(W65c02Step.ZERO_PAGE, W65c02Step.ADD_X_IN_ZERO_PAGE);
            case ZERO_PAGE_Y -> List.of(W65c02Step.ZERO_PAGE, W65c02Step.ADD_Y_IN_ZERO_PAGE);
            case ZERO_PAGE_INDIRECT -> List.of(W65c02Step.ZERO_PAGE, W65c02Step.POINTER_LOW,
                    W65c02Step.ZERO_PAGE_POINTER_HIGH);
            case ZERO_PAGE_X_INDIRECT -> List.of(W65c02Step.ZERO_PAGE, W65c02Step.ADD_X_IN_ZERO_PAGE,
                    W65c02Step.POINTER_LOW, W65c02Step.ZERO_PAGE_POINTER_HIGH);
            case ZERO_PAGE_INDIRECT_Y -> List.of(W65c02Step.ZERO_PAGE, W65c02Step.POINTER_LOW,
                    W65c02Step.ZERO_PAGE_POINTER_HIGH_PLUS_Y, index);
            case ABSOLUTE -> List.of(W65c02Step.ADDRESS_LOW, W65c02Step.ADDRESS_HIGH);
            case ABSOLUTE_X -> List.of(W65c02Step.ADDRESS_LOW, W65c02Step.ADDRESS_HIGH_PLUS_X, index);
            case ABSOLUTE_Y -> List.of(W65c02Step.ADDRESS_LOW, W65c02Step.ADDRESS_HIGH_PLUS_Y, index);
            default -> throw new IllegalArgumentException("No address in " + mode);
        };
    }

    private static List<W65c02Step> followedBy(List<W65c02Step> steps, W65c02Step... more) {
        List<W65c02Step> all = new ArrayList<>(steps);
        all.addAll(Arrays.asList(more));
        return all;
    }
}
