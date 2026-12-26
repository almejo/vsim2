package cl.almejo.vsim.core.computer.riscv;

import java.util.Objects;
import java.util.Optional;

/**
 * A RISC-V processor (RV32IMAC), one clock edge per {@link #step} with at most one access to the bus: the part calls it
 * at each rising edge of its clock and then puts {@link #access} on its pins.
 *
 * <p>An edge takes the answer to the access shown since the previous one. An instruction whose word arrives runs at
 * that same edge and the next fetch is shown at once, also after a jump, so most take one clock; loads, stores, LR and
 * SC take two and an AMO three. The upper half of a word whose lower half was a short instruction is kept and used
 * without the bus; only a jump into a long instruction that crosses a word costs one clock more.
 *
 * <p>A trap (an exception or an interrupt) takes one clock and goes to the handler in {@code mtvec}, with everything
 * as it was before the instruction. The interrupts are looked at only between instructions, before anything that the
 * next one could do wrong. After WFI it waits until an enabled one is requested.
 *
 * <p>A trap without a handler, or a read nobody answered, stops it with an {@link Rv32Problem} until {@link #reset}.
 *
 * <p>Not thread-safe: the simulation thread owns it. A new core is already reset.
 */
public final class Rv32Core {

    private static final int SHORT_LENGTH = 2;
    private static final int LONG_LENGTH = 4;
    private static final int HALF_MASK = 0xFFFF;
    private static final int LONG_CLOCKS = 2;
    private static final int ATOMIC_CLOCKS = 3;
    private static final int UPPER_HALF = 2;
    /** What an instruction does to a control register: the two lowest bits of its function. */
    private static final int CHANGE_MASK = 0b11;
    private static final int CHANGE_WRITE = 0b01;
    private static final int CHANGE_SET = 0b10;

    private final Rv32Options options;
    private final Rv32RegisterFile registers = new Rv32RegisterFile();
    private final Rv32Port port = new Rv32Port();
    private final Rv32Csrs csrs = new Rv32Csrs();
    private Rv32State.Stage stage;
    private int pc;
    /** The half word at {@link #pc} read with the word before it, or {@link Rv32State#NO_HALF}. */
    private int keptHalf;
    private long reservation;
    private Rv32Problem problem;

    private int instructionAddress;
    private int instructionBits;
    private Rv32State.Instruction.Form form;
    /** The last instruction in its 32 bits. */
    private int word;

    private long begun;
    private boolean beganAtLastEdge;

    public Rv32Core(Rv32Options options) {
        this.options = Objects.requireNonNull(options, "options");
        reset();
    }

    /**
     * Back to the start: every register at 0, machine mode, no handler, no reservation, no problem, and the first
     * fetch shown.
     */
    public void reset() {
        registers.clear();
        csrs.reset();
        pc = options.startAddress();
        reservation = Rv32State.NO_RESERVATION;
        problem = null;
        setInstruction(pc, 0, Rv32State.Instruction.Form.NONE);
        begun = 0;
        beganAtLastEdge = false;
        goOnAt(pc);
    }

    /** One clock edge, with the interrupt requests there are at it. */
    public void step(Rv32Bus bus, Rv32Inputs inputs) {
        beganAtLastEdge = false;
        registers.beginEdge();
        if (stage == Rv32State.Stage.STOPPED) {
            return;
        }
        csrs.beginEdge(inputs);
        switch (stage) {
            case FETCH -> interruptOrFetch(bus);
            case LOAD -> endLoad(bus);
            case MODIFY -> modify(bus);
            case STORE -> endStore(bus);
            case WAITING -> wake();
            case STOPPED -> { }
        }
        csrs.endEdge();
    }

    /** What the processor shows on the bus now: the next edge takes its answer or ends its write. */
    public Rv32Access access() {
        return port.access();
    }

    /** Whether a problem stopped the processor. */
    public boolean isStopped() {
        return stage == Rv32State.Stage.STOPPED;
    }

    /** Whether it waits for an interrupt after WFI (the pin HALT). */
    public boolean isWaiting() {
        return stage == Rv32State.Stage.WAITING;
    }

    /** What the next edge does; a part that looks at it at every edge does not need the whole {@link #state}. */
    public Rv32State.Stage stage() {
        return stage;
    }

    /** The address of the instruction in progress or, between instructions, of the next one. */
    public int pc() {
        return pc;
    }

    /** Whether an enabled interrupt would be taken now (see {@link Rv32MachineState#interruptsAllowed}). */
    public boolean interruptsAllowed() {
        return csrs.interruptsAllowed();
    }

    /** Why it stopped, empty while it runs. */
    public Optional<Rv32Problem> problem() {
        return Optional.ofNullable(problem);
    }

