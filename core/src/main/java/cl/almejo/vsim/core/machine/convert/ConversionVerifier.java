package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.DefinitionPin;
import cl.almejo.vsim.core.logic.TableCircuits;
import cl.almejo.vsim.core.machine.MachineBlackBox;
import cl.almejo.vsim.core.machine.MachineBody;
import cl.almejo.vsim.core.machine.MachineEvaluator;
import cl.almejo.vsim.core.machine.MachineLimits;
import cl.almejo.vsim.core.machine.MachinePinEdits;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.value.BitState;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Checks a circuit against its machine as a black box (step 5's «✓ El circuito hace lo mismo que la máquina»): the
 * definition's body is simulated with its interface pins driven like the machine's, and its outputs are compared with
 * {@link MachineEvaluator}'s on every reachable state with every combination of the inputs the conditions read.
 * <p>
 * It starts with a {@code RST} pulse, then walks the machine: from the state it is in it tries an input combination
 * not tried there yet (outputs compared before the edge, where a Mealy output already shows, then the machine's own
 * clock edge and the outputs of the new state compared with the same inputs, and again after the clock goes back,
 * so a circuit on the other edge fails), and when every combination of that state is tried it
 * takes the shortest way to a state with combinations left. Then, from
 * every reachable state other than the initial one, a {@code RST} pulse must bring back the initial state's outputs.
 * When all that matches, the walk is done again from power-on, without {@code RST}, since the machine starts in its
 * initial state when switched on.
 * The circuit's state is never read: any circuit with the machine's pins can be checked (a student's own, for
 * «Comparar con»), and a wrong state shows as a wrong output on the way.
 * <p>
 * A machine with more than {@link #MAXIMUM_COMBINATIONS} state × input combinations is checked on a sample per state:
 * all inputs 0, all 1, each input alone and pseudo-random ones (a fixed seed), so the result is repeatable.
 */
final class ConversionVerifier {

    /**
     * Above this, a sample. Measured (2026-11-27): a 64-state machine with 4 inputs (1 024 combinations) is checked in
     * about 0.3 s, and the sample of one with 16 inputs (this many combinations, 64 flip-flops) in under 2 s.
     */
    static final int MAXIMUM_COMBINATIONS = 1 << 14;
    private static final long SAMPLE_SEED = 20261127L;

    private final StateMachine machine;
    /** The second walk: from power-on, without any {@code RST} (a mismatch says so). */
    private final boolean poweredOnOnly;
    private final MachineEvaluator evaluator;
    /** The inputs the conditions read: the high bits of a combination, the first name the most significant. */
    private final List<String> inputNames;
    /**
     * The inputs no condition reads, all driven by the lowest bit of a combination when there are any (each
     * combination of the others is tried with them all 0 and all 1): a circuit must not read them either.
     */
    private final List<String> unusedInputs;
    /** The circuit, run as a black box with the machine's pins. */
    private final MachineBlackBox.Run circuit;
    private final Map<String, List<Long>> combinationsToTry = new LinkedHashMap<>();
    private final Map<String, Map<String, Long>> ways = new HashMap<>();
    private long inputs;
    private String current;
    private long combinationsChecked;
    private Optional<ConversionCheck.Mismatch> mismatch = Optional.empty();

    private ConversionVerifier(StateMachine machine, boolean poweredOnOnly, MachineBlackBox.Run circuit) {
        this.machine = machine;
        this.poweredOnOnly = poweredOnOnly;
        this.circuit = circuit;
        this.evaluator = MachineEvaluator.of(machine);
        this.inputNames = ConversionColumns.inputBits(machine).stream().map(ConversionColumns.PinBit::name).toList();
        this.unusedInputs = machine.inputNames().stream().filter(name -> !inputNames.contains(name)).toList();
    }

    /** How many bits a combination has: one per read input, plus one for the unused ones when there are any. */
    private int bitCount() {
        return inputNames.size() + (unusedInputs.isEmpty() ? 0 : 1);
    }

    static ConversionCheck verify(StateMachine machine, DefinitionBundle bundle, ComponentTypeRegistry registry) {
        List<PinSpec> expected = MachineBody.of(machine).pinout().stream().map(DefinitionPin::spec).toList();
        if (machine.initialStateId().isEmpty()
                || !bundle.root().pinout().stream().map(DefinitionPin::spec).toList().equals(expected)) {
            return new ConversionCheck(false, 0, 0, false, Optional.empty(), false);
        }
        CircuitDocument definitions = new CircuitDocument();
        bundle.dependencies().forEach(definitions::putDefinition);
        MachineBlackBox box = MachineBlackBox.of(registry, definitions, bundle.root());
        ConversionVerifier fromReset = new ConversionVerifier(machine, false, box.start());
        ConversionCheck check = fromReset.run();
        if (!check.passed()) {
            return check;
        }
        ConversionVerifier fromPowerOn = new ConversionVerifier(machine, true, box.start());
        fromPowerOn.walkFromPowerOn();
        return new ConversionCheck(true, check.statesChecked(), check.combinations(), check.exhaustive(),
                fromPowerOn.mismatch, true);
    }

    private ConversionCheck run() {
        String initial = machine.initialStateId().orElseThrow();
        Set<String> reachable = explore(initial);
        boolean exhaustive = combinationsToTry.values().stream().mapToLong(List::size).sum()
                == (long) reachable.size() << bitCount();
        powerOn();
        reset(initial);
        current = initial;
        while (mismatch.isEmpty() && walkToUntried()) {
            List<Long> untried = combinationsToTry.get(current);
            step(untried.removeFirst());
            combinationsChecked++;
        }
        for (String state : reachable) {
            if (mismatch.isPresent() || state.equals(initial)) {
                continue;
            }
            walkTo(state);
            if (mismatch.isEmpty()) {
                reset(initial);
                current = initial;
            }
        }
        return new ConversionCheck(true, reachable.size(), combinationsChecked, exhaustive, mismatch, false);
    }

    /**
     * The walk again from power-on, without {@code RST}: a machine starts in its initial state when switched on, so
     * the circuit must too (its flip-flops start at 0).
     */
    private void walkFromPowerOn() {
        String initial = machine.initialStateId().orElseThrow();
        explore(initial);
        powerOn();
        current = initial;
        compare(initial, false);
        while (mismatch.isEmpty() && walkToUntried()) {
            step(combinationsToTry.get(current).removeFirst());
        }
    }

    /** The reachable states (initial first), the combinations to try in each and a way between neighbours. */
    private Set<String> explore(String initial) {
        List<Long> all = new ArrayList<>();
        for (long combination = 0; combination < 1L << bitCount(); combination++) {
            all.add(combination);
        }
        boolean sampled = (long) machine.states().size() << bitCount() > MAXIMUM_COMBINATIONS;
        Set<String> reachable = new LinkedHashSet<>();
        Queue<String> pending = new ArrayDeque<>(List.of(initial));
        reachable.add(initial);
        while (!pending.isEmpty()) {
            String state = pending.remove();
            List<Long> combinations = sampled ? sample(state) : all;
            combinationsToTry.put(state, new ArrayList<>(combinations));
            Map<String, Long> neighbours = new LinkedHashMap<>();
            for (long combination : combinations) {
                String next = evaluator.next(state, values(combination)).orElseThrow().nextStateId();
                neighbours.putIfAbsent(next, combination);
                if (reachable.add(next)) {
                    pending.add(next);
                }
            }
            ways.put(state, neighbours);
        }
        return reachable;
    }

    /** All inputs 0, all 1, each one alone, then pseudo-random combinations up to the state's share of the budget. */
    private List<Long> sample(String state) {
        Set<Long> sample = new LinkedHashSet<>();
        long all = (1L << bitCount()) - 1;
        sample.add(0L);
        sample.add(all);
        for (int input = 0; input < bitCount(); input++) {
            sample.add(1L << input);
        }
        Random random = new Random(SAMPLE_SEED + state.hashCode());
        int share = Math.max(sample.size(), MAXIMUM_COMBINATIONS / machine.states().size());
        while (sample.size() < share) {
            sample.add(random.nextLong() & all);
        }
        return List.copyOf(sample);
    }

    /** Walks to the nearest state with a combination left (staying where it is if it has one); false when none has. */
    private boolean walkToUntried() {
        if (!combinationsToTry.get(current).isEmpty()) {
            return true;
        }
        Optional<List<Long>> way = shortestWay(state -> !combinationsToTry.get(state).isEmpty());
        way.ifPresent(steps -> steps.forEach(this::stepWhileMatching));
        return way.isPresent() && mismatch.isEmpty();
    }

    private void walkTo(String target) {
        shortestWay(target::equals).ifPresent(steps -> steps.forEach(this::stepWhileMatching));
    }

    private void stepWhileMatching(long combination) {
        if (mismatch.isEmpty()) {
            step(combination);
        }
    }

    /** The input combinations of the shortest walk from the current state to one that {@code wanted} accepts. */
    private Optional<List<Long>> shortestWay(Predicate<String> wanted) {
        Map<String, String> cameFrom = new HashMap<>();
        Queue<String> pending = new ArrayDeque<>(List.of(current));
        cameFrom.put(current, current);
        while (!pending.isEmpty()) {
            String state = pending.remove();
            if (wanted.test(state) && !state.equals(current)) {
                return Optional.of(wayTo(state, cameFrom));
            }
            for (String next : ways.get(state).keySet()) {
                if (cameFrom.putIfAbsent(next, state) == null) {
                    pending.add(next);
                }
            }
        }
        return Optional.empty();
    }

    private List<Long> wayTo(String target, Map<String, String> cameFrom) {
        List<Long> steps = new ArrayList<>();
        for (String state = target; !state.equals(current); state = cameFrom.get(state)) {
            steps.addFirst(ways.get(cameFrom.get(state)).get(state));
        }
        return steps;
    }

    /**
     * Applies {@code combination} and compares the outputs; then the machine's clock edge, after which the outputs of
     * the new state must show, and the clock back to its idle level, which must change nothing: a circuit that
     * reacts to the other edge shows its old state between the two.
     */
    private void step(long combination) {
        setInputs(combination);
        compare(current, false);
        if (mismatch.isPresent()) {
            return;
        }
        drive(MachineLimits.CLOCK, Value.of(!idleClock()));
        current = evaluator.next(current, values(combination)).orElseThrow().nextStateId();
        compare(current, false);
        if (mismatch.isEmpty()) {
            drive(MachineLimits.CLOCK, Value.of(idleClock()));
            compare(current, false);
        }
    }

    /** The circuit settled after power-on, its clock at the idle level the machine's edge leaves. */
    private void powerOn() {
        TableCircuits.settle(circuit.engine());
        drive(MachineLimits.CLOCK, Value.of(idleClock()));
    }

    /** The clock's level between edges: 0 for a machine on the rising edge (0 → 1), 1 for one on the falling one. */
    private boolean idleClock() {
        return !StateMachine.EDGE_RISING.equals(machine.edge());
    }

    /** A {@code RST} pulse: the initial state's outputs while it is on and after. */
    private void reset(String initial) {
        drive(MachineLimits.RESET, Value.ONE);
        compare(initial, true);
        drive(MachineLimits.RESET, Value.ZERO);
        if (mismatch.isEmpty()) {
            compare(initial, true);
        }
    }

    private void setInputs(long combination) {
        inputs = combination;
        Map<String, Boolean> values = values(combination);
        if (MachineBody.isBus(machine, MachinePinEdits.Side.INPUT)) {
            List<String> names = machine.inputNames();
            long bits = 0;
            for (int bit = 0; bit < names.size(); bit++) {
                bits |= values.getOrDefault(names.get(bit), false) ? 1L << bit : 0;
            }
            if (!names.isEmpty()) {
                drive(MachineBody.busName(machine, MachinePinEdits.Side.INPUT), Value.of(names.size(), bits));
            }
            return;
        }
        for (String name : machine.inputNames()) {
            drive(name, Value.of(values.getOrDefault(name, false)));
        }
    }

    private void drive(String pin, Value value) {
        circuit.set(pin, value);
        TableCircuits.settle(circuit.engine());
    }

    /** Compares every output in {@code state} with the current inputs; records the first difference. */
    private void compare(String state, boolean afterReset) {
        Map<String, Boolean> values = values(inputs);
        Map<String, Boolean> expected = evaluator.outputs(state, values);
        for (ConversionColumns.PinBit bit : ConversionColumns.outputBits(machine)) {
            boolean wanted = expected.getOrDefault(bit.name(), false);
            Value actual = actual(bit);
            boolean matches = actual.isFullyDefined()
                    && actual.bit(bit.bit()) == (wanted ? BitState.ONE : BitState.ZERO);
            if (!matches) {
                mismatch = Optional.of(new ConversionCheck.Mismatch(state, values, bit.name(), wanted, actual,
                        afterReset, poweredOnOnly));
                return;
            }
        }
    }

    private Value actual(ConversionColumns.PinBit bit) {
        String pin = MachineBody.isBus(machine, MachinePinEdits.Side.OUTPUT)
                ? MachineBody.busName(machine, MachinePinEdits.Side.OUTPUT) : bit.name();
        return circuit.value(pin);
    }

    /** Every input's value in {@code combination}, the read ones in pin order, then the unused ones. */
    private Map<String, Boolean> values(long combination) {
        if (unusedInputs.isEmpty()) {
            return ConversionColumns.values(inputNames, combination);
        }
        Map<String, Boolean> values = ConversionColumns.values(inputNames, combination >> 1);
        unusedInputs.forEach(name -> values.put(name, (combination & 1) == 1));
        return values;
    }
}
