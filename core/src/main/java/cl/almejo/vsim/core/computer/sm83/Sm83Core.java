package cl.almejo.vsim.core.computer.sm83;

import java.util.Objects;

/**
 * The SM83, the processor of the Game Boy, one machine cycle per {@link #cycle} with at most one access to the bus: the
 * part calls it at each rising edge of its clock. Every one of the 244 base opcodes and 256 CB opcodes takes its real
 * number of cycles (the opcode's fetch is its first cycle). Interrupts take five cycles, EI acts one instruction late,
 * HALT waits (and has its bug), STOP waits for the buttons' interrupt, and what is wrong (an illegal opcode, a read
 * nobody answered, in conflict or undefined) stops it with a {@link Sm83Problem} until {@link #reset}.
 *
 * <p>Not thread-safe: the simulation thread owns it. A new core is already reset.
 */
public final class Sm83Core {

    /** The five interrupt lines (IRQ): V-blank, LCD, timer, serial, buttons. */
    private static final int INTERRUPT_LINES = 0b11111;
    /** The buttons' interrupt, the only one that ends STOP. */
    private static final int BUTTONS_INTERRUPT = 0b10000;
    /** The registers a Game Boy leaves after its start (Pan Docs, «Power Up Sequence»), as OSOM's {@code reset}. */
    private static final int GAME_BOY_AF = 0x01B0;
    private static final int GAME_BOY_BC = 0x0013;
    private static final int GAME_BOY_DE = 0x00D8;
    private static final int GAME_BOY_HL = 0x014D;
    private static final int GAME_BOY_SP = 0xFFFE;
    private static final int PAIR_BC = 0;
    private static final int PAIR_DE = 1;
    private static final int PAIR_HL = 2;

    private final Sm83Options options;
    private final Sm83Machine machine;

    public Sm83Core(Sm83Options options) {
        this.options = Objects.requireNonNull(options, "options");
        machine = new Sm83Machine(options);
        reset();
    }

    /**
     * One machine cycle on {@code bus}, with {@code interruptsRequested} the interrupts asked for and enabled (IRQ, bit
     * 0 first; the bits above 4 are ignored).
     */
    public void cycle(Sm83Bus bus, int interruptsRequested) {
        cycle(bus, interruptsRequested, false);
    }

    /**
     * As {@link #cycle(Sm83Bus, int)}, and {@code busReleased} says that someone else (the video's DMA) owns the bus in
     * this cycle: the core keeps executing, but an access that needs the bus never reaches it. Only FF80–FFFE of the
     * high RAM inside answer; FFFF (IE) counts as bus, as Pan Docs says only HRAM is reachable. What the core does then
     * follows «Lectura sin respuesta»: it stops with {@link Sm83Problem.Kind#BUS_DURING_DMA}, or the read gives FF and
     * the write is lost, and the first such address is kept in {@link Sm83State#busDuringDmaAddress()}.
     */
    public void cycle(Sm83Bus bus, int interruptsRequested, boolean busReleased) {
        Objects.requireNonNull(bus, "bus");
        machine.beginCycle(bus, interruptsRequested & INTERRUPT_LINES, busReleased);
        try {
            switch (machine.mode) {
                case RUNNING -> run();
                case HALTED -> wakeWhen(machine.interruptsRequested != 0);
                case STOPPED -> wakeWhen((machine.interruptsRequested & BUTTONS_INTERRUPT) != 0);
                case STOPPED_BY_PROBLEM -> { }
            }
        } catch (Sm83Machine.Sm83ReadFailed stopped) {
            // Not lost: the read put its problem in the state and stopped the processor; the cycle ends here.
            assert machine.problem != null : stopped;
        }
    }