    /** How many instructions have begun since the reset, an interrupt taken counting as one. */
    public long begun() {
        return begun;
    }

    /** Whether the last edge began an instruction. */
    public boolean beganAtLastEdge() {
        return beganAtLastEdge;
    }

    /** How many clocks the instruction takes that the last edge began; only means something right after that edge. */
    public int clocksOfBegunInstruction() {
        return switch (stage) {
            case LOAD, STORE -> LONG_CLOCKS;
            case MODIFY -> ATOMIC_CLOCKS;
            case FETCH, WAITING, STOPPED -> 1;
        };
    }

    /** An immutable copy of the whole state, to show it or to {@link #restore} it later. */
    public Rv32State state() {
        return new Rv32State(registers.copy(), pc, stage,
                new Rv32State.Instruction(instructionAddress, instructionBits, form), port.access(),
                new Rv32State.Progress(begun, beganAtLastEdge, registers.changed(), keptHalf, reservation),
                csrs.state(), Optional.ofNullable(problem));
    }

    /** Back to {@code state}, wherever it was taken: the next edge goes on from there. */
    public void restore(Rv32State state) {
        Rv32State.Progress progress = state.progress();
        registers.restore(state.registers(), progress.changedRegister());
        pc = state.pc();
        stage = state.stage();
        Rv32State.Instruction instruction = state.instruction();
        setInstruction(instruction.address(), instruction.bits(), instruction.form());
        port.restore(state.access());
        begun = progress.begun();
        beganAtLastEdge = progress.beganAtLastEdge();
        keptHalf = progress.keptHalf();
        csrs.restore(state.machine());
        reservation = progress.reservation();
        problem = state.problem().orElse(null);
    }

    private void setInstruction(int address, int bits, Rv32State.Instruction.Form newForm) {
        instructionAddress = address;
        instructionBits = bits;
        form = newForm;
        word = newForm == Rv32State.Instruction.Form.COMPRESSED ? Rv32Compressed.expand(bits) : bits;
    }

    /** Between instructions an interrupt goes first; the instruction that did not run is fetched again later. */
    private void interruptOrFetch(Rv32Bus bus) {
        int interrupt = csrs.interruptToTake();
        if (interrupt == Rv32Csrs.NO_INTERRUPT) {
            fetch(bus);
        } else {
            takeInterrupt(interrupt);
        }
    }

    private void takeInterrupt(int cause) {
        begin(cause, Rv32State.Instruction.Form.INTERRUPT);
        trap(cause, 0);
    }

    /** A requested interrupt ends the wait: it is taken at once or, if it is not allowed, the program goes on. */
    private void wake() {
        if (!csrs.hasPendingInterrupt()) {
            return;
        }
        int interrupt = csrs.interruptToTake();
        if (interrupt == Rv32Csrs.NO_INTERRUPT) {
            stage = Rv32State.Stage.FETCH;
            showFetch();
        } else {
            takeInterrupt(interrupt);
        }
    }

    /** Takes what the bus gave, or the half kept, and runs the instruction if it is whole. */
    private void fetch(Rv32Bus bus) {
        if (port.isIdle()) {
            int half = keptHalf;
            keptHalf = Rv32State.NO_HALF;
            run(half, Rv32State.Instruction.Form.COMPRESSED);
            return;
        }
        long answer = port.takeAnswer(bus);
        if (port.lacksBytes(answer)) {
            begin(0, Rv32State.Instruction.Form.NONE);
            readFailed(Rv32Cause.FETCH_ACCESS_FAULT, keptHalf == Rv32State.NO_HALF ? pc : pc + UPPER_HALF);
            return;
        }
        fetched(Rv32Bus.word(answer));
    }

    private void fetched(int fetchedWord) {
        int upper = fetchedWord >>> Short.SIZE;
        if (keptHalf != Rv32State.NO_HALF) {
            int lower = keptHalf;
            keptHalf = upper;
            run(fetchedWord << Short.SIZE | lower, Rv32State.Instruction.Form.FULL);
        } else if ((pc & UPPER_HALF) != 0) {
            runUpperHalf(upper);
        } else if (Rv32Compressed.isCompressed(fetchedWord)) {
            keptHalf = upper;
            run(fetchedWord & HALF_MASK, Rv32State.Instruction.Form.COMPRESSED);
        } else {
            run(fetchedWord, Rv32State.Instruction.Form.FULL);
        }
    }

    /** After a jump to the upper half of a word: a long instruction there still needs the next word. */
    private void runUpperHalf(int half) {
        if (Rv32Compressed.isCompressed(half)) {
            run(half, Rv32State.Instruction.Form.COMPRESSED);
        } else {
            keptHalf = half;
            showFetch();
        }
    }

