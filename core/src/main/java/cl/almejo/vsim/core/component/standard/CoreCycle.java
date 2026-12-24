package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Bus;
import cl.almejo.vsim.core.computer.sm83.Sm83Core;
import cl.almejo.vsim.core.computer.sm83.Sm83Options;
import cl.almejo.vsim.core.computer.sm83.Sm83Problem;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;

import java.util.ArrayList;
import java.util.List;

/**
 * The bus logic of the SM83 core, in plain values: one machine cycle of {@link Sm83Core} per edge, with at most one
 * access to the bus (spec 2026-12-17-cpu-game-boy §4). It knows nothing of pins; the part that owns it drives them.
 *
 * <p>The bus is two edges long. After an edge the owner asks to {@link #announce} the cycle that is <em>about to
 * run</em> and puts its access out; at the next {@link #edge} the owner answers the read and that cycle runs. To know a
 * cycle's access before the answer is there, it runs first on a probe bus that answers 0 and goes back
 * ({@link Sm83Core#restore}): the address of a cycle never depends on the byte it reads, and the interrupts it saw
 * (those given at the announcement) are kept for the real run, so both runs are the same cycle. A cycle that reads
 * nothing from the bus does not go back: its probe run is the real one, and the edge only takes it.
 *
 * <p>Each edge is {@link #edge} (or {@link #reset}) followed by {@link #announce}. Belongs to the simulation thread.
 */
final class CoreCycle {

    /** A bus for the edges that take no answer ({@link #wantsData()} is false): it answers 0 and drops the writes. */
    static final Sm83Bus NO_DATA = new ProbeBus();
    private static final int UNKNOWN_CHANGES = -1;

    private final Sm83Core core;
    /** The access announced: the cycle the next edge runs. */
    private Sm83Access announced;
    /** The interrupts that cycle saw when it was announced. */
    private int announcedInterrupts;
    /** The interrupt that cycle takes, for IACK. */
    private int interruptTaken;
    /** Whether it is a cycle without the bus (someone else owns it). */
    private boolean released;
    /**
     * The state after the last edge: what the part shows and saves. The core itself may be one cycle ahead of it (see
     * {@link #ahead}).
     */
    private Sm83State committed;
    /** The state before the last edge, to work out {@link #changed} when it is asked for; null once that is known. */
    private Sm83State previous;
    /** The registers the last cycle changed, {@link #UNKNOWN_CHANGES} until {@link #changed()} works them out. */
    private int changed;
    /** How many instructions have begun since the start, serving an interrupt counting as one. */
    private long begun;
    /** Whether the last edge began one. */
    private boolean beganAtLastEdge;
    /**
     * Whether the core already ran the announced cycle: one that reads nothing from the bus (a write, an inside access,
     * a cycle without access, a halt) does the same on the probe as at the edge, so the probe's run is kept and the
     * edge only takes it. A read is always run again at the edge, with its answer.
     */
    private boolean ahead;

    CoreCycle(Sm83Options options) {
        core = new Sm83Core(options);
        committed = core.state();
        announced = Sm83Access.none(committed.registers().pc());
    }

    /** RST at this edge: registers, PC and a problem, all back to the start. {@link #announce} follows. */
    void reset() {
        core.reset();
        changed = 0;
        previous = null;
        beganAtLastEdge = false;
        ahead = false;
        committed = core.state();
    }

    /** Whether the announced cycle is a read still to run, so that {@link #edge} takes its answer from the bus. */
    boolean wantsData() {
        return !ahead;
    }

    /**
     * Runs the announced cycle. {@code data} answers its read and is only used when {@link #wantsData()}; a write was
     * announced already, so the bus only needs to take it. {@link #announce} follows.
     */
    void edge(Sm83Bus data) {
        if (!ahead) {
            core.cycle(data, announcedInterrupts, released);
        }
        previous = committed;
        changed = UNKNOWN_CHANGES;
        beganAtLastEdge = beginsAnInstruction(committed);
        if (beganAtLastEdge) {
            begun++;
        }
        ahead = false;
        committed = core.state();
    }

    /**
     * Runs the next cycle on a probe bus to learn what it will do on the bus, and goes back when that cycle reads (the
     * edge runs it again with the answer). May be asked again before the edge, when the bus changes hands.
     *
     * @param interrupts  what IRQ shows now: the real run sees the same
     * @param busReleased whether someone else (the video's DMA) owns the bus in that cycle
     */
    void announce(int interrupts, boolean busReleased) {
        if (ahead) {
            core.restore(committed);
        }
        core.cycle(NO_DATA, interrupts, busReleased);
        Sm83Access access = core.lastAccess();
        interruptTaken = core.interruptTaken();
        ahead = access.kind() != Sm83Access.Kind.READ;
        if (!ahead) {
            core.restore(committed);
        }
        announced = access;
        announcedInterrupts = interrupts;
        released = busReleased;
    }

