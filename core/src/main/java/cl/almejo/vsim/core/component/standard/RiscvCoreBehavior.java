package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.RiscvCoreState.Undefined;
import cl.almejo.vsim.core.computer.riscv.Rv32Access;
import cl.almejo.vsim.core.computer.riscv.Rv32Bus;
import cl.almejo.vsim.core.computer.riscv.Rv32Core;
import cl.almejo.vsim.core.computer.riscv.Rv32Inputs;
import cl.almejo.vsim.core.computer.riscv.Rv32Options;
import cl.almejo.vsim.core.computer.riscv.Rv32Problem;
import cl.almejo.vsim.core.computer.riscv.Rv32State;
import cl.almejo.vsim.core.simulation.ProblemSource;
import cl.almejo.vsim.core.simulation.RiscvCoreProblem;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The «CPU RISC-V (RV32IMAC)» while simulating: one {@link Rv32Core#step} per rising edge of {@code CLK}, with at most
 * one access to the bus (spec 2026-12-23-cpu-riscv §3).
 *
 * <p>After an edge the part puts A, DO, RD, WR and HALT of the cycle that is about to run; at the next edge it takes
 * DI. So a RAM on the same clock works whether it writes on the rising edge (it sees at the edge the pins of the cycle
 * before) or on the falling one (it writes in the middle of the cycle). One without a clock writes all the time WR is
 * on, so WR goes off first, then A and DO change, and only then WR goes on again: one unit apart each. A gate between A
 * and the chip select of such a RAM is one unit late too, so it may still take a store meant for something else.
 *
 * <p>RST = 1 at an edge resets the processor, and while RST = 1 RD and WR are 0. Unconnected RST and interrupts count
 * as 0; one that is not a 0 or a 1 changes nothing and is shown as a problem, as is a CLK driven Z or in conflict
 * (which is never an edge). A byte of DI that is Z, or every byte of a DI in conflict, is one nobody gave.
 *
 * <p>The processor's whole state is copied only to save it or to draw it, never at each edge (the copy costs more than
 * the edge itself). Belongs to the simulation thread.
 */
public final class RiscvCoreBehavior implements Behavior, ProblemSource {

    static final int CLOCK = 0;
    static final int RESET = 1;
    static final int DATA_IN = 2;
    static final int EXTERNAL = 3;
    static final int TIMER = 4;
    static final int SOFTWARE = 5;
    static final int ADDRESS = 6;
    static final int DATA_OUT = 7;
    static final int READ = 8;
    static final int WRITE = 9;
    static final int HALT = 10;
    private static final int PIN_COUNT = 11;

    /** WR goes off this many units after the edge: a RAM on the same clock still sees the old one at it. */
    private static final long WRITE_OFF_DELAY = 1;
    /** The other outputs move when no memory is writing any more. */
    private static final long OUTPUT_DELAY = 2;
    /** WR goes on when A and DO are there already. */
    private static final long WRITE_ON_DELAY = 3;
    private static final Value NO_BYTES = Value.of(RiscvCoreTypes.WRITE_WIDTH, 0);
    private static final int LANES = 4;
    private static final int LANE_BITS = 0xFF;
    private static final long STATE_BYTES = 1_000;

    private final Rv32Options options;
    private final Rv32Core core;
    private final ClockEdgeDetector edge = ClockEdgeDetector.forEdge(StandardParameters.RISING);
    private final DataBus bus = new DataBus();
    /** One for each way the three requests can be, so that an edge allocates none. */
    private final Rv32Inputs[] inputs = everyInput();

    private final EdgeOutputs outputs = new EdgeOutputs(PIN_COUNT);
    /** The part goes on from the one it replaces ({@link #adoptStateFrom}): it does not start again. */
    private boolean adopted;
    /** The access the last edge took the answer of (null before the first one, after a reset and once stopped). */
    private Rv32Access taken;
    /** The word DI gave at that edge, and whether any byte the processor needed was missing. */
    private int takenWord;
    private boolean takenUndefined;
    /** Which clock of the instruction the last edge was, from 1, and how many it takes; 0 and 0 when none. */
    private int cycle;
    private int cycles;
    private boolean counterChanged;
    private boolean permissionChanged;
    private long begun;
    private boolean beganAtLastEdge;
    private Undefined undefined = Undefined.NONE;
    private VisibleState visibleState;

