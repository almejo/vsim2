package cl.almejo.vsim.core.computer.w65c02;

import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * What the processor does in one cycle after the fetch. An instruction is a list of these ({@link W65c02Program}), one
 * per cycle and one bus access each. The ones with a condition only take a cycle when it holds: a page crossed, a
 * branch taken.
 */
public enum W65c02Step {
    /** A read whose byte is dropped, at the PC: the chip works inside. */
    IDLE(W65c02Machine::idle),
    /** The byte after BRK, read and stepped over. */
    SKIP_BYTE(W65c02Machine::skipByte),
    /** Works inside: a register, a flag or the accumulator. */
    WORK_INSIDE(W65c02Execution::workInside),

    /** The operand is the byte itself. */
    IMMEDIATE(W65c02Execution::readImmediate),
    /** The operand is an address in page zero. */
    ZERO_PAGE(W65c02Addressing::zeroPage),
    ADD_X_IN_ZERO_PAGE(machine -> W65c02Addressing.indexInZeroPage(machine, machine.x)),
    ADD_Y_IN_ZERO_PAGE(machine -> W65c02Addressing.indexInZeroPage(machine, machine.y)),
    ADDRESS_LOW(W65c02Addressing::low),
    ADDRESS_HIGH(machine -> W65c02Addressing.high(machine, 0)),
    ADDRESS_HIGH_PLUS_X(machine -> W65c02Addressing.high(machine, machine.x)),
    ADDRESS_HIGH_PLUS_Y(machine -> W65c02Addressing.high(machine, machine.y)),
    /** The low byte of an address kept in memory. */
    POINTER_LOW(W65c02Addressing::pointerLow),
    /** Its high byte, in page zero. */
    ZERO_PAGE_POINTER_HIGH(machine -> W65c02Addressing.zeroPagePointerHigh(machine, 0)),
    ZERO_PAGE_POINTER_HIGH_PLUS_Y(machine -> W65c02Addressing.zeroPagePointerHigh(machine, machine.y)),
    /** The cycle an index costs, always. */
    INDEX(machine -> machine.readUnusedBefore(1)),
    /** The cycle an index costs when it crosses a page. */
    INDEX_IF_CROSSED(machine -> machine.readUnusedBefore(1), machine -> machine.crossed),

    READ_AND_WORK(W65c02Execution::readAndWork),
    /** ADC and SBC take one more cycle in decimal. */
    CORRECT_DECIMAL(machine -> machine.readUnused(machine.address), W65c02Machine::isDecimal),
    CORRECT_DECIMAL_IMMEDIATE(machine -> machine.readUnusedBefore(1), W65c02Machine::isDecimal),
    WRITE_REGISTER(W65c02Execution::writeRegister),
    /** A read at the operand's address whose byte is dropped. */
    READ_NOTHING(machine -> machine.readUnused(machine.address)),
    READ_LOCKED(W65c02Execution::readToModify),
    WORK_LOCKED(W65c02Execution::modify),
    WRITE_LOCKED(W65c02Execution::writeModified),

    BRANCH_OFFSET(W65c02Flow::branchOffset),
    BRANCH(W65c02Flow::branch, machine -> machine.taken),
    BRANCH_TO_OTHER_PAGE(W65c02Flow::branchToOtherPage, machine -> machine.taken && machine.crossed),
    READ_BIT(W65c02Flow::readBit),
    BIT_BRANCH_TO_OTHER_PAGE(W65c02Flow::branch, machine -> machine.taken && machine.crossed),

    READ_STACK_FOR_NOTHING(machine -> machine.readUnused(machine.stackAddress())),
    PUSH_REGISTER(W65c02Execution::pushRegister),
    PULL_REGISTER(W65c02Execution::pullRegister),
    PUSH_PC_HIGH(W65c02Flow::pushProgramCounterHigh),
    PUSH_PC_LOW(W65c02Flow::pushProgramCounterLow),
    PUSH_STATUS_WITH_BREAK(machine -> W65c02Flow.pushStatus(machine, W65c02Flags.BREAK)),
    PUSH_STATUS(machine -> W65c02Flow.pushStatus(machine, 0)),
    /** The reset goes through the stack like an interrupt, but only reads. */
    PUSH_NOTHING(W65c02Flow::pushNothing),
    PULL_STATUS(W65c02Flow::pullStatus),
    PULL_PC_LOW(W65c02Flow::pullProgramCounterLow),
    PULL_PC_HIGH(W65c02Flow::pullProgramCounterHigh),
    /** RTS comes back to the last byte of the JSR and steps over it. */
    STEP_OVER_CALL(W65c02Flow::stepOverCall),
    VECTOR_LOW(W65c02Flow::vectorLow),
    VECTOR_HIGH(W65c02Flow::vectorHigh),

    /** The high byte of a JMP or JSR, which is where it goes. */
    JUMP(W65c02Flow::jump),
    JUMP_POINTER_HIGH(W65c02Flow::jumpPointerHigh),
    /** JMP (a) first looks for the second byte in the pointer's page and drops it: the next cycle is right. */
    JUMP_POINTER_IN_PAGE(W65c02Flow::jumpPointerInPage),
    /** JMP (a,x) adds X while it reads its own first operand again. */
    INDEX_JUMP(machine -> machine.readUnusedBefore(2)),

    WAIT(machine -> machine.idleAs(W65c02State.Mode.WAITING)),
    STOP(machine -> machine.idleAs(W65c02State.Mode.STOPPED));

    private final Consumer<W65c02Machine> action;
    private final Predicate<W65c02Machine> condition;

    W65c02Step(Consumer<W65c02Machine> action) {
        this(action, machine -> true);
    }

    W65c02Step(Consumer<W65c02Machine> action, Predicate<W65c02Machine> condition) {
        this.action = action;
        this.condition = condition;
    }

    /** Does the cycle on {@code machine}. */
    void run(W65c02Machine machine) {
        action.accept(machine);
    }

    /** Whether the step takes its cycle, as far as {@code machine} knows now. */
    boolean isDue(W65c02Machine machine) {
        return condition.test(machine);
    }
}
