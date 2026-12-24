package cl.almejo.vsim.core.computer.riscv;

/**
 * The mode, the control and status registers and the counters while the core runs: what a program reads and writes in
 * them, which interrupt is to be taken, and what entering and leaving a trap change.
 */
final class Rv32Csrs {

    /** In {@code mstatus}: whether machine mode allows interrupts. */
    static final int MIE = 1 << 3;
    /** What MIE was before the last trap. */
    private static final int MPIE = 1 << 7;
    /** The mode before the last trap: 11 for machine, 00 for user; the other two do not exist here. */
    private static final int MPP = 0b11 << 11;
    /** Loads and stores with the rights of MPP: kept, but without memory protection it changes nothing. */
    private static final int MPRV = 1 << 17;
    /** Forbids WFI in user mode. */
    private static final int TW = 1 << 21;

    /** Bits of {@code mie} and {@code mip}; each one's number is the cause of its interrupt. */
    private static final int SOFTWARE = 1 << 3;
    private static final int TIMER = 1 << 7;
    private static final int EXTERNAL = 1 << 11;
    private static final int EVERY_INTERRUPT = SOFTWARE | TIMER | EXTERNAL;
    /** An answer of {@link #interruptToTake()}: none. The cause of an interrupt is never 0. */
    static final int NO_INTERRUPT = 0;

    /** In {@code mtvec}: each interrupt has its own place, 4 bytes per cause after the base. */
    private static final int VECTORED = 1;
    private static final int VECTOR_SIZE = 4;
    /** Bit 1 of {@code mtvec} is reserved. */
    private static final int MTVEC_BITS = ~0b10;
    /** Instructions are at even addresses. */
    private static final int MEPC_BITS = ~1;
    /** The bits of {@code mcounteren} for {@code cycle} and {@code instret}; there is no {@code time}. */
    private static final int COUNTER_BITS = 0b101;
    /** 32 bits, with A, C, I, M and user mode. */
    private static final int MISA_VALUE = 1 << 30 | 1 | 1 << 2 | 1 << 8 | 1 << 12 | 1 << 20;

    private static final long LOWER_WORD = 0xFFFFFFFFL;

    private boolean machineMode;
    private int mstatus;
    private int enabled;
    private int requested;
    private int mtvec;
    private boolean handlerWritten;
    private int mscratch;
    private int mepc;
    private int mcause;
    private int mtval;
    private int mcounteren;
    private long cycles;
    private long instructions;
    /** Whether this edge wrote the counter: then it keeps what was written instead of counting. */
    private boolean cyclesWritten;
    private boolean instructionsWritten;

    /** After a reset: machine mode, no interrupts, no handler; what the manual leaves free is 0. */
    void reset() {
        machineMode = true;
        mstatus = 0;
        enabled = 0;
        requested = 0;
        mtvec = 0;
        handlerWritten = false;
        mscratch = 0;
        mepc = 0;
        mcause = 0;
        mtval = 0;
        mcounteren = 0;
        cycles = 0;
        instructions = 0;
        cyclesWritten = false;
        instructionsWritten = false;
    }

    void beginEdge(Rv32Inputs inputs) {
        requested = (inputs.external() ? EXTERNAL : 0) | (inputs.timer() ? TIMER : 0)
                | (inputs.software() ? SOFTWARE : 0);
        cyclesWritten = false;
        instructionsWritten = false;
    }

    void endEdge() {
        if (!cyclesWritten) {
            cycles++;
        }
    }

    /** An instruction ended without a trap. */
    void countInstruction() {
        if (!instructionsWritten) {
            instructions++;
        }
    }

    boolean isMachineMode() {
        return machineMode;
    }

    boolean hasHandler() {
        return handlerWritten;
    }

    /** Whether an enabled interrupt would be taken now: always in user mode, with MIE in machine mode. */
    boolean interruptsAllowed() {
        return !machineMode || (mstatus & MIE) != 0;
    }

    /** Whether WFI is an instruction now. */
    boolean allowsWaiting() {
        return machineMode || (mstatus & TW) == 0;
    }

    /** Whether an enabled interrupt is requested, which ends WFI even when MIE does not allow taking it. */
    boolean hasPendingInterrupt() {
        return (enabled & requested) != 0;
    }

    /** The cause of the interrupt to take now, first external, then software, then timer. */
    int interruptToTake() {
        int pending = enabled & requested;
        if (pending == 0 || machineMode && (mstatus & MIE) == 0) {
            return NO_INTERRUPT;
        }
        int first = (pending & EXTERNAL) != 0 ? EXTERNAL : (pending & SOFTWARE) != 0 ? SOFTWARE : TIMER;
        return Rv32Cause.INTERRUPT | Integer.numberOfTrailingZeros(first);
    }

    /** Enters machine mode because of {@code cause} at {@code address}; returns where the handler is. */
    int enterTrap(int cause, int address, int value) {
        mepc = address;
        mcause = cause;
        mtval = value;
        int before = (machineMode ? MPP : 0) | ((mstatus & MIE) != 0 ? MPIE : 0);
        mstatus = mstatus & ~(MPP | MPIE | MIE) | before;
        machineMode = true;
        int base = mtvec & ~VECTORED;
        boolean ownPlace = (mtvec & VECTORED) != 0 && (cause & Rv32Cause.INTERRUPT) != 0;
        return ownPlace ? base + VECTOR_SIZE * (cause & ~Rv32Cause.INTERRUPT) : base;
    }

