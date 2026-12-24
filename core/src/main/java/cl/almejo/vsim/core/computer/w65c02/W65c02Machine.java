package cl.almejo.vsim.core.computer.w65c02;

import java.util.List;
import java.util.Optional;

/**
 * The processor's mutable state while it runs and its access to the bus in the current cycle. The steps read and change
 * it one cycle at a time; {@link #state()} and {@link #restore} copy it whole, so a cycle can always be redone.
 */
final class W65c02Machine {

    private static final int BYTE = 0xFF;
    private static final int WORD = 0xFFFF;
    private static final int STACK_PAGE = 0x0100;
    private static final int WHOLE_ADDRESS = 2;

    int a;
    int x;
    int y;
    int s;
    int pc;
    int status;

    W65c02State.Mode mode = W65c02State.Mode.RUNNING;
    Optional<W65c02Problem> problem = Optional.empty();
    int reservedAddress = W65c02State.NO_ADDRESS;

    W65c02State.Kind kind = W65c02State.Kind.INSTRUCTION;
    int sequenceAddress;
    int code;
    int cycle;
    int cycles;
    List<W65c02Step> pending = List.of();

    int first;
    int second;
    int address;
    int addressBytes;
    int data;
    boolean crossed;
    boolean taken;

    W65c02State.Interrupts interrupts = W65c02State.Interrupts.NONE;
    /** What the current cycle tells outside; a step sets it before its access. */
    W65c02Access.Signal signal = W65c02Access.Signal.NONE;
    W65c02Access lastAccess = new W65c02Access(0, W65c02Access.UNKNOWN, W65c02Access.Kind.READ, false,
            W65c02Access.Signal.NONE);
    private W65c02Bus bus;

    /** A new cycle on {@code cycleBus}. */
    void beginCycle(W65c02Bus cycleBus) {
        bus = cycleBus;
        signal = W65c02Access.Signal.NONE;
    }

    /** A new sequence at the PC, before its first cycle: nothing read yet. */
    void beginSequence(W65c02State.Kind newKind) {
        kind = newKind;
        sequenceAddress = pc;
        code = 0;
        cycle = 0;
        restoreOperands(W65c02State.Operands.NONE);
    }

    /** The opcode of the instruction in progress. */
    W65c02Opcode opcode() {
        return W65c02Opcode.of(code);
    }

    /** Whether the step running is the last one of its sequence. */
    boolean isLastStep() {
        return pending.isEmpty();
    }

    boolean isDecimal() {
        return flag(W65c02Flags.DECIMAL);
    }

    boolean flag(int mask) {
        return W65c02Flags.isSet(status, mask);
    }

    void setFlag(int mask, boolean value) {
        status = W65c02Flags.with(status, mask, value);
    }

    /** {@code value} as it is, with N and Z telling about it. */
    int result(int value) {
        setFlag(W65c02Flags.NEGATIVE, W65c02Flags.isSet(value, W65c02Flags.NEGATIVE));
        setFlag(W65c02Flags.ZERO, value == 0);
        return value;
    }

    void setAddress(int whole) {
        address = whole;
        addressBytes = WHOLE_ADDRESS;
    }

    /**
     * The byte at {@code from}, which the processor needs. One without a good answer stops the processor with its
     * problem and ends the cycle here ({@link ReadFailed}), before anything else changes.
     */
    int read(int from) {
        int value = bus.read(from);
        int shown = Math.max(value, W65c02Access.UNKNOWN);
        lastAccess = new W65c02Access(from, shown, W65c02Access.Kind.READ, true, signal);
        if (value < 0) {
            problem = Optional.of(W65c02Problem.ofRead(value, from));
            mode = W65c02State.Mode.STOPPED_BY_PROBLEM;
            throw new ReadFailed();
        }
        return value;
    }

    /** A read whose byte is dropped: it is on the bus like any other, but no answer to it is a problem. */
    void readUnused(int from) {
        int value = Math.max(bus.read(from), W65c02Access.UNKNOWN);
        lastAccess = new W65c02Access(from, value, W65c02Access.Kind.READ, false, signal);
    }

    /** A dropped read {@code bytes} before the PC: while it adds an index the chip reads its own instruction again. */
    void readUnusedBefore(int bytes) {
        readUnused(pc - bytes & WORD);
    }

    void write(int to, int value) {
        lastAccess = new W65c02Access(to, value, W65c02Access.Kind.WRITE, true, signal);
        bus.write(to, value);
    }

    /** The byte at the program counter, which moves on. */
    int readImmediate() {
        int value = read(pc);
        advance();
        return value;
    }

    /** A dropped read at the program counter, which moves on. */
    void skipByte() {
        readUnused(pc);
        advance();
    }

    private void advance() {
        pc = pc + 1 & WORD;
    }

    /** A dropped read at the program counter, which stays. */
    void idle() {
        readUnused(pc);
    }

    /** An idle cycle after which the processor is {@code next}. */
    void idleAs(W65c02State.Mode next) {
        idle();
        mode = next;
    }

    int stackAddress() {
        return STACK_PAGE | s;
    }

    /** Writes on the stack, then moves down. */
    void push(int value) {
        write(stackAddress(), value);
        s = s - 1 & BYTE;
    }

    /** Moves up, then reads from the stack. The move waits for the byte, so a failed read changes nothing. */
    int pull() {
        int up = s + 1 & BYTE;
        int value = read(STACK_PAGE | up);
        s = up;
        return value;
    }

    W65c02State state() {
        return new W65c02State(new W65c02State.Registers(a, x, y, s, pc, status), mode, problem,
                new W65c02State.Sequence(kind, sequenceAddress, code, cycle, cycles, pending),
                new W65c02State.Operands(first, second, address, addressBytes, data, crossed, taken), interrupts,
                lastAccess, reservedAddress);
    }

    void restore(W65c02State state) {
        W65c02State.Registers registers = state.registers();
        a = registers.a();
        x = registers.x();
        y = registers.y();
        s = registers.s();
        pc = registers.pc();
        status = registers.status();
        mode = state.mode();
        problem = state.problem();
        reservedAddress = state.reservedAddress();
        W65c02State.Sequence sequence = state.sequence();
        kind = sequence.kind();
        sequenceAddress = sequence.address();
        code = sequence.opcode();
        cycle = sequence.cycle();
        cycles = sequence.cycles();
        pending = sequence.pending();
        restoreOperands(state.operands());
        interrupts = state.interrupts();
        lastAccess = state.lastAccess();
    }

    private void restoreOperands(W65c02State.Operands operands) {
        first = operands.first();
        second = operands.second();
        address = operands.address();
        addressBytes = operands.addressBytes();
        data = operands.data();
        crossed = operands.crossed();
        taken = operands.taken();
    }

    /** Thrown when a read stopped the processor: the cycle ends there. */
    static final class ReadFailed extends RuntimeException {

        private static final long serialVersionUID = 1L;

        ReadFailed() {
            super("The read stopped the processor", null, false, false);
        }
    }
}
