package cl.almejo.vsim.core.computer.sm83;

import java.util.ArrayList;
import java.util.List;

/** A core on a {@link Sm83TestBus}, run one cycle or one instruction at a time, keeping every bus access. */
final class Sm83Bench {

    /** More cycles than any instruction takes: a run that needs them is stuck. */
    private static final int MOST_CYCLES = 64;

    final Sm83TestBus bus = new Sm83TestBus();
    final Sm83Core core;
    final List<Sm83Access> accesses = new ArrayList<>();
    final List<Integer> interruptsTaken = new ArrayList<>();
    int interruptsRequested;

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
        core.cycle(bus, interruptsRequested);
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
        return state.cycleInInstruction() >= state.cyclesOfInstruction()
                || state.mode() != Sm83State.Mode.RUNNING;
    }

    static Sm83Access read(int address, int value) {
        return new Sm83Access(address, value, Sm83Access.Kind.READ);
    }

    static Sm83Access write(int address, int value) {
        return new Sm83Access(address, value, Sm83Access.Kind.WRITE);
    }
}
