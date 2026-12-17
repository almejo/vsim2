package cl.almejo.vsim.core.machine.infer;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.FlipFlopType;
import cl.almejo.vsim.core.component.standard.SequentialTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.logic.ExpressionParser;
import cl.almejo.vsim.core.logic.TruthTableSpec;
import cl.almejo.vsim.core.machine.MachineLimits;
import cl.almejo.vsim.core.machine.StateMachineTypes;
import cl.almejo.vsim.core.machine.infer.InferenceObstacle.Kind;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.simulation.CircuitFlattener;
import cl.almejo.vsim.core.simulation.FlatCircuit;
import cl.almejo.vsim.core.simulation.FlatComponent;
import cl.almejo.vsim.core.simulation.FlatNet;
import cl.almejo.vsim.core.simulation.FlatPinRef;
import cl.almejo.vsim.core.simulation.InstancePath;
import cl.almejo.vsim.core.truthtable.TruthTableScope;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntFunction;

/**
 * The selection as the inference sees it (spec §1, «¿Qué máquina es?»): its flip-flops in code order, the one clock
 * they share, its inputs (switches, buttons, input pins, wires entering) and outputs (LEDs, output pins, wires
 * leaving) with their default names, and what stops reading it as a machine. Built on a copy
 * ({@link SelectionCopy}) compiled and flattened once, so flip-flops inside a user component count too; the user's
 * document is only read. Call it on the document's thread.
 */
final class InferenceCircuit {

    /** At most 64 states, the most a machine has ({@link MachineLimits#MAXIMUM_STATES}). */
    static final int MAXIMUM_FLIP_FLOPS = 6;
    /** A condition is minimized over the inputs: as many as a truth table the minimizer takes. */
    static final int MAXIMUM_INPUTS = TruthTableSpec.MAXIMUM_INPUTS;

    private static final Set<String> INPUT_TYPES = Set.of(StandardComponentTypes.SWITCH,
            StandardComponentTypes.PUSH_BUTTON, InterfacePins.INPUT_PIN);
    private static final Set<String> OUTPUT_TYPES = Set.of(StandardComponentTypes.LED, InterfacePins.OUTPUT_PIN);
    /** What may drive the flip-flops' clock: anything else is a clock made by gates. */
    private static final Set<String> CLOCK_SOURCES = Set.of(StandardComponentTypes.CLOCK,
            StandardComponentTypes.SWITCH, StandardComponentTypes.PUSH_BUTTON, InterfacePins.INPUT_PIN);
    /** What may drive an asynchronous pin: an input (then it is the machine's RST) or a constant tying it off. */
    private static final Set<String> RESET_SOURCES = Set.of(StandardComponentTypes.SWITCH,
            StandardComponentTypes.PUSH_BUTTON, InterfacePins.INPUT_PIN, StandardComponentTypes.CONSTANT);
    /**
     * Parts with a state of their own that the walk cannot set (a machine part is checked apart); the game pad is one:
     * the buttons held by hand are not inputs the walk can drive.
     */
    private static final Set<String> STATEFUL_TYPES = Set.of(StandardComponentTypes.REGISTER,
            StandardComponentTypes.COUNTER, StandardComponentTypes.RAM, StandardComponentTypes.GAME_PAD);
    private static final Set<String> CLOCK_PINS = Set.of(SequentialTypes.CLOCK_PIN);
    /** A flip-flop's asynchronous pins, its RST when an input drives them. */
    private static final Set<String> ASYNCHRONOUS_PINS = Set.of(SequentialTypes.CLEAR_PIN, SequentialTypes.PRESET_PIN);
    /** Top to bottom, then left to right: the order of the truth table's columns and of a component's pins. */
    private static final Comparator<GridPoint> TOP_TO_BOTTOM = Comparator.comparingInt(GridPoint::y)
            .thenComparingInt(GridPoint::x);
    private static final String INPUT_PREFIX = "x";
    private static final String OUTPUT_PREFIX = "Z";
    private static final String STATE_BIT_PREFIX = "Q";

    /** A flip-flop, in code order, with its kind and the name its bit has. */
    record StateBit(FlatComponent flipFlop, FlipFlopType kind, String name) {

        int pin(String pinName) {
            return flipFlop.type().pinIndexOf(pinName).orElseThrow();
        }

        OptionalInt optionalPin(String pinName) {
            return flipFlop.type().pinIndexOf(pinName);
        }
    }

    /** An input or output part and its default name. */
    record Signal(FlatComponent component, String name) {

        int width() {
            return component.type().pin(0).width();
        }
    }

