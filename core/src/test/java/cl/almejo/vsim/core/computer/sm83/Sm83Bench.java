package cl.almejo.vsim.core.computer.sm83;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** A core on a {@link Sm83TestBus}, run one cycle or one instruction at a time, keeping every bus access. */
final class Sm83Bench {

    /** How many values a byte has, and how many opcodes the base table and the CB table each have. */
    static final int BYTE_VALUES = 256;
    static final int OPCODES = 256;
    /** The eleven opcodes the SM83 does not have, as the published tables say,
            listed here on its own so the tests do not borrow the decoder's list. */
    static final Set<Integer> ILLEGAL_OPCODES = Set.of(0xD3, 0xDB, 0xDD, 0xE3, 0xE4, 0xEB, 0xEC, 0xED, 0xF4, 0xFC,
            0xFD);
    /** More cycles than any instruction takes: a run that needs them is stuck. */
    private static final int MOST_CYCLES = 64;

    final Sm83TestBus bus = new Sm83TestBus();
    final Sm83Core core;
    final List<Sm83Access> accesses = new ArrayList<>();
    final List<Integer> interruptsTaken = new ArrayList<>();
    int interruptsRequested;
    /** DMA: the bus belongs to somebody else, so the core may reach only its own high RAM. */
    boolean busReleased;

    Sm83Bench() {
        this(Sm83Options.defaults());
    }

    Sm83Bench(Sm83Options options) {
        core = new Sm83Core(options);
    }

    Sm83Bench start(Sm83StartState start) {
        core.restore(start.build());
        return this;
    }

    Sm83Bench load(int address, int... bytes) {
        bus.load(address, bytes);
        return this;
    }

    void cycle() {
        core.cycle(bus, interruptsRequested, busReleased);
        accesses.add(core.lastAccess());
        interruptsTaken.add(core.interruptTaken());
    }

    /** Runs until the instruction (or interrupt) that the next cycle starts is over; returns its cycles. */
    int instruction() {
        int cycles = 0;
        do {
            cycle();
            cycles++;
            if (cycles > MOST_CYCLES) {
                throw new AssertionError("The instruction never ended: " + core.state());
            }
        } while (!atBoundary(core.state()));
        return cycles;
    }

    void instructions(int count) {
        for (int index = 0; index < count; index++) {
            instruction();
        }
    }

    Sm83State state() {
        return core.state();
    }

    static boolean atBoundary(Sm83State state) {
        Sm83State.Instruction instruction = state.instruction();
        return instruction.cycle() >= instruction.cycles() || state.mode() != Sm83State.Mode.RUNNING;
    }

    static Sm83Access read(int address, int value) {
        return new Sm83Access(address, value, Sm83Access.Kind.READ);
    }

    static Sm83Access write(int address, int value) {
        return new Sm83Access(address, value, Sm83Access.Kind.WRITE);
    }
}