    /**
     * Whether the cycle run from {@code before} is the first of an instruction or of the five that serve an interrupt:
     * not while HALT or STOP wait or a problem stopped it, not in the middle of an instruction.
     */
    private static boolean beginsAnInstruction(Sm83State before) {
        return before.mode() == Sm83State.Mode.RUNNING
                && before.instruction().cycle() >= before.instruction().cycles();
    }

    /** The access of the cycle the next edge runs; a read's byte is not known yet and shows as 0. */
    Sm83Access access() {
        return announced;
    }

    /**
     * Whether the announced cycle asks for a read of the bus, RD: not while someone else owns it, not for an access
     * served inside (nothing outside may answer or write), and not with RST = 1 ({@code resetting}): the core will not
     * run that cycle at the next edge (it restarts), so a memory on the same clock must not see it. RST has to settle
     * before the edge, as a flip-flop's input does.
     */
    boolean reads(boolean resetting) {
        return !resetting && usesTheBusTo(Sm83Access.Kind.READ);
    }

    /** Whether the announced cycle asks for a write on the bus, WR: under the rules of {@link #reads}. */
    boolean writes(boolean resetting) {
        return !resetting && usesTheBusTo(Sm83Access.Kind.WRITE);
    }

    private boolean usesTheBusTo(Sm83Access.Kind kind) {
        return !released && !announced.inside() && announced.kind() == kind;
    }

    /** The interrupts given when that cycle was announced. */
    int interrupts() {
        return announcedInterrupts;
    }

    /** The bit of the interrupt that cycle takes (IACK), 0 when none. */
    int interruptTaken() {
        return interruptTaken;
    }

    /** Whether that cycle is one without the bus. */
    boolean released() {
        return released;
    }

    /** Whether the core waits in HALT or STOP after the last edge. */
    boolean waiting() {
        return committed.mode() == Sm83State.Mode.HALTED || committed.mode() == Sm83State.Mode.STOPPED;
    }

    /** The state after the last edge. */
    Sm83State state() {
        return committed;
    }

    /** The registers the last cycle changed, worked out the first time they are asked for. */
    int changed() {
        if (changed == UNKNOWN_CHANGES) {
            changed = GameBoyCoreState.changedBetween(previous, committed);
            previous = null;
        }
        return changed;
    }

    InstructionProgress instructionProgress() {
        return new InstructionProgress(begun, beganAtLastEdge,
                committed.mode() == Sm83State.Mode.STOPPED_BY_PROBLEM);
    }

    /** Why the core stopped and what it lost during DMA, in that order, in a list the caller may add to. */
    List<GameBoyCoreProblem> problems(String componentId) {
        List<GameBoyCoreProblem> problems = new ArrayList<>();
        Sm83Problem stopped = committed.problem();
        if (stopped != null) {
            problems.add(GameBoyCoreProblem.of(componentId, causeOf(stopped.kind()), stopped.address()));
        }
        if (committed.busDuringDmaAddress() != Sm83State.NO_ADDRESS) {
            problems.add(GameBoyCoreProblem.of(componentId, GameBoyCoreProblem.Cause.BUS_DURING_DMA_LOST,
                    committed.busDuringDmaAddress()));
        }
        return problems;
    }

    private static GameBoyCoreProblem.Cause causeOf(Sm83Problem.Kind kind) {
        return switch (kind) {
            case ILLEGAL_OPCODE -> GameBoyCoreProblem.Cause.ILLEGAL_OPCODE;
            case UNANSWERED_READ -> GameBoyCoreProblem.Cause.UNANSWERED_READ;
            case CONFLICT_READ -> GameBoyCoreProblem.Cause.CONFLICT_READ;
            case UNDEFINED_READ -> GameBoyCoreProblem.Cause.UNDEFINED_READ;
            case BUS_DURING_DMA -> GameBoyCoreProblem.Cause.BUS_DURING_DMA;
        };
    }

    /** Everything needed to go on from an instant, between two edges. */
    record Snapshot(Sm83State core, Sm83Access announced, int announcedInterrupts, int interruptTaken, int changed,
                    boolean released, long begun, boolean beganAtLastEdge) {
    }

    Snapshot save() {
        return new Snapshot(committed, announced, announcedInterrupts, interruptTaken, changed(), released, begun,
                beganAtLastEdge);
    }

    void restore(Snapshot saved) {
        core.restore(saved.core());
        committed = saved.core();
        previous = null;
        ahead = false;
        announced = saved.announced();
        announcedInterrupts = saved.announcedInterrupts();
        interruptTaken = saved.interruptTaken();
        changed = saved.changed();
        released = saved.released();
        begun = saved.begun();
        beganAtLastEdge = saved.beganAtLastEdge();
    }

    /** Answers every read with 0 and drops every write: only the access the core asks for matters. */
    private static final class ProbeBus implements Sm83Bus {

        @Override
        public int read(int address) {
            return 0;
        }

        @Override
        public void write(int address, int value) {
            // nothing to do: the core remembers its last access
        }
    }
}