    private final CircuitDocument copy;
    private final ComponentTypeRegistry registry;
    private final FlatCircuit flat;
    private final Map<FlatPinRef, String> netOfPin = new HashMap<>();
    private final Map<String, FlatNet> netsById = new HashMap<>();
    private final Map<String, FlatComponent> componentsById = new HashMap<>();
    private final List<StateBit> stateBits;
    private final Set<String> resetSources = new LinkedHashSet<>();
    private final List<InferenceObstacle> obstacles = new ArrayList<>();
    private Optional<String> clockNet = Optional.empty();
    /** The net the clock input is on: {@link #clockNet}, or the one before the clock's NOT. */
    private Optional<String> clockSourceNet = Optional.empty();
    private List<Signal> inputs = List.of();
    private List<Signal> outputs = List.of();

    private InferenceCircuit(CircuitDocument copy, ComponentTypeRegistry registry) {
        this.copy = copy;
        this.registry = registry.extendedWith(SubcircuitTypes.resolverFor(copy));
        this.flat = TruthTableScope.withoutTimeDiagrams(new CircuitFlattener(this.registry)
                .flatten(copy, new NetlistCompiler(this.registry).compile(copy)));
        for (FlatNet net : flat.nets()) {
            netsById.put(net.id(), net);
            net.pins().forEach(pin -> netOfPin.put(pin, net.id()));
        }
        flat.components().forEach(component -> componentsById.put(component.id(), component));
        this.stateBits = stateBitsInCodeOrder();
    }

    /** The circuit of {@code selection} in {@code document} (empty: the whole circuit), checked. */
    static InferenceCircuit of(CircuitDocument document, Set<ElementId> selection, ComponentTypeRegistry registry) {
        InferenceCircuit circuit = new InferenceCircuit(SelectionCopy.of(document, selection, registry), registry);
        circuit.check();
        return circuit;
    }

    List<InferenceObstacle> obstacles() {
        return List.copyOf(obstacles);
    }

    List<StateBit> stateBits() {
        return stateBits;
    }

    List<Signal> inputs() {
        return inputs;
    }

    List<Signal> outputs() {
        return outputs;
    }

    FlatCircuit flat() {
        return flat;
    }

    CircuitDocument copy() {
        return copy;
    }

    /** The types of the copy's parts, its user components included. */
    ComponentTypeRegistry registry() {
        return registry;
    }

    /** The net pin {@code pinIndex} of {@code component} is on. */
    Optional<String> netOf(FlatComponent component, int pinIndex) {
        return Optional.ofNullable(netOfPin.get(new FlatPinRef(component.id(), pinIndex)));
    }

    private void check() {
        if (stateBits.isEmpty()) {
            obstacles.add(InferenceObstacle.of(Kind.NO_FLIP_FLOP));
        } else if (stateBits.size() > MAXIMUM_FLIP_FLOPS) {
            obstacles.add(InferenceObstacle.of(Kind.TOO_MANY_FLIP_FLOPS, stateBits.size(), MAXIMUM_FLIP_FLOPS));
        }
        boolean unsupported = checkUnsupportedParts();
        if (!stateBits.isEmpty()) {
            checkClock();
            checkAsynchronousPins();
        }
        findSignals();
        checkSignals();
        if (!unsupported && CutCircuit.of(this).hasLoop()) {
            obstacles.add(InferenceObstacle.of(Kind.LOOP_WITHOUT_FLIP_FLOP));
        }
    }

    private boolean checkUnsupportedParts() {
        Set<String> typeIds = new TreeSet<>();
        for (FlatComponent component : flat.components()) {
            ComponentType type = component.type();
            if (STATEFUL_TYPES.contains(type.id()) || StateMachineTypes.machineOf(type).isPresent()) {
                typeIds.add(type.id());
            }
        }
        typeIds.forEach(typeId -> obstacles.add(InferenceObstacle.of(Kind.UNSUPPORTED_PART, typeId)));
        return !typeIds.isEmpty();
    }

