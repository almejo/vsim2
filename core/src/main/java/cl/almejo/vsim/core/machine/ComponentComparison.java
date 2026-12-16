package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionGraph;
import cl.almejo.vsim.core.library.DefinitionPin;
import cl.almejo.vsim.core.logic.Bit;
import cl.almejo.vsim.core.value.BitState;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * «Comparar con» of the test mode: a component of the circuit with the same pins as the machine, run beside it in
 * its own small simulation (as a machine's test runs on a copy of the machine alone). Per column it gets what the
 * machine gets, {@link MachineTestRun}'s way: the column's inputs and {@code RST}, then the outputs are read just
 * before the machine's clock edge, and then that edge happens (only the machine's own: a component on the other edge
 * shows its changes one column early). The component starts with {@code RST} up, so a circuit with an asynchronous
 * reset begins in the machine's
 * initial state, as the machine does.
 * <p>
 * {@link #prepare} flattens on the caller's thread (it reads the document); {@link #run} only reads the immutable
 * flat circuit and drives an engine of its own, so it may run on any thread, never the EDT: a student's circuit can
 * be slow, or never settle ({@link #EVENT_BUDGET}).
 */
public final class ComponentComparison {

    /** Time units given to a change to settle: far over any delay a circuit of this size has. */
    static final long SETTLE = 200;
    /** Events one run may take in all; past it the remaining columns read as «no value». */
    static final long EVENT_BUDGET = 2_000_000;

    /** Where a machine pin is on the compared component: the pin's name and the bit of it (0 for a one-bit pin). */
    private record PinBit(String pinName, int bit) {
    }

    /**
     * What the component gave: per column, per output pin id of the machine, 1 or 0 (an output pin without a value
     * in a column is absent: not driven, in conflict, or the run went over its budget). {@code overBudgetFrom} is the
     * first column the run had no time for, when it went over its {@link #EVENT_BUDGET} (a component that never
     * rests, like one with a clock inside): from there on no column has a value, and that is the reason.
     */
    public record Reading(List<Map<String, Boolean>> byColumn, OptionalInt overBudgetFrom) {

        public Reading {
            byColumn = byColumn.stream().map(Map::copyOf).toList();
            Objects.requireNonNull(overBudgetFrom, "overBudgetFrom");
        }

        /** A reading of a run that stayed within its budget. */
        public Reading(List<Map<String, Boolean>> byColumn) {
            this(byColumn, OptionalInt.empty());
        }

        public int columns() {
            return byColumn.size();
        }

        /** The value of the machine's output {@code pinId} on the component in {@code column}, when it had one. */
        public Optional<Boolean> value(int column, String pinId) {
            return column < byColumn.size() ? Optional.ofNullable(byColumn.get(column).get(pinId)) : Optional.empty();
        }

        /** Whether {@code column} has no value because the run went over its budget before it. */
        public boolean ranOutOfTime(int column) {
            return overBudgetFrom.isPresent() && column >= overBudgetFrom.getAsInt();
        }
    }

    private final StateMachine machine;
    private final MachineBlackBox box;

    private ComponentComparison(StateMachine machine, MachineBlackBox box) {
        this.machine = machine;
        this.box = box;
    }

    /**
     * Whether {@code candidate} has exactly the pins of {@code machine}'s component: the same names, directions and
     * widths, as the machine's box shows them (its bus grouping included).
     */
    public static boolean matches(StateMachine machine, ComponentDefinition candidate) {
        Objects.requireNonNull(candidate, "candidate");
        return pinKeys(MachineBody.of(machine.withUsedNamesAdded()).pinout())
                .equals(pinKeys(candidate.pinout()));
    }

    private static Set<String> pinKeys(List<DefinitionPin> pinout) {
        return pinout.stream().map(pin -> pin.spec().direction() + " " + pin.spec().name() + " "
                + pin.spec().width()).collect(Collectors.toSet());
    }

    /**
     * What a comparison with {@code compared} depends on in {@code document}: {@code compared} itself and every
     * definition it uses, nested ones included (a run flattens them all). An edit of any of them changes this list,
     * so it keys a cached run. A cycle (which flattening refuses anyway) gives {@code compared} alone.
     */
    public static List<ComponentDefinition> dependencies(CircuitDocument document, ComponentDefinition compared) {
        List<ComponentDefinition> dependencies = new ArrayList<>();
        dependencies.add(compared);
        try {
            dependencies.addAll(DefinitionGraph.knownClosure(compared.usedDefinitionIds(), document::definition));
        } catch (IllegalArgumentException cycle) {
            return List.of(compared);
        }
        return List.copyOf(dependencies);
    }

    /**
     * Gets {@code compared} ready to run beside {@code machine} as a {@link MachineBlackBox}, flattened with the
     * definitions of {@code document} it uses. Empty when {@code compared} does not have the machine's pins
     * ({@link #matches}).
     */
    public static Optional<ComponentComparison> prepare(ComponentTypeRegistry registry, CircuitDocument document,
                                                        StateMachine machine, ComponentDefinition compared) {
        StateMachine pinned = machine.withUsedNamesAdded();
        if (!matches(pinned, compared)) {
            return Optional.empty();
        }
        return Optional.of(new ComponentComparison(pinned, MachineBlackBox.of(registry, document, compared)));
    }

    /**
     * Runs {@code test} on the component: the machine's inputs and {@code RST} per column, outputs read before each
     * edge. Not on the EDT.
     */
    public Reading run(MachineTest test) {
        return run(test, EVENT_BUDGET);
    }

    /** {@link #run(MachineTest)} with {@code budget} events at most. */
    Reading run(MachineTest test, long budget) {
        Objects.requireNonNull(test, "test");
        MachineBlackBox.Run run = box.start();
        List<Map<String, Boolean>> readings = new ArrayList<>();
        boolean exceeded = run.engine().runWithEventBudget(budget, () -> runColumns(run, test, readings)).exceeded();
        OptionalInt overBudgetFrom = exceeded ? OptionalInt.of(readings.size()) : OptionalInt.empty();
        while (readings.size() < test.columns().size()) {
            readings.add(Map.of()); // the budget ran out: no value for the columns left
        }
        return new Reading(readings, overBudgetFrom);
    }

    /**
     * The clock rests at the level the machine's edge leaves until the next column's inputs are in, and only then
     * goes back to idle: a component on the other edge changes there, with the next column's inputs, before the
     * reading, so it runs one column ahead and shows.
     */
    private void runColumns(MachineBlackBox.Run run, MachineTest test, List<Map<String, Boolean>> readings) {
        long idle = StateMachine.EDGE_RISING.equals(machine.edge()) ? 0 : 1;
        run.engine().advance(SETTLE);
        drive(run, MachineLimits.CLOCK, idle);
        drive(run, MachineLimits.RESET, 1); // power-on: a circuit with an asynchronous reset starts in S0
        for (TestColumn column : test.columns()) {
            drive(run, MachineLimits.RESET, Bit.number(column.reset()));
            inputBits(column).forEach((pinName, bits) -> drive(run, pinName, bits));
            drive(run, MachineLimits.CLOCK, idle);
            readings.add(outputs(run));
            drive(run, MachineLimits.CLOCK, 1 - idle);
        }
    }

    private void drive(MachineBlackBox.Run run, String pinName, long bits) {
        if (run.hasInput(pinName)) {
            run.set(pinName, Value.of(run.width(pinName), bits));
            run.engine().advance(SETTLE);
        }
    }

    /** The column's inputs as the component's pins take them: by pin name, a bus pin's bits together. */
    private Map<String, Long> inputBits(TestColumn column) {
        Map<String, Long> bits = new LinkedHashMap<>();
        for (MachinePin pin : machine.inputs()) {
            PinBit place = placeOf(MachinePinEdits.Side.INPUT, machine, pin);
            bits.merge(place.pinName(), column.input(pin.id()) ? 1L << place.bit() : 0L, (before, bit) -> before | bit);
        }
        return bits;
    }

    private Map<String, Boolean> outputs(MachineBlackBox.Run run) {
        Map<String, Boolean> values = new LinkedHashMap<>();
        for (MachinePin pin : machine.outputs()) {
            PinBit place = placeOf(MachinePinEdits.Side.OUTPUT, machine, pin);
            Value value = run.value(place.pinName());
            BitState state = value.bit(place.bit());
            if (state == BitState.ONE) {
                values.put(pin.id(), true);
            } else if (state == BitState.ZERO) {
                values.put(pin.id(), false);
            }
        }
        return values;
    }

    /** Where {@code pin} is on the machine's box: its own pin, or a bit of the side's bus pin. */
    private static PinBit placeOf(MachinePinEdits.Side side, StateMachine machine, MachinePin pin) {
        if (!MachineBody.isBus(machine, side)) {
            return new PinBit(pin.name(), 0);
        }
        return new PinBit(MachineBody.busName(machine, side), machine.pins(side).indexOf(pin));
    }
}