    /** MRET: back to the mode and the interrupts before the trap; returns where to go on. */
    int leaveTrap() {
        machineMode = (mstatus & MPP) != 0;
        int allowed = (mstatus & MPIE) != 0 ? MIE : 0;
        int cleared = MPP | MIE | (machineMode ? 0 : MPRV);
        mstatus = mstatus & ~cleared | MPIE | allowed;
        return mepc;
    }

    /** Whether the program running may use the register at {@code address}, and write it if {@code writes}. */
    boolean isAllowed(int address, boolean writes) {
        boolean ofMachine = (address >>> 8 & 0b11) != 0;
        boolean readOnly = address >>> 10 == 0b11;
        if (!Rv32Csr.exists(address) || writes && readOnly) {
            return false;
        }
        return machineMode || !ofMachine && (mcounteren >>> (address & 0x1F) & 1) != 0;
    }

    /** What {@code address} holds; the registers that exist only to read 0 come here too. */
    int read(int address) {
        return switch (address) {
            case Rv32Csr.MSTATUS -> mstatus;
            case Rv32Csr.MISA -> MISA_VALUE;
            case Rv32Csr.MIE -> enabled;
            case Rv32Csr.MIP -> requested;
            case Rv32Csr.MTVEC -> mtvec;
            case Rv32Csr.MCOUNTEREN -> mcounteren;
            case Rv32Csr.MSCRATCH -> mscratch;
            case Rv32Csr.MEPC -> mepc;
            case Rv32Csr.MCAUSE -> mcause;
            case Rv32Csr.MTVAL -> mtval;
            case Rv32Csr.MCYCLE, Rv32Csr.CYCLE -> (int) cycles;
            case Rv32Csr.MCYCLEH, Rv32Csr.CYCLEH -> (int) (cycles >>> Integer.SIZE);
            case Rv32Csr.MINSTRET, Rv32Csr.INSTRET -> (int) instructions;
            case Rv32Csr.MINSTRETH, Rv32Csr.INSTRETH -> (int) (instructions >>> Integer.SIZE);
            default -> 0;
        };
    }

    /** Writes what the register keeps of {@code value}; the ones that are fixed keep nothing. */
    void write(int address, int value) {
        switch (address) {
            case Rv32Csr.MSTATUS -> writeStatus(value);
            case Rv32Csr.MIE -> enabled = value & EVERY_INTERRUPT;
            case Rv32Csr.MTVEC -> {
                mtvec = value & MTVEC_BITS;
                handlerWritten = true;
            }
            case Rv32Csr.MCOUNTEREN -> mcounteren = value & COUNTER_BITS;
            case Rv32Csr.MSCRATCH -> mscratch = value;
            case Rv32Csr.MEPC -> mepc = value & MEPC_BITS;
            case Rv32Csr.MCAUSE -> mcause = value;
            case Rv32Csr.MTVAL -> mtval = value;
            case Rv32Csr.MCYCLE -> writeCycles(withLower(cycles, value));
            case Rv32Csr.MCYCLEH -> writeCycles(withUpper(cycles, value));
            case Rv32Csr.MINSTRET -> writeInstructions(withLower(instructions, value));
            case Rv32Csr.MINSTRETH -> writeInstructions(withUpper(instructions, value));
            default -> { }
        }
    }

    /** A mode that does not exist here is not kept in MPP: the old one stays. */
    private void writeStatus(int value) {
        int previousMode = value & MPP;
        boolean exists = previousMode == 0 || previousMode == MPP;
        mstatus = value & (MIE | MPIE | MPRV | TW) | (exists ? previousMode : mstatus & MPP);
    }

    private void writeCycles(long value) {
        cycles = value;
        cyclesWritten = true;
    }

    private void writeInstructions(long value) {
        instructions = value;
        instructionsWritten = true;
    }

    private static long withLower(long counter, int value) {
        return counter & ~LOWER_WORD | Integer.toUnsignedLong(value);
    }

    private static long withUpper(long counter, int value) {
        return counter & LOWER_WORD | (long) value << Integer.SIZE;
    }

    Rv32MachineState state() {
        return new Rv32MachineState(
                machineMode ? Rv32MachineState.Mode.MACHINE : Rv32MachineState.Mode.USER, mstatus,
                new Rv32MachineState.Interrupts(enabled, requested),
                new Rv32MachineState.Handler(mtvec, handlerWritten, mscratch),
                new Rv32MachineState.Trap(mepc, mcause, mtval),
                new Rv32MachineState.Counters(cycles, instructions, mcounteren));
    }

    void restore(Rv32MachineState state) {
        machineMode = state.mode() == Rv32MachineState.Mode.MACHINE;
        mstatus = state.mstatus();
        enabled = state.interrupts().enabled();
        requested = state.interrupts().requested();
        mtvec = state.handler().mtvec();
        handlerWritten = state.handler().written();
        mscratch = state.handler().mscratch();
        mepc = state.trap().mepc();
        mcause = state.trap().mcause();
        mtval = state.trap().mtval();
        mcounteren = state.counters().mcounteren();
        cycles = state.counters().cycles();
        instructions = state.counters().instructions();
        cyclesWritten = false;
        instructionsWritten = false;
    }
}