    private void checkClock() {
        Set<String> nets = new LinkedHashSet<>();
        for (StateBit bit : stateBits) {
            Optional<String> net = netOf(bit.flipFlop(), bit.pin(SequentialTypes.CLOCK_PIN));
            if (net.isEmpty() || drivers(net.get()).isEmpty()) {
                obstacles.add(InferenceObstacle.of(Kind.NO_CLOCK));
                return;
            }
            nets.add(net.get());
        }
        if (nets.size() > 1) {
            obstacles.add(InferenceObstacle.of(Kind.SEVERAL_CLOCKS));
            return;
        }
        clockNet = Optional.of(nets.iterator().next());
        Optional<FlatComponent> inverter = clockInverter(clockNet.get());
        String ignored = inverter.map(FlatComponent::id).orElse("");
        clockSourceNet = inverter.flatMap(part -> netOf(part, 0)).or(() -> clockNet);
        boolean gated = drivers(clockSourceNet.get()).stream()
                .anyMatch(pin -> !CLOCK_SOURCES.contains(typeIdOf(pin)));
        Set<String> clockNets = new LinkedHashSet<>(nets);
        clockNets.add(clockSourceNet.get());
        flat.components().stream()
                .filter(component -> component.type().id().equals(StandardComponentTypes.CLOCK))
                .forEach(clock -> netOf(clock, 0).ifPresent(clockNets::add));
        if (gated || clockNets.stream().anyMatch(net -> isReadByLogic(net, CLOCK_PINS, ignored))) {
            obstacles.add(InferenceObstacle.of(Kind.CLOCK_THROUGH_LOGIC));
        }
    }

    /**
     * The one NOT between the clock and the flip-flops, when that is all there is (how VSim converts a machine on the
     * rising edge, its flip-flops reacting to the falling one): the machine is then read as a rising-edge one.
     */
    private Optional<FlatComponent> clockInverter(String netId) {
        List<FlatPinRef> drivers = drivers(netId);
        if (drivers.size() != 1) {
            return Optional.empty();
        }
        FlatComponent driver = componentsById.get(drivers.getFirst().componentId());
        boolean inverts = driver.type().id().equals(StandardComponentTypes.BUFFER)
                && Boolean.TRUE.equals(driver.parameters().get(StandardComponentTypes.NEGATE));
        Optional<String> input = inverts ? netOf(driver, 0) : Optional.empty();
        boolean fromSource = input.isPresent() && !drivers(input.get()).isEmpty()
                && drivers(input.get()).stream().allMatch(pin -> CLOCK_SOURCES.contains(typeIdOf(pin)));
        return fromSource ? Optional.of(driver) : Optional.empty();
    }

    /** Whether the flip-flops' clock comes through one NOT ({@link #clockInverter}): a rising-edge machine. */
    boolean risingEdge() {
        return clockSourceNet.isPresent() && !clockSourceNet.equals(clockNet);
    }

    private boolean isReadByLogic(String netId, Set<String> allowed) {
        return isReadByLogic(netId, allowed, "");
    }

    /**
     * Whether a part that drives something reads {@code netId}, other than at a flip-flop's {@code allowed} pins and
     * other than part {@code ignoredId}.
     */
    private boolean isReadByLogic(String netId, Set<String> allowed, String ignoredId) {
        for (FlatPinRef pin : netsById.get(netId).pins()) {
            FlatComponent component = componentsById.get(pin.componentId());
            PinSpec spec = component.type().pin(pin.pinIndex());
            boolean allowedPin = FlipFlopType.of(component.type().id()).isPresent() && allowed.contains(spec.name());
            if (spec.isInput() && !allowedPin && !component.id().equals(ignoredId) && drivesSomething(component)) {
                return true;
            }
        }
        return false;
    }

    private static boolean drivesSomething(FlatComponent component) {
        return component.type().pins().stream().anyMatch(PinSpec::isDriver);
    }

    /**
     * An asynchronous pin (CLR or PRE, {@link #ASYNCHRONOUS_PINS}) driven by logic is refused; one driven by an input
     * makes that input the machine's RST, not one of its inputs. The machine's RST goes to its first state, the
     * all-zero code, so it is read only when every flip-flop is cleared by an input and none is preset by one
     * ({@link Kind#RESET_NOT_TO_FIRST_STATE}).
     */
    private void checkAsynchronousPins() {
        List<StateBit> notCleared = new ArrayList<>();
        Optional<StateBit> preset = Optional.empty();
        boolean someCleared = false;
        for (StateBit bit : stateBits) {
            boolean fromLogic = false;
            for (int pinIndex : asynchronousPins(bit)) {
                Optional<String> net = netOf(bit.flipFlop(), pinIndex);
                if (canBeReset(net)) {
                    recordResetSources(net);
                } else {
                    fromLogic = true;
                }
            }
            if (fromLogic) {
                obstacles.add(InferenceObstacle.of(Kind.ASYNC_PIN_FROM_LOGIC, bit.name()));
            }
            if (preset.isEmpty() && isDrivenByInput(bit, SequentialTypes.PRESET_PIN)) {
                preset = Optional.of(bit);
            }
            if (isDrivenByInput(bit, SequentialTypes.CLEAR_PIN)) {
                someCleared = true;
            } else {
                notCleared.add(bit);
            }
        }
        if (preset.isPresent()) {
            obstacles.add(InferenceObstacle.of(Kind.RESET_NOT_TO_FIRST_STATE, preset.get().name()));
        } else if (someCleared && !notCleared.isEmpty()) {
            obstacles.add(InferenceObstacle.of(Kind.RESET_NOT_TO_FIRST_STATE, notCleared.getFirst().name()));
        }
        checkResetReadByLogic();
    }

