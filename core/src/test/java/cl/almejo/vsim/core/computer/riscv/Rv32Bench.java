package cl.almejo.vsim.core.computer.riscv;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A core on a {@link Rv32TestBus}, run one clock edge or one instruction at a time. */
final class Rv32Bench {

    /** Where the programs start: not 0, so an address that got lost is noticed. */
    static final int START = 0x1000;
    /** A place for data, far from the program. */
    static final int DATA = 0x8000;
    /** More edges than any instruction takes: a run that needs them is stuck. */
    private static final int MOST_EDGES = 16;

    final Rv32TestBus bus = new Rv32TestBus();
    final Rv32Core core;
    Rv32Inputs inputs = Rv32Inputs.NONE;

    Rv32Bench() {
        this(Rv32Options.UnansweredRead.STOP);
    }

    Rv32Bench(Rv32Options.UnansweredRead unansweredRead) {
        core = new Rv32Core(new Rv32Options(START, unansweredRead));
    }

    /** Puts {@code words} at the start of the program. */
    Rv32Bench program(int... words) {
        bus.load(START, words);
        return this;
    }

    /** Puts instructions of 16 bits at the start of the program, two per word. */
    Rv32Bench halves(int... halves) {
        for (int index = 0; index < halves.length; index += 2) {
            int high = index + 1 < halves.length ? halves[index + 1] : Rv32Assembler.C_NOP;
            bus.load(START + index * 2, Rv32Assembler.pair(halves[index], high));
        }
        return this;
    }

    Rv32Bench register(int index, int value) {
        Rv32State state = core.state();
        int[] values = new int[Rv32Registers.COUNT];
        state.registers().copyTo(values);
        values[index] = value;
        core.restore(new Rv32State(new Rv32Registers(values), state.pc(), state.stage(), state.instruction(),
                state.access(), state.progress(), state.problem()));
        return this;
    }

    Rv32Bench step() {
        core.step(bus, inputs);
        return this;
    }

    Rv32Bench steps(int count) {
        for (int index = 0; index < count; index++) {
            step();
        }
        return this;
    }

    /** Runs until the instruction the next edges begin is over; returns the edges it took. */
    int instruction() {
        long before = state().progress().begun();
        for (int edges = 1; edges <= MOST_EDGES; edges++) {
            step();
            Rv32State state = state();
            boolean over = state.progress().begun() > before && state.stage() == Rv32State.Stage.FETCH;
            if (over || state.problem().isPresent()) {
                return edges;
            }
        }
        throw new AssertionError("The instruction never ended: " + state());
    }

    /** The edges each of the next {@code count} instructions takes. */
    List<Integer> instructions(int count) {
        List<Integer> edges = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            edges.add(instruction());
        }
        return edges;
    }

    Rv32State state() {
        return core.state();
    }

    int register(int index) {
        return state().registers().get(index);
    }

    int pc() {
        return state().pc();
    }

    /** Checks that a trap stopped the core at {@code address}, as there is no handler. */
    void assertTrap(int cause, int address, int value) {
        assertThat(state().problem()).isEqualTo(Optional.of(new Rv32Problem(
                Rv32Problem.Kind.TRAP_WITHOUT_HANDLER, cause, address, value)));
        assertThat(state().stage()).isEqualTo(Rv32State.Stage.STOPPED);
        assertThat(state().access().kind()).isEqualTo(Rv32Access.Kind.NONE);
    }

    void assertUnansweredRead(int cause, int address, int value) {
        assertThat(state().problem()).isEqualTo(Optional.of(new Rv32Problem(
                Rv32Problem.Kind.UNANSWERED_READ, cause, address, value)));
        assertThat(state().stage()).isEqualTo(Rv32State.Stage.STOPPED);
    }
}