    private void begin(int bits, Rv32State.Instruction.Form newForm) {
        begun++;
        beganAtLastEdge = true;
        setInstruction(pc, bits, newForm);
    }

    private void run(int bits, Rv32State.Instruction.Form newForm) {
        begin(bits, newForm);
        Rv32Operation operation = Rv32Decoder.operation(word);
        int first = registers.get(Rv32Word.source1(word));
        int second = registers.get(Rv32Word.source2(word));
        switch (operation.format()) {
            case REGISTERS -> endWith(Rv32Alu.compute(operation, first, second));
            case IMMEDIATE, SHIFT -> endWith(Rv32Alu.compute(operation, first, Rv32Word.immediate(word)));
            case UPPER -> endWith(Rv32Word.upper(word) + (operation == Rv32Operation.AUIPC ? pc : 0));
            case BRANCH -> branch(Rv32Alu.isTaken(operation, first, second));
            case JUMP -> jumpAndLink(pc + Rv32Word.jumpOffset(word));
            case JUMP_REGISTER -> jumpAndLink(first + Rv32Word.immediate(word) & ~1);
            case LOAD -> beginLoad(first + Rv32Word.immediate(word));
            case LOAD_RESERVED -> beginLoad(first);
            case STORE -> store(first + Rv32Word.storeOffset(word), second);
            case STORE_CONDITIONAL -> storeConditional(first, second);
            case ATOMIC -> beginAtomic(first);
            case CONTROL -> useControlRegister(first);
            case CONTROL_IMMEDIATE -> useControlRegister(Rv32Word.source1(word));
            case FENCE -> end();
            case PLAIN -> runPlain(operation);
            case ILLEGAL -> illegal();
        }
    }

    private void runPlain(Rv32Operation operation) {
        switch (operation) {
            case FENCE_I -> {
                keptHalf = Rv32State.NO_HALF;
                end();
            }
            case ECALL -> trap(csrs.isMachineMode() ? Rv32Cause.CALL_FROM_MACHINE : Rv32Cause.CALL_FROM_USER, 0);
            case EBREAK -> trap(Rv32Cause.BREAKPOINT, 0);
            case MRET -> returnFromTrap();
            case WFI -> waitForInterrupt();
            default -> throw new IllegalStateException("Not a plain instruction: " + operation);
        }
    }

    private void illegal() {
        trap(Rv32Cause.ILLEGAL_INSTRUCTION, instructionBits);
    }

    private void returnFromTrap() {
        if (csrs.isMachineMode()) {
            jumpTo(csrs.leaveTrap());
        } else {
            illegal();
        }
    }

    private void waitForInterrupt() {
        if (!csrs.allowsWaiting()) {
            illegal();
            return;
        }
        if (csrs.hasPendingInterrupt()) {
            end();
            return;
        }
        advance();
        stage = Rv32State.Stage.WAITING;
        port.showNothing();
    }

    /**
     * Reads a control register and writes it, sets some of its bits or clears them. Setting or clearing with the
     * source {@code x0} (or the constant 0) does not write, so it is legal on a register that is only read.
     */
    private void useControlRegister(int operand) {
        int address = Rv32Word.control(word);
        int change = Rv32Word.function3(word) & CHANGE_MASK;
        boolean writes = change == CHANGE_WRITE || Rv32Word.source1(word) != 0;
        if (!csrs.isAllowed(address, writes)) {
            illegal();
            return;
        }
        int before = csrs.read(address);
        if (writes) {
            csrs.write(address, switch (change) {
                case CHANGE_WRITE -> operand;
                case CHANGE_SET -> before | operand;
                default -> before & ~operand;
            });
        }
        endWith(before);
    }

    private void branch(boolean taken) {
        if (taken) {
            jumpTo(pc + Rv32Word.branchOffset(word));
        } else {
            end();
        }
    }

    private void jumpAndLink(int destination) {
        registers.set(Rv32Word.target(word), nextInstruction());
        jumpTo(destination);
    }

    private void jumpTo(int destination) {
        csrs.countInstruction();
        goOnAt(destination);
    }

    private void beginLoad(int address) {
        int function3 = Rv32Word.function3(word);
        if (Rv32Lanes.isMisaligned(function3, address)) {
            trap(Rv32Cause.MISALIGNED_LOAD, address);
            return;
        }
        stage = Rv32State.Stage.LOAD;
        port.showRead(address, Rv32Lanes.mask(function3, address));
    }