    RiscvCoreBehavior(Map<String, Object> parameters) {
        options = RiscvCoreTypes.options(parameters);
        core = new Rv32Core(options);
    }

    private static Rv32Inputs[] everyInput() {
        Rv32Inputs[] every = new Rv32Inputs[1 << 3];
        for (int bits = 0; bits < every.length; bits++) {
            every[bits] = new Rv32Inputs((bits & 1) != 0, (bits & 2) != 0, (bits & 4) != 0);
        }
        return every;
    }

    @Override
    public void initialize(BehaviorContext context) {
        if (!adopted) {
            edge.start(context.input(CLOCK));
            undefined = withClock(GameBoyBusPins.isUndefinedClock(context, CLOCK));
        }
        driveSince(context, adopted ? outputs.sinceEdge(context) : WRITE_ON_DELAY);
        adopted = false;
    }

    /**
     * «Mostrar registros» changes the part's size and nothing of what it does: the processor goes on where it was. With
     * another start address or another «Lectura sin respuesta» it is another processor, and starts again.
     */
    @Override
    public void adoptStateFrom(Behavior previous) {
        if (previous instanceof RiscvCoreBehavior processor && processor.options.equals(options)) {
            restoreState(processor.saveState());
            adopted = true;
        }
    }

    /**
     * Every output when the last edge was {@code sinceEdge} units ago: what that edge had still on its way arrives when
     * it would have, and until then the pins have what they had.
     */
    private void driveSince(BehaviorContext context, long sinceEdge) {
        if (sinceEdge < OUTPUT_DELAY) {
            outputs.putBack(context, ADDRESS);
            outputs.putBack(context, DATA_OUT);
            outputs.putBack(context, HALT);
            outputs.putBack(context, READ);
        }
        if (sinceEdge < WRITE_OFF_DELAY) {
            outputs.putBack(context, WRITE);
        }
        long outputDelay = Math.max(0, OUTPUT_DELAY - sinceEdge);
        driveCycle(context, outputDelay);
        driveRead(context, outputDelay);
        if (sinceEdge < WRITE_ON_DELAY) {
            outputs.drive(context, WRITE, NO_BYTES, Math.max(0, WRITE_OFF_DELAY - sinceEdge));
        }
        outputs.drive(context, WRITE, bytesWritten(context), Math.max(0, WRITE_ON_DELAY - sinceEdge));
    }

    private Undefined withClock(boolean clock) {
        return new Undefined(clock, undefined.reset(), undefined.external(), undefined.timer(), undefined.software());
    }

    /** The clean fall of CLK changes nothing: the part acts on the rise, and Z or a conflict is always told. */
    @Override
    public Optional<ClockStep> ignoredStep(int pinIndex) {
        return edge.ignoredStep(pinIndex, CLOCK);
    }

    @Override
    public void inputChanged(BehaviorContext context, int pinIndex) {
        if (pinIndex == RESET) {
            driveRead(context, OUTPUT_DELAY);
            driveWrite(context);
        }
        if (pinIndex != CLOCK) {
            return;
        }
        Value clock = context.input(CLOCK);
        boolean clockUndefined = GameBoyBusPins.isUndefinedClock(context, CLOCK);
        if (clockUndefined != undefined.clock()) {
            undefined = withClock(clockUndefined);
            visibleState = null;
        }
        if (edge.step(clock)) {
            atEdge(context);
        }
    }

    private void atEdge(BehaviorContext context) {
        outputs.beginEdge(context);
        int reset = GameBoyBusPins.bit(context, RESET);
        int external = GameBoyBusPins.bit(context, EXTERNAL);
        int timer = GameBoyBusPins.bit(context, TIMER);
        int software = GameBoyBusPins.bit(context, SOFTWARE);
        noteUndefined(reset, external, timer, software);
        int counter = core.pc();
        boolean permission = core.interruptsAllowed();
        if (reset == 1) {
            core.reset();
            forgetLastEdge();
        } else {
            step(context, inputs[isOne(external) | isOne(timer) << 1 | isOne(software) << 2]);
        }
        counterChanged = reset != 1 && core.pc() != counter;
        permissionChanged = reset != 1 && core.interruptsAllowed() != permission;
        visibleState = null;
        driveCycle(context, OUTPUT_DELAY);
        driveRead(context, OUTPUT_DELAY);
        driveWrite(context);
    }

