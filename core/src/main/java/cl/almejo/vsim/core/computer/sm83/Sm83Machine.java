package cl.almejo.vsim.core.computer.sm83;

import static cl.almejo.vsim.core.computer.sm83.Sm83Registers.BYTE;
import static cl.almejo.vsim.core.computer.sm83.Sm83Registers.BYTE_BITS;
import static cl.almejo.vsim.core.computer.sm83.Sm83Registers.WORD;

/**
 * The processor's mutable state while it runs (the registers and the progress of the instruction) and its access to the
 * bus in the current cycle. The instruction families read and change it one cycle at a time; {@link #state()} and
 * {@link #restore} copy it whole, so a cycle can always be redone.
 */
final class Sm83Machine {

    /** Not read yet: an operand before its cycle. */
    static final int NOT_READ = -1;

    private static final int HIGH_PAGE = 0xFF00;

    final Sm83Registers registers = new Sm83Registers();
    boolean ime;
    boolean imeScheduled;
    boolean haltBug;
    Sm83State.Mode mode = Sm83State.Mode.RUNNING;
    Sm83Problem problem;
    int instructionAddress;
    int opcode;
    boolean prefixed;
    int cycleInInstruction;
    int cyclesOfInstruction;
    int operand1 = NOT_READ;
    int operand2 = NOT_READ;
    int data;
    int servedInterrupt;
    Sm83Access lastAccess = Sm83Access.none(0);
    int interruptTaken;
    /** The interrupts asked for in the current cycle (the IRQ pins). */
    int interruptsRequested;

    /** The high RAM and IE inside, {@code null} without «RAM alta interna». */
    Sm83HighRam highRam;
    /** The address of the first access lost during DMA with «Leer FF», {@link Sm83State#NO_ADDRESS} when none. */
    int busDuringDmaAddress = Sm83State.NO_ADDRESS;

    private final boolean unansweredReadsFF;
    private final boolean internalHighRam;
    /** Whether the bus belongs to someone else (DMA) in the current cycle. */
    private boolean busReleased;
    private Sm83Bus bus;

    Sm83Machine(Sm83Options options) {
        unansweredReadsFF = options.unansweredReadsFF();
        internalHighRam = options.internalHighRam();
        resetInside();
    }

    /** The high RAM and IE empty (or none) and no lost access: at the start and after every reset. */
    void resetInside() {
        highRam = internalHighRam ? Sm83HighRam.empty() : null;
        busDuringDmaAddress = Sm83State.NO_ADDRESS;
    }

    /**
     * A new machine cycle on {@code cycleBus}: no access yet, no interrupt taken. {@code requests} are the interrupts
     * asked for; with a high RAM inside, IE masks them here. {@code released} says that someone else owns the bus.
     */
    void beginCycle(Sm83Bus cycleBus, int requests, boolean released) {
        bus = cycleBus;
        busReleased = released;
        interruptsRequested = highRam == null ? requests : requests & highRam.interruptEnable();
        lastAccess = Sm83Access.none(lastAccess.address());
        interruptTaken = 0;
    }

    /** The first cycle of an instruction (or interrupt) at PC: nothing read of it yet. */
    void beginInstruction() {
        instructionAddress = registers.pc;
        opcode = 0;
        prefixed = false;
        operand1 = NOT_READ;
        operand2 = NOT_READ;
        data = 0;
        servedInterrupt = 0;
        cycleInInstruction = 1;
        cyclesOfInstruction = 1;
    }

    /**
     * The byte at {@code address}. A read nobody answered (without «Leer FF»), in conflict or undefined stops the
     * processor with its problem and ends the cycle here ({@link Sm83ReadFailed}), before anything else changes.
     */
    int read(int address) {
        if (isInside(address)) {
            int stored = highRam.at(address);
            lastAccess = new Sm83Access(address, stored, Sm83Access.Kind.READ, true);
            return stored;
        }
        if (busReleased) {
            return readDuringDma(address);
        }
        int value = bus.read(address);
        if (value == Sm83Bus.UNANSWERED && unansweredReadsFF) {
            value = BYTE;
        }
        if (value < 0) {
            lastAccess = new Sm83Access(address, 0, Sm83Access.Kind.READ);
            stopBy(new Sm83Problem(problemKind(value), address));
            throw new Sm83ReadFailed();
        }
        lastAccess = new Sm83Access(address, value, Sm83Access.Kind.READ);
        return value;
    }

    private static Sm83Problem.Kind problemKind(int answer) {
        return switch (answer) {
            case Sm83Bus.UNANSWERED -> Sm83Problem.Kind.UNANSWERED_READ;
            case Sm83Bus.CONFLICT -> Sm83Problem.Kind.CONFLICT_READ;
            default -> Sm83Problem.Kind.UNDEFINED_READ;
        };
    }