    /**
     * A reset input that also enters the gates or a flip-flop's data pin is refused ({@link Kind#RESET_ALSO_LOGIC}):
     * the walk takes it out of the inputs, so the logic would be read with whatever value it has now.
     */
    private void checkResetReadByLogic() {
        for (StateBit bit : stateBits) {
            for (int pinIndex : asynchronousPins(bit)) {
                Optional<String> net = netOf(bit.flipFlop(), pinIndex);
                if (net.isPresent() && isDrivenByResetInput(net.get())
                        && isReadByLogic(net.get(), ASYNCHRONOUS_PINS)) {
                    obstacles.add(InferenceObstacle.of(Kind.RESET_ALSO_LOGIC, bit.name()));
                    return;
                }
            }
        }
    }

    /** The indexes of {@code bit}'s flip-flop's CLR and PRE pins (none without «CLR y PRE»). */
    private static List<Integer> asynchronousPins(StateBit bit) {
        ComponentType type = bit.flipFlop().type();
        List<Integer> pins = new ArrayList<>();
        for (int pinIndex = 0; pinIndex < type.pinCount(); pinIndex++) {
            if (ASYNCHRONOUS_PINS.contains(type.pin(pinIndex).name())) {
                pins.add(pinIndex);
            }
        }
        return pins;
    }

    private boolean isDrivenByResetInput(String netId) {
        return drivers(netId).stream().anyMatch(pin -> resetSources.contains(pin.componentId())
                && !StandardComponentTypes.CONSTANT.equals(typeIdOf(pin)));
    }

    /** Whether the pin {@code pinName} of {@code bit}'s flip-flop is driven by a switch, a button or an input pin. */
    private boolean isDrivenByInput(StateBit bit, String pinName) {
        ComponentType type = bit.flipFlop().type();
        for (int pinIndex = 0; pinIndex < type.pinCount(); pinIndex++) {
            if (type.pin(pinIndex).name().equals(pinName)) {
                Optional<String> net = netOf(bit.flipFlop(), pinIndex);
                return net.isPresent() && drivers(net.get()).stream()
                        .anyMatch(pin -> !StandardComponentTypes.CONSTANT.equals(typeIdOf(pin)));
            }
        }
        return false;
    }

    /** Whether the net, when there is one, is driven only by top-level switches, buttons, input pins or constants. */
    private boolean canBeReset(Optional<String> net) {
        return net.isEmpty() || drivers(net.get()).stream().noneMatch(pin -> InstancePath.isNested(pin.componentId())
                || !RESET_SOURCES.contains(typeIdOf(pin)));
    }

    /** The parts that drive the net, when there is one, are the machine's reset: not inputs of the machine. */
    private void recordResetSources(Optional<String> net) {
        net.ifPresent(netId -> drivers(netId).forEach(pin -> resetSources.add(pin.componentId())));
    }

    private void findSignals() {
        List<FlatComponent> inputParts = topLevelOfTypes(INPUT_TYPES).stream()
                .filter(component -> !resetSources.contains(component.id()) && !isOnClock(component))
                .toList();
        List<FlatComponent> outputParts = topLevelOfTypes(OUTPUT_TYPES).stream()
                .filter(component -> !isOnClock(component))
                .toList();
        List<String> inputLabels = inputParts.stream().map(this::labelOf).toList();
        List<String> outputLabels = outputParts.stream().map(this::labelOf).toList();
        Set<String> taken = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        List<String> inputNames = claimLabels(inputLabels, taken);
        List<String> outputNames = claimLabels(outputLabels, taken);
        inputs = signals(inputParts, fillBlanks(inputNames, taken, number -> INPUT_PREFIX + number));
        outputs = signals(outputParts, fillBlanks(outputNames, taken, number -> OUTPUT_PREFIX + number));
    }