    /** Notes which of the inputs read at an edge are not a 0 or a 1; a new record only when that changes. */
    private void noteUndefined(int reset, int external, int timer, int software) {
        boolean anyUndefined = (reset | external | timer | software) < 0;
        if (anyUndefined || undefined.any()) {
            undefined = new Undefined(undefined.clock(), reset == GameBoyBusPins.UNDEFINED,
                    external == GameBoyBusPins.UNDEFINED, timer == GameBoyBusPins.UNDEFINED,
                    software == GameBoyBusPins.UNDEFINED);
        }
    }

    private static int isOne(int bit) {
        return bit == 1 ? 1 : 0;
    }

    private void forgetLastEdge() {
        taken = null;
        takenWord = 0;
        takenUndefined = false;
        cycle = 0;
        cycles = 0;
        beganAtLastEdge = false;
    }

    private void step(BehaviorContext context, Rv32Inputs requests) {
        Rv32Access shown = core.isStopped() ? null : core.access();
        bus.data = context.input(DATA_IN);
        core.step(bus, requests);
        taken = shown;
        takenWord = 0;
        takenUndefined = false;
        if (shown != null && shown.kind() == Rv32Access.Kind.READ) {
            long answer = bus.read(shown.address());
            takenWord = Rv32Bus.word(answer);
            takenUndefined = (Rv32Bus.undefinedBytes(answer) & shown.mask()) != 0;
        }
        countCycle();
    }

    /**
     * Which clock of which instruction this was. A clock that begins nothing and follows a finished instruction (the
     * wait after WFI, the first half of an instruction that crosses a word) belongs to none.
     */
    private void countCycle() {
        beganAtLastEdge = core.beganAtLastEdge();
        if (beganAtLastEdge) {
            begun++;
            cycle = 1;
            cycles = core.clocksOfBegunInstruction();
        } else if (cycle < cycles) {
            cycle++;
        } else {
            cycle = 0;
            cycles = 0;
        }
    }

    @Override
    public Optional<InstructionProgress> instructionProgress() {
        return Optional.of(new InstructionProgress(begun, beganAtLastEdge, core.isStopped()));
    }

    /** A, DO and HALT of the cycle that is about to run. */
    private void driveCycle(BehaviorContext context, long delay) {
        Rv32Access access = core.access();
        outputs.drive(context, ADDRESS, word(access.address()), delay);
        outputs.drive(context, DATA_OUT, word(access.value()), delay);
        outputs.drive(context, HALT, Value.of(core.isWaiting()), delay);
    }

    private static Value word(int bits) {
        return Value.of(RiscvCoreTypes.WORD_WIDTH, Integer.toUnsignedLong(bits));
    }

    /**
     * RD of the access, 0 while RST is 1: the processor will not run that cycle at the next edge, so a memory on the
     * same clock must not see it. The same goes for WR.
     */
    private void driveRead(BehaviorContext context, long delay) {
        boolean reading = core.access().kind() == Rv32Access.Kind.READ;
        outputs.drive(context, READ, Value.of(reading && !isReset(context)), delay);
    }

    /**
     * WR of the access: off at once, and on again only after A and DO. Two writes never follow each other, there is
     * always a cycle that reads or rests between them. RST may come right after an edge: then the WR that edge sent is
     * told off at the instants it could arrive.
     */
    private void driveWrite(BehaviorContext context) {
        outputs.drive(context, WRITE, NO_BYTES, WRITE_OFF_DELAY);
        if (isReset(context)) {
            outputs.drive(context, WRITE, NO_BYTES, OUTPUT_DELAY);
            outputs.drive(context, WRITE, NO_BYTES, WRITE_ON_DELAY);
        } else if (core.access().kind() == Rv32Access.Kind.WRITE) {
            outputs.drive(context, WRITE, bytesWritten(context), WRITE_ON_DELAY);
        }
    }

    /** What WR ends at in this cycle: a bit for each byte the access writes, none while RST is 1. */
    private Value bytesWritten(BehaviorContext context) {
        Rv32Access access = core.access();
        return access.kind() == Rv32Access.Kind.WRITE && !isReset(context)
                ? Value.of(RiscvCoreTypes.WRITE_WIDTH, access.mask()) : NO_BYTES;
    }