    /** Back to the start: registers as the options say, PC at the start address, interrupts off, no problem. */
    public void reset() {
        Sm83Registers registers = machine.registers;
        boolean gameBoy = options.startRegisters() == Sm83Options.StartRegisters.GAME_BOY;
        registers.setStackPair(Sm83Registers.CODE_AF, gameBoy ? GAME_BOY_AF : 0);
        registers.setPair(PAIR_BC, gameBoy ? GAME_BOY_BC : 0);
        registers.setPair(PAIR_DE, gameBoy ? GAME_BOY_DE : 0);
        registers.setPair(PAIR_HL, gameBoy ? GAME_BOY_HL : 0);
        registers.sp = gameBoy ? GAME_BOY_SP : 0;
        registers.pc = options.startAddress();
        machine.ime = false;
        machine.imeScheduled = false;
        machine.haltBug = false;
        machine.mode = Sm83State.Mode.RUNNING;
        machine.problem = null;
        machine.beginInstruction();
        machine.cycleInInstruction = 0;
        machine.cyclesOfInstruction = 0;
        machine.lastAccess = Sm83Access.none(registers.pc);
        machine.interruptTaken = 0;
        machine.resetInside();
    }

    /** An immutable copy of the whole state, to show it or to {@link #restore} it later. */
    public Sm83State state() {
        return machine.state();
    }

    /** Back to {@code state}, even one taken in the middle of an instruction: the next cycle goes on from there. */
    public void restore(Sm83State state) {
        machine.restore(Objects.requireNonNull(state, "state"));
    }

    /** The bus access of the last cycle. */
    public Sm83Access lastAccess() {
        return machine.lastAccess;
    }

    /** The bit of the interrupt the last cycle took (for IACK), 0 when none. */
    public int interruptTaken() {
        return machine.interruptTaken;
    }

    private void wakeWhen(boolean wake) {
        if (wake) {
            machine.mode = Sm83State.Mode.RUNNING;
        }
    }

    private void run() {
        if (machine.cycleInInstruction < machine.cyclesOfInstruction) {
            machine.cycleInInstruction++;
            continueInstruction();
        } else if (machine.ime && machine.interruptsRequested != 0) {
            Sm83ControlFlow.beginInterrupt(machine);
        } else {
            fetch();
        }
    }

    /** The first cycle of an instruction: EI's delay ends, the opcode is read and, if it takes one cycle, it runs. */
    private void fetch() {
        boolean imeBeginsNow = machine.imeScheduled;
        if (machine.imeScheduled) {
            machine.ime = true;
            machine.imeScheduled = false;
        }
        machine.beginInstruction();
        int opcode = machine.read(machine.registers.pc);
        if (machine.haltBug) {
            machine.haltBug = false;
        } else {
            machine.registers.advance();
        }
        machine.opcode = opcode;
        machine.cyclesOfInstruction = Sm83Decoder.cycles(machine.registers, opcode);
        switch (Sm83Decoder.family(opcode)) {
            case ILLEGAL -> machine.stopBy(new Sm83Problem(Sm83Problem.Kind.ILLEGAL_OPCODE,
                    machine.instructionAddress));
            case PREFIX -> { }
            default -> Sm83Decoder.step(machine, opcode, 1);
        }
        if (imeBeginsNow && opcode == Sm83Opcode.HALT && machine.interruptsRequested != 0) {
            // EI right before HALT with a request: the interrupt is served and returns to the HALT (Pan Docs, HALT bug)
            machine.registers.pc = machine.instructionAddress;
        }
    }

    private void continueInstruction() {
        int cycle = machine.cycleInInstruction;
        if (machine.servedInterrupt != 0) {
            Sm83ControlFlow.interruptStep(machine, cycle);
        } else if (machine.prefixed) {
            Sm83Prefixed.step(machine, machine.opcode, cycle);
        } else if (machine.opcode == Sm83Opcode.PREFIX) {
            int opcode = machine.readImmediate();
            machine.opcode = opcode;
            machine.prefixed = true;
            machine.cyclesOfInstruction = Sm83Prefixed.cycles(opcode);
            Sm83Prefixed.step(machine, opcode, cycle);
        } else {
            Sm83Decoder.step(machine, machine.opcode, cycle);
        }
    }
}