    private void checkSignals() {
        if (outputs.isEmpty()) {
            obstacles.add(InferenceObstacle.of(Kind.NO_OUTPUTS));
        }
        if (inputs.size() > MAXIMUM_INPUTS) {
            obstacles.add(InferenceObstacle.of(Kind.TOO_MANY_INPUTS, inputs.size(), MAXIMUM_INPUTS));
        }
        if (outputs.size() > MachineLimits.MAXIMUM_OUTPUTS) {
            obstacles.add(InferenceObstacle.of(Kind.TOO_MANY_OUTPUTS, outputs.size(), MachineLimits.MAXIMUM_OUTPUTS));
        }
        List<Signal> all = new ArrayList<>(inputs);
        all.addAll(outputs);
        all.stream().filter(signal -> signal.width() > 1)
                .forEach(signal -> obstacles.add(InferenceObstacle.of(Kind.WIDE_PIN, signal.name(), signal.width())));
    }

    private boolean isOnClock(FlatComponent component) {
        Optional<String> net = netOf(component, 0);
        return net.isPresent() && (net.equals(clockNet) || net.equals(clockSourceNet));
    }

    private List<FlatComponent> topLevelOfTypes(Set<String> typeIds) {
        return flat.components().stream()
                .filter(component -> !InstancePath.isNested(component.id()))
                .filter(component -> typeIds.contains(component.type().id()))
                .sorted(Comparator.comparing(this::positionOf, TOP_TO_BOTTOM))
                .toList();
    }

    /** Each label that can be a pin name and is not taken yet (ignoring case), else blank. */
    private static List<String> claimLabels(List<String> labels, Set<String> taken) {
        List<String> names = new ArrayList<>();
        for (String label : labels) {
            boolean usable = ExpressionParser.isName(label) && !MachineLimits.isReserved(label)
                    && !taken.contains(label);
            if (usable) {
                taken.add(label);
            }
            names.add(usable ? label : "");
        }
        return names;
    }

    /** The blank {@code names} replaced by {@code fallback(0)}, {@code fallback(1)}, … skipping taken names. */
    private static List<String> fillBlanks(List<String> names, Set<String> taken, IntFunction<String> fallback) {
        List<String> filled = new ArrayList<>();
        int number = 0;
        for (String name : names) {
            String chosen = name;
            while (chosen.isEmpty()) {
                String candidate = fallback.apply(number++);
                if (taken.add(candidate)) {
                    chosen = candidate;
                }
            }
            filled.add(chosen);
        }
        return filled;
    }

    private static List<Signal> signals(List<FlatComponent> components, List<String> names) {
        List<Signal> signals = new ArrayList<>();
        for (int index = 0; index < components.size(); index++) {
            signals.add(new Signal(components.get(index), names.get(index)));
        }
        return signals;
    }

    /** The flip-flops, top to bottom then left to right (those inside a user component where it stands). */
    private List<StateBit> stateBitsInCodeOrder() {
        List<FlatComponent> flipFlops = flat.components().stream()
                .filter(component -> FlipFlopType.of(component.type().id()).isPresent())
                .sorted(Comparator.comparing(this::positionOf, TOP_TO_BOTTOM)
                        .thenComparing(FlatComponent::id))
                .toList();
        List<StateBit> bits = new ArrayList<>();
        for (int index = 0; index < flipFlops.size(); index++) {
            FlatComponent flipFlop = flipFlops.get(index);
            String label = labelOf(flipFlop);
            String name = label.isEmpty() ? STATE_BIT_PREFIX + (flipFlops.size() - 1 - index) : label;
            bits.add(new StateBit(flipFlop, FlipFlopType.of(flipFlop.type().id()).orElseThrow(), name));
        }
        return bits;
    }

    /** Where the part stands in the copy; a part inside a user component stands where its outermost instance does. */
    private GridPoint positionOf(FlatComponent component) {
        return copy.component(new ElementId(InstancePath.topLevel(component.id())))
                .map(Component::position)
                .orElse(GridPoint.ORIGIN);
    }

    /** The label of a part of the copy's top level; blank for a part inside a user component. */
    private String labelOf(FlatComponent component) {
        if (InstancePath.isNested(component.id())) {
            return "";
        }
        return copy.component(new ElementId(component.id())).map(part -> part.label().strip()).orElse("");
    }

    private List<FlatPinRef> drivers(String netId) {
        return netsById.get(netId).pins().stream()
                .filter(pin -> componentsById.get(pin.componentId()).type().pin(pin.pinIndex()).isDriver())
                .toList();
    }

    private String typeIdOf(FlatPinRef pin) {
        return componentsById.get(pin.componentId()).type().id();
    }
}