    private static boolean isReset(BehaviorContext context) {
        return GameBoyBusPins.bit(context, RESET) == 1;
    }

    /**
     * DI as the processor's bus answers it: a byte with any Z bit is not defined, and a conflict leaves none defined,
     * as one value does not say which of its bits conflict.
     */
    private static final class DataBus implements Rv32Bus {

        private Value data = Value.highImpedance(RiscvCoreTypes.WORD_WIDTH);

        @Override
        public long read(int address) {
            if (data.conflict()) {
                return Rv32Bus.answer(0, (1 << LANES) - 1);
            }
            int undefined = 0;
            for (int lane = 0; lane < LANES; lane++) {
                if ((data.highImpedanceMask() >>> lane * Byte.SIZE & LANE_BITS) != 0) {
                    undefined |= 1 << lane;
                }
            }
            return Rv32Bus.answer((int) data.bits(), undefined);
        }

        @Override
        public void write(int address, int value, int mask) {
            // the write is on the pins already: the memory takes it from there
        }
    }

    /** What the part keeps between events; the engine restores the pins and the queue itself. */
    record State(Rv32State core, Value previousClock, Rv32Access taken, int takenWord, boolean takenUndefined,
                 int cycle, int cycles, boolean counterChanged, boolean permissionChanged, long begun,
                 boolean beganAtLastEdge, Undefined undefined, EdgeOutputs.Snapshot outputs) implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return STATE_BYTES;
        }
    }

    @Override
    public BehaviorState saveState() {
        return new State(core.state(), edge.previousClock(), taken, takenWord, takenUndefined, cycle, cycles,
                counterChanged, permissionChanged, begun, beganAtLastEdge, undefined, outputs.save());
    }

    @Override
    public void restoreState(BehaviorState saved) {
        State state = (State) saved;
        core.restore(state.core());
        edge.restorePreviousClock(state.previousClock());
        taken = state.taken();
        takenWord = state.takenWord();
        takenUndefined = state.takenUndefined();
        cycle = state.cycle();
        cycles = state.cycles();
        counterChanged = state.counterChanged();
        permissionChanged = state.permissionChanged();
        begun = state.begun();
        beganAtLastEdge = state.beganAtLastEdge();
        undefined = state.undefined();
        outputs.restore(state.outputs());
        visibleState = null;
    }

    @Override
    public VisibleState visibleState() {
        VisibleState shown = visibleState;
        if (shown == null) {
            shown = new VisibleState.RiscvCoreState(core.state(),
                    new VisibleState.RiscvCoreState.LastClock(Optional.ofNullable(taken), takenWord, takenUndefined,
                            cycle, cycles, counterChanged, permissionChanged), undefined);
            visibleState = shown;
        }
        return shown;
    }

    /**
     * What is wrong with this part now, for the Problemas list: why it stopped, then the inputs that are not a 0 or a
     * 1. {@code componentId} is the part's id in the flat circuit.
     */
    @Override
    public List<RiscvCoreProblem> problems(String componentId) {
        Objects.requireNonNull(componentId, "componentId");
        List<RiscvCoreProblem> problems = new ArrayList<>();
        core.problem().ifPresent(problem -> problems.add(stoppedBy(componentId, problem)));
        addIf(problems, undefined.clock(), componentId, RiscvCoreProblem.Cause.UNDEFINED_CLOCK);
        addIf(problems, undefined.reset(), componentId, RiscvCoreProblem.Cause.UNDEFINED_RESET);
        addIf(problems, undefined.external(), componentId, RiscvCoreProblem.Cause.UNDEFINED_EXTERNAL);
        addIf(problems, undefined.timer(), componentId, RiscvCoreProblem.Cause.UNDEFINED_TIMER);
        addIf(problems, undefined.software(), componentId, RiscvCoreProblem.Cause.UNDEFINED_SOFTWARE);
        return problems;
    }

    private static void addIf(List<RiscvCoreProblem> problems, boolean wrong, String componentId,
                              RiscvCoreProblem.Cause cause) {
        if (wrong) {
            problems.add(RiscvCoreProblem.ofInput(componentId, cause));
        }
    }

    private static RiscvCoreProblem stoppedBy(String componentId, Rv32Problem problem) {
        return RiscvCoreProblem.stopped(componentId, RiscvCoreProblem.causeOf(problem), problem.address(),
                problem.value(), problem.cause());
    }
}
