package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.DefinitionPin;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.logic.TableCircuits;
import cl.almejo.vsim.core.machine.MachineBody;
import cl.almejo.vsim.core.machine.MachineEvaluator;
import cl.almejo.vsim.core.machine.MachineLimits;
import cl.almejo.vsim.core.machine.MachinePinEdits;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.netlist.Netlist;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.simulation.CircuitFlattener;
import cl.almejo.vsim.core.simulation.SimulationEngine;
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
 * not tried there yet (outputs compared before the edge, where a Mealy output already shows, then one clock pulse and
 * the outputs of the new state compared with the same inputs), and when every combination of that state is tried it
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
    private final List<String> inputNames;
    private final SimulationEngine engine = new SimulationEngine();
    private final Map<String, String> pinSources = new HashMap<>();
    private final Map<String, String> outputNets = new HashMap<>();
    private final Map<String, List<Long>> combinationsToTry = new LinkedHashMap<>();
    private final Map<String, Map<String, Long>> ways = new HashMap<>();
    private long inputs;
    private String current;
    private long combinationsChecked;
    private Optional<ConversionCheck.Mismatch> mismatch = Optional.empty();

    private ConversionVerifier(StateMachine machine, boolean poweredOnOnly) {
        this.machine = machine;
        this.poweredOnOnly = poweredOnOnly;
        this.evaluator = MachineEvaluator.of(machine);
        this.inputNames = ConversionColumns.inputBits(machine).stream().map(ConversionColumns.PinBit::name).toList();
    }

    static ConversionCheck verify(StateMachine machine, DefinitionBundle bundle, ComponentTypeRegistry registry) {
        ConversionVerifier fromReset = new ConversionVerifier(machine, false);
        if (machine.initialStateId().isEmpty() || !fromReset.load(bundle, registry)) {
            return new ConversionCheck(false, 0, 0, false, Optional.empty(), false);
        }
        ConversionCheck check = fromReset.run();
        if (!check.passed()) {
            return check;
        }
        ConversionVerifier fromPowerOn = new ConversionVerifier(machine, true);
        fromPowerOn.load(bundle, registry);
        fromPowerOn.walkFromPowerOn();
        return new ConversionCheck(true, check.statesChecked(), check.combinations(), check.exhaustive(),
                fromPowerOn.mismatch, true);
    }

    /** Simulates {@code bundle}'s body; false when its pins are not the machine's. */
    private boolean load(DefinitionBundle bundle, ComponentTypeRegistry registry) {
        List<PinSpec> expected = MachineBody.of(machine).pinout().stream().map(DefinitionPin::spec).toList();
        List<DefinitionPin> pinout = bundle.root().pinout();
        if (!pinout.stream().map(DefinitionPin::spec).toList().equals(expected)) {
            return false;
        }
        CircuitDocument document = new CircuitDocument();
        bundle.dependencies().forEach(document::putDefinition);
        bundle.root().body().elements().forEach(document::add);
        ComponentTypeRegistry resolving = registry.extendedWith(SubcircuitTypes.resolverFor(document));
        Netlist netlist = new NetlistCompiler(resolving).compile(document);
        engine.update(new CircuitFlattener(resolving).flatten(document, netlist));
        for (DefinitionPin pin : pinout) {
            String source = pin.source().value();
            pinSources.put(pin.spec().name(), source);
            outputNets.put(pin.spec().name(), netlist.netForPin(new PinRef(new ElementId(source), 0))
                    .map(net -> net.id().value()).orElse("p:" + source + "#0"));
        }
        return true;
    }

    private ConversionCheck run() {
        String initial = machine.initialStateId().orElseThrow();
        Set<String> reachable = explore(initial);
        boolean exhaustive = combinationsToTry.values().stream().mapToLong(List::size).sum()
                == (long) reachable.size() << inputNames.size();
        TableCircuits.settle(engine);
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
        TableCircuits.settle(engine);
        current = initial;
        compare(initial, false);
        while (mismatch.isEmpty() && walkToUntried()) {
            step(combinationsToTry.get(current).removeFirst());
        }
    }

    /** The reachable states (initial first), the combinations to try in each and a way between neighbours. */
    private Set<String> explore(String initial) {
        List<Long> all = new ArrayList<>();
        for (long combination = 0; combination < 1L << inputNames.size(); combination++) {
            all.add(combination);
        }
        boolean sampled = (long) machine.states().size() << inputNames.size() > MAXIMUM_COMBINATIONS;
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
        long all = (1L << inputNames.size()) - 1;
        sample.add(0L);
        sample.add(all);
        for (int input = 0; input < inputNames.size(); input++) {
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

    /** Applies {@code combination}, compares the outputs, gives one clock pulse and compares them again. */
    private void step(long combination) {
        setInputs(combination);
        compare(current, false);
        if (mismatch.isPresent()) {
            return;
        }
        pulse(MachineLimits.CLOCK);
        current = evaluator.next(current, values(combination)).orElseThrow().nextStateId();
        compare(current, false);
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

    /** One pulse on {@code pin}: 1 then 0, each settled; the flip-flops' edge is one of the two. */
    private void pulse(String pin) {
        drive(pin, Value.ONE);
        drive(pin, Value.ZERO);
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
        engine.setInput(pinSources.get(pin), value);
        TableCircuits.settle(engine);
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
        return engine.netValue(outputNets.get(pin));
    }

    private Map<String, Boolean> values(long combination) {
        return ConversionColumns.values(inputNames, combination);
    }
}
