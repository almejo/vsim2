package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.logic.CircuitGenerator;
import cl.almejo.vsim.core.logic.GateCost;
import cl.almejo.vsim.core.logic.GeneratorOptions;
import cl.almejo.vsim.core.logic.KarnaughLayout;
import cl.almejo.vsim.core.logic.Minimization;
import cl.almejo.vsim.core.logic.Minimizer;
import cl.almejo.vsim.core.logic.TruthTableSpec;
import cl.almejo.vsim.core.machine.MachineChecks;
import cl.almejo.vsim.core.machine.MachineFinding;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * «Convertir a circuito» (spec §1, hito 5; decisions 1–4 of hitos 5–7): what each step of the assistant shows and what
 * it builds. Headless and pure; every method may run off the EDT (the costs of a big machine take a while).
 * <p>
 * Limits: binary and Gray need the state bits plus the input bits the conditions read to fit a truth table
 * ({@value TruthTableSpec#MAXIMUM_INPUTS} variables) and their excitation plus output columns to be at most
 * {@value TruthTableSpec#MAXIMUM_OUTPUTS}; otherwise they are unavailable and say why. One flip-flop per state reads
 * its equations from the arrows and works for any machine within {@code MachineLimits}.
 * <p>
 * The practical limit, measured on 2026-11-27 with random machines at the edge (64 states and 4 inputs, 32 and 5,
 * 16 and 6: 10 variables; up to 16 columns): the plan, the three costs, the component and its check take about 2.5 s
 * at worst together (the costs about 0.7 s, the minimizer always finishing in time), so binary and Gray need no
 * limit of their own beyond the truth table's. One flip-flop per state with 64 states and 16 inputs is built in under
 * 1 s and checked on a sample in under 2 s. The assistant runs them off the EDT all the same.
 */
public final class MachineConversion {

    /** The start of every blocker key; the rest is the finding's kind ({@code nondeterministic}, {@code noStates}). */
    public static final String BLOCKED_PREFIX = "machine.convert.blocked.";
    /** Binary or Gray: more state bits plus input bits than a truth table has inputs. */
    public static final String TOO_MANY_VARIABLES = "machine.convert.unavailable.tooManyVariables";
    /** Binary or Gray: more excitation plus output columns than a truth table has outputs. */
    public static final String TOO_MANY_COLUMNS = "machine.convert.unavailable.tooManyColumns";

    /** The key of a gate cost line's inverter ({@link GateCost#key}): the clock's, for a rising-edge machine. */
    private static final String INVERTER_KEY = "not";

    private MachineConversion() {
    }

    /**
     * Why {@code machine} cannot be converted, as message keys ({@link #BLOCKED_PREFIX} + the kind of each error of
     * {@link MachineChecks}, once per kind, in the order the checks list them); empty when it can. Warnings (an
     * unreachable state, a state that stays for some input) never block: the circuit does the same.
     */
    public static List<String> blockers(StateMachine machine) {
        Objects.requireNonNull(machine, "machine");
        Set<String> keys = new LinkedHashSet<>();
        for (MachineFinding finding : MachineChecks.check(machine)) {
            if (!finding.isWarning()) {
                keys.add(BLOCKED_PREFIX + camelCase(finding.kind().name()));
            }
        }
        return List.copyOf(keys);
    }

    /** The codes of {@code machine}'s states in {@code encoding} (step 2). */
    public static StateCodes codes(StateMachine machine, StateEncoding encoding) {
        Objects.requireNonNull(machine, "machine");
        Objects.requireNonNull(encoding, "encoding");
        return StateCoding.codes(machine, encoding);
    }

    /** The transition table of {@code machine} coded with {@code codes}, with the excitation of {@code flipFlops}. */
    public static TransitionTable table(StateMachine machine, StateCodes codes, FlipFlopKind flipFlops) {
        Objects.requireNonNull(machine, "machine");
        Objects.requireNonNull(codes, "codes");
        Objects.requireNonNull(flipFlops, "flipFlops");
        return TransitionTables.table(machine, codes, flipFlops);
    }

    /**
     * Steps 2–4 for {@code options}: the codes, the table, and the minimization (binary, Gray) or the equations read
     * from the arrows (one flip-flop per state). {@code machine} must have no {@link #blockers}.
     */
    public static ConversionPlan plan(StateMachine machine, ConversionOptions options) {
        Objects.requireNonNull(options, "options");
        StateCodes codes = codes(machine, options.encoding());
        TransitionTable table = table(machine, codes, options.flipFlops());
        boolean mapFits = table.variableCount() >= KarnaughLayout.MINIMUM_INPUTS
                && table.variableCount() <= KarnaughLayout.MAXIMUM_SPLIT_INPUTS;
        if (options.encoding() == StateEncoding.ONE_HOT) {
            return new ConversionPlan(options, codes, table, Optional.empty(),
                    ArrowEquations.equations(machine, codes, table), mapFits, Optional.empty());
        }
        if (table.spec().isEmpty()) {
            String reason = table.variableCount() > TruthTableSpec.MAXIMUM_INPUTS ? TOO_MANY_VARIABLES
                    : TOO_MANY_COLUMNS;
            return new ConversionPlan(options, codes, table, Optional.empty(), List.of(), false, Optional.of(reason));
        }
        Minimization minimization = Minimizer.minimize(table.spec().get(), options.gates().form());
        return new ConversionPlan(options, codes, table, Optional.of(minimization), List.of(), mapFits,
                Optional.empty());
    }

    /**
     * What each state code costs with {@code flipFlops} and {@code gates} (the three cards of step 2): sum of products
     * with terms shared, as the assistant proposes; one flip-flop per state as written, in the same gates.
     */
    public static Map<StateEncoding, ConversionCost> costs(StateMachine machine, FlipFlopKind flipFlops,
                                                           GeneratorOptions.GateStyle gates) {
        Objects.requireNonNull(gates, "gates");
        GeneratorOptions generatorOptions = new GeneratorOptions(gates, Minimization.Form.SUM_OF_PRODUCTS, true);
        Map<StateEncoding, ConversionCost> costs = new EnumMap<>(StateEncoding.class);
        for (StateEncoding encoding : StateEncoding.values()) {
            ConversionPlan plan = plan(machine, new ConversionOptions(encoding, flipFlops, generatorOptions));
            costs.put(encoding, cost(machine, plan));
        }
        return costs;
    }

    /** What {@code plan} costs: its flip-flops and its gates, the clock's inverter included. */
    static ConversionCost cost(StateMachine machine, ConversionPlan plan) {
        int flipFlops = plan.codes().bitCount();
        if (!plan.available()) {
            return new ConversionCost(flipFlops, Optional.empty(), plan.unavailableReason());
        }
        GateCost logic = plan.minimization()
                .map(minimization -> CircuitGenerator.cost(minimization, plan.options().gates()))
                .orElseGet(() -> CircuitGenerator.costAsWritten(variables(plan.table()), plan.lines(), true,
                        plan.options().gates().gates()));
        GateCost gates = ConvertedCircuit.needsClockInverter(machine) ? withInverter(logic) : logic;
        return new ConversionCost(flipFlops, Optional.of(gates), Optional.empty());
    }

    /** The table's variables in column order: the state bits, then the input bits. */
    static List<String> variables(TransitionTable table) {
        List<String> names = new ArrayList<>(table.codes().bitNames());
        names.addAll(table.inputBitNames());
        return names;
    }

    /** {@code cost} with one more inverter, in the families' order. */
    private static GateCost withInverter(GateCost cost) {
        Map<String, Integer> counts = new LinkedHashMap<>(cost.gatesByType());
        counts.merge(INVERTER_KEY, 1, Integer::sum);
        Map<String, Integer> ordered = new LinkedHashMap<>();
        for (String family : GateCost.FAMILIES) {
            counts.entrySet().stream()
                    .filter(entry -> GateCost.familyOfKey(entry.getKey()).equals(family))
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> ordered.put(entry.getKey(), entry.getValue()));
        }
        return new GateCost(cost.gateCount() + 1, ordered);
    }

    /**
     * The user component {@code definitionId} called {@code name} that does what {@code machine} does with
     * {@code plan}'s options (step 5): exactly the machine's pins (order, bus grouping, positions and size), the
     * flip-flops of the plan's kind with «CLR y PRE» on ({@code RST} to every {@code CLR}; with one flip-flop per
     * state the initial state's keeps its complement), {@code CLK} to every clock (through an inverter when the
     * machine reacts to the rising edge), the gates of {@code CircuitGenerator}, all in a frame titled {@code name}.
     * It needs no other definition. {@code registry} must know the standard types.
     *
     * @throws IllegalArgumentException when the plan is not {@link ConversionPlan#available() available}
     */
    public static DefinitionBundle build(StateMachine machine, ConversionPlan plan, String definitionId, String name,
                                         ComponentTypeRegistry registry) {
        return build(machine, plan, definitionId, name, name, registry);
    }

    /**
     * {@link #build(StateMachine, ConversionPlan, String, String, ComponentTypeRegistry)} with the frame titled
     * {@code frameTitle}: the machine's name (decision 3 of hitos 5–7), which the machine itself does not know.
     */
    public static DefinitionBundle build(StateMachine machine, ConversionPlan plan, String definitionId, String name,
                                         String frameTitle, ComponentTypeRegistry registry) {
        Objects.requireNonNull(machine, "machine");
        Objects.requireNonNull(plan, "plan");
        Objects.requireNonNull(registry, "registry");
        return ConvertedCircuit.build(machine, plan, definitionId, name, frameTitle, registry);
    }

    /**
     * Whether {@code bundle}'s component does what {@code machine} does (step 5's check): simulated from a
     * {@code RST} pulse over every reachable state with every combination of the inputs its conditions read (the
     * others all 0 and all 1), outputs compared before and after the machine's own clock edge and after the clock
     * goes back, and a {@code RST} pulse from every other reachable state. Works for any component with the machine's
     * pins, run as a black box ({@code MachineBlackBox}); it only reads its arguments. A machine with more than
     * 16 384 state × input combinations is checked on a fixed sample ({@link ConversionCheck#exhaustive()} false).
     * {@code registry} must know the standard types.
     */
    public static ConversionCheck verify(StateMachine machine, DefinitionBundle bundle,
                                         ComponentTypeRegistry registry) {
        Objects.requireNonNull(machine, "machine");
        Objects.requireNonNull(bundle, "bundle");
        Objects.requireNonNull(registry, "registry");
        return ConversionVerifier.verify(machine, bundle, registry);
    }

    /** {@code NO_INITIAL_STATE} → {@code noInitialState}. */
    private static String camelCase(String constant) {
        StringBuilder text = new StringBuilder();
        boolean upper = false;
        for (char character : constant.toLowerCase(Locale.ROOT).toCharArray()) {
            if (character == '_') {
                upper = true;
            } else {
                text.append(upper ? Character.toUpperCase(character) : character);
                upper = false;
            }
        }
        return text.toString();
    }
}