    private void endLoad(Rv32Bus bus) {
        long answer = port.takeAnswer(bus);
        boolean reserves = Rv32Word.opcode(word) == Rv32Word.OPCODE_ATOMIC;
        int address = registers.get(Rv32Word.source1(word)) + (reserves ? 0 : Rv32Word.immediate(word));
        if (port.lacksBytes(answer)) {
            readFailed(Rv32Cause.LOAD_ACCESS_FAULT, address);
            return;
        }
        if (reserves) {
            reservation = Integer.toUnsignedLong(address);
        }
        endWith(Rv32Lanes.fromLanes(Rv32Word.function3(word), address, Rv32Bus.word(answer)));
    }

    private void store(int address, int value) {
        int function3 = Rv32Word.function3(word);
        if (Rv32Lanes.isMisaligned(function3, address)) {
            trap(Rv32Cause.MISALIGNED_STORE, address);
            return;
        }
        stage = Rv32State.Stage.STORE;
        port.showWrite(address, Rv32Lanes.toLanes(function3, address, value), Rv32Lanes.mask(function3, address));
    }

    /** Writes only where the reservation is; it takes the same clocks when it does not, with nothing on the bus. */
    private void storeConditional(int address, int value) {
        if (Rv32Lanes.isMisaligned(Rv32Word.function3(word), address)) {
            trap(Rv32Cause.MISALIGNED_STORE, address);
            return;
        }
        boolean reserved = reservation == Integer.toUnsignedLong(address);
        reservation = Rv32State.NO_RESERVATION;
        registers.set(Rv32Word.target(word), reserved ? 0 : 1);
        if (reserved) {
            store(address, value);
        } else {
            stage = Rv32State.Stage.STORE;
            port.showNothing();
        }
    }

    private void beginAtomic(int address) {
        if (Rv32Lanes.isMisaligned(Rv32Word.function3(word), address)) {
            trap(Rv32Cause.MISALIGNED_STORE, address);
            return;
        }
        stage = Rv32State.Stage.MODIFY;
        port.showRead(address, Rv32Access.WHOLE_WORD);
    }

    /** The second clock of an AMO: the old word goes to its register and the new one to the bus. */
    private void modify(Rv32Bus bus) {
        long answer = port.takeAnswer(bus);
        int address = registers.get(Rv32Word.source1(word));
        if (port.lacksBytes(answer)) {
            readFailed(Rv32Cause.STORE_ACCESS_FAULT, address);
            return;
        }
        int memory = Rv32Bus.word(answer);
        int operand = registers.get(Rv32Word.source2(word));
        stage = Rv32State.Stage.STORE;
        port.showWrite(address, Rv32Alu.combine(Rv32Decoder.operation(word), memory, operand),
                Rv32Access.WHOLE_WORD);
        registers.set(Rv32Word.target(word), memory);
    }

    private void endStore(Rv32Bus bus) {
        port.write(bus);
        end();
    }

    private void endWith(int result) {
        registers.set(Rv32Word.target(word), result);
        end();
    }

    /** The instruction is over: goes on with the next one, whose first half may be here already. */
    private void end() {
        advance();
        stage = Rv32State.Stage.FETCH;
        showFetch();
    }

    private void advance() {
        csrs.countInstruction();
        pc = nextInstruction();
    }

    private int nextInstruction() {
        return pc + (form == Rv32State.Instruction.Form.COMPRESSED ? SHORT_LENGTH : LONG_LENGTH);
    }

    /** Goes on somewhere else: what was kept belongs to the old place. */
    private void goOnAt(int address) {
        pc = address;
        keptHalf = Rv32State.NO_HALF;
        stage = Rv32State.Stage.FETCH;
        showFetch();
    }

    private void showFetch() {
        if (keptHalf == Rv32State.NO_HALF) {
            port.showRead(pc, Rv32Access.WHOLE_WORD);
        } else if (Rv32Compressed.isCompressed(keptHalf)) {
            port.showNothing();
        } else {
            port.showRead(pc + UPPER_HALF, Rv32Access.WHOLE_WORD);
        }
    }

    private void readFailed(int cause, int address) {
        if (options.unansweredRead() == Rv32Options.UnansweredRead.STOP) {
            stop(Rv32Problem.Kind.UNANSWERED_READ, cause, address);
        } else {
            trap(cause, address);
        }
    }

    private void trap(int cause, int value) {
        if (csrs.hasHandler()) {
            goOnAt(csrs.enterTrap(cause, pc, value));
        } else {
            stop(Rv32Problem.Kind.TRAP_WITHOUT_HANDLER, cause, value);
        }
    }

    private void stop(Rv32Problem.Kind kind, int cause, int value) {
        problem = new Rv32Problem(kind, cause, pc, value);
        stage = Rv32State.Stage.STOPPED;
        port.showNothing();
    }
}