    void write(int address, int value) {
        int written = value & BYTE;
        lastAccess = new Sm83Access(address, written, Sm83Access.Kind.WRITE, isInside(address));
        if (lastAccess.inside()) {
            highRam = highRam.with(address, written);
        } else if (busReleased) {
            loseAccessDuringDma(address);
        } else {
            bus.write(address, written);
        }
    }

    private boolean isInside(int address) {
        return highRam != null && Sm83HighRam.covers(address)
                && !(busReleased && address == Sm83HighRam.INTERRUPT_ENABLE_ADDRESS);
    }

    /** A read that needs the bus while DMA owns it: never made; FF with «Leer FF», else it stops the processor. */
    private int readDuringDma(int address) {
        lastAccess = new Sm83Access(address, unansweredReadsFF ? BYTE : 0, Sm83Access.Kind.READ);
        loseAccessDuringDma(address);
        return BYTE;
    }

    /** The access needs the bus during DMA: with «Leer FF» it is lost and kept as a warning, else it stops. */
    private void loseAccessDuringDma(int address) {
        if (!unansweredReadsFF) {
            stopBy(new Sm83Problem(Sm83Problem.Kind.BUS_DURING_DMA, address));
            throw new Sm83ReadFailed();
        }
        if (busDuringDmaAddress == Sm83State.NO_ADDRESS) {
            busDuringDmaAddress = address;
        }
    }

    /** The byte at the program counter, which moves on. */
    int readImmediate() {
        int value = read(registers.pc);
        registers.advance();
        return value;
    }

    /** Cycles 2 and 3 of an instruction with a 16-bit operand read it, low byte first; other cycles do nothing here. */
    void readWordOperand(int cycle) {
        if (cycle == 2) {
            operand1 = readImmediate();
        } else if (cycle == 3) {
            operand2 = readImmediate();
        }
    }

    /** The 16-bit address made of the two operands, low byte first. */
    int operandAddress() {
        return operand2 << BYTE_BITS | operand1;
    }

    /** An address in the high page FF00–FFFF (LDH). */
    static int highPage(int offset) {
        return HIGH_PAGE | offset;
    }

    /** The stack pointer moves down before a push writes its byte. */
    void decrementStackPointer() {
        registers.sp = registers.sp - 1 & WORD;
    }

    /** Pushes one byte: down first, then write. */
    void push(int value) {
        decrementStackPointer();
        write(registers.sp, value);
    }

    /** Pops one byte: read, then up. */
    int pop() {
        int value = read(registers.sp);
        registers.sp = registers.sp + 1 & WORD;
        return value;
    }

    void stopBy(Sm83Problem found) {
        problem = found;
        mode = Sm83State.Mode.STOPPED_BY_PROBLEM;
    }

    Sm83State state() {
        Sm83State.Progress progress = new Sm83State.Progress(imeScheduled, haltBug, operand1, operand2, data,
                servedInterrupt, lastAccess, interruptTaken);
        Sm83State.Registers copy = new Sm83State.Registers(registers.a, registers.f, registers.b, registers.c,
                registers.d, registers.e, registers.h, registers.l, registers.sp, registers.pc);
        Sm83State.Instruction instruction = new Sm83State.Instruction(instructionAddress, opcode, prefixed,
                cycleInInstruction, cyclesOfInstruction);
        return new Sm83State(copy, ime, mode, problem, instruction, progress, highRam, busDuringDmaAddress);
    }

    void restore(Sm83State state) {
        Sm83State.Registers saved = state.registers();
        registers.a = saved.a();
        registers.f = saved.f();
        registers.b = saved.b();
        registers.c = saved.c();
        registers.d = saved.d();
        registers.e = saved.e();
        registers.h = saved.h();
        registers.l = saved.l();
        registers.sp = saved.sp();
        registers.pc = saved.pc();
        ime = state.ime();
        mode = state.mode();
        problem = state.problem();
        instructionAddress = state.instruction().address();
        opcode = state.instruction().opcode();
        prefixed = state.instruction().prefixed();
        cycleInInstruction = state.instruction().cycle();
        cyclesOfInstruction = state.instruction().cycles();
        restoreProgress(state.progress());
        highRam = internalHighRam && state.highRam() == null ? Sm83HighRam.empty() : state.highRam();
        busDuringDmaAddress = state.busDuringDmaAddress();
    }

    private void restoreProgress(Sm83State.Progress progress) {
        imeScheduled = progress.imeScheduled();
        haltBug = progress.haltBug();
        operand1 = progress.operand1();
        operand2 = progress.operand2();
        data = progress.data();
        servedInterrupt = progress.servedInterrupt();
        lastAccess = progress.lastAccess();
        interruptTaken = progress.interruptTaken();
    }

    /** Thrown when an access stopped the processor (a failed read or one during DMA): the cycle ends there. */
    static final class Sm83ReadFailed extends RuntimeException {

        private static final long serialVersionUID = 1L;

        Sm83ReadFailed() {
            super("The read stopped the processor", null, false, false);
        }
    }
}
