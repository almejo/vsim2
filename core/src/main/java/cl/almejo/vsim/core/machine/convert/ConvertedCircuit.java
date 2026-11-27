package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Frame;
import cl.almejo.vsim.core.document.FrameTint;
import cl.almejo.vsim.core.document.LabelOffset;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.logic.CircuitGenerator;
import cl.almejo.vsim.core.machine.MachineBody;
import cl.almejo.vsim.core.machine.MachineLimits;
import cl.almejo.vsim.core.machine.MachinePinEdits;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Builds the user component of a converted machine (step 5, decision 3 of hitos 5–7): exactly the machine's pins
 * ({@link MachineBody}'s pinout, ids and size, so it can take the machine's place), the flip-flops in a column, the
 * gates of {@link CircuitGenerator} beside them, everything in one frame.
 * <p>
 * Left to right: the interface input pins ({@code RST} and {@code CLK} on top, the inputs below, a bus through a
 * «Separador de bus»), the tracks that bring the next state back, the {@code CLK} and {@code RST} trunks, the
 * flip-flops (each labelled with its state bit, {@code CLR}/{@code PRE} on), a channel to the gates, the gates, the
 * tracks that take the next state down, and the output pins (a bus through a «Unión de bus»). The next state goes
 * round underneath on its own lane. {@code RST} goes to every flip-flop's {@code CLR}, except the initial state's
 * {@code PRE} with one flip-flop per state; the clock goes through an inverter for a machine of the rising edge, since
 * every flip-flop reacts to the falling one.
 * <p>
 * A point where a wire ends joins every wire over it, so every corner is placed where no other net's wire passes:
 * each net has its own rows and columns, and crossings are only interiors.
 */
final class ConvertedCircuit {

    /**
     * The flip-flops' boolean parameter «CLR y PRE» (task T2 of hitos 5–7): asynchronous, active-high clear and preset
     * pins. The converted circuit turns it on in every flip-flop and wires RST to them.
     */
    static final String CLEAR_AND_PRESET = "clearAndPreset";

    /** The names T2 may give the clear and preset pins (looked up ignoring case). */
    private static final Set<String> CLEAR_PINS = Set.of("clr", "clear");
    private static final Set<String> PRESET_PINS = Set.of("pre", "preset");
    private static final String CLOCK_PIN = "clock";
    private static final String OUTPUT_PIN = "q";

    /** The interface pins are 2 x 2, one every 4 rows so a label above each fits. */
    private static final int PIN_SIZE = 2;
    private static final int PIN_PITCH = 4;
    private static final int RESET_ROW = 2;
    private static final int CLOCK_ROW = RESET_ROW + PIN_PITCH;
    /** The flip-flops' column starts here, under the clock pin and its label. */
    private static final int FLIP_FLOPS_TOP = CLOCK_ROW + 3;
    /** Room right of the trunks for a flip-flop's label, written left of its top-left corner. */
    private static final int LABEL_ROOM = 4;
    private static final LabelOffset FLIP_FLOP_LABEL = new LabelOffset(-2, -1);
    /** Rows above a flip-flop kept for its label. */
    private static final int LABEL_ROWS = 2;
    /** Free grid units around a group of parts (between the gates' frame and a channel, under everything). */
    private static final int GAP = 2;
    /** How many rows the gates or the bus joiner may move down to untangle a channel. */
    private static final int MAXIMUM_SHIFT = 40;
    private static final int FRAME_MARGIN = 2;
    private static final int FRAME_TITLE_BAR = 2;
    private static final int LABEL_HEIGHT = 2;

    private final StateMachine machine;
    private final ConversionPlan plan;
    private final ComponentTypeRegistry registry;
    private final MachineBody pins;
    private final List<Component> parts = new ArrayList<>();
    private final List<Wire> wires = new ArrayList<>();
    private int nextId;

    private ConvertedCircuit(StateMachine machine, ConversionPlan plan, ComponentTypeRegistry registry) {
        this.machine = machine;
        this.plan = plan;
        this.registry = registry;
        this.pins = MachineBody.of(machine);
    }

    /** Whether the clock goes through an inverter: every flip-flop reacts to the falling edge, the machine rises. */
    static boolean needsClockInverter(StateMachine machine) {
        return StateMachine.EDGE_RISING.equals(machine.edge());
    }

    static DefinitionBundle build(StateMachine machine, ConversionPlan plan, String definitionId, String name,
                                  String frameTitle, ComponentTypeRegistry registry) {
        if (!plan.available()) {
            throw new IllegalArgumentException("these options cannot be built: " + plan.unavailableReason().get());
        }
        ConvertedCircuit circuit = new ConvertedCircuit(machine, plan, registry);
        LogicBlock logic = circuit.assemble(circuit.logic());
        Frame frame = circuit.frame(logic, frameTitle);
        CircuitFragment body = new CircuitFragment(circuit.parts, circuit.wires, logic.elements().labels(), List.of(),
                List.of(frame));
        return new DefinitionBundle(new ComponentDefinition(definitionId, name, "", circuit.pins.size(),
                circuit.pins.pinout(), body), List.of());
    }

    // --- the gates ---

    /**
     * The gates' circuit without its pins and frame ({@code elements}), where each column's pin was ({@code inputs},
     * {@code outputs}, by column), its frame's box and the input points a gate or wire takes.
     */
    private record LogicBlock(CircuitFragment elements, Map<String, GridPoint> inputs,
                              Map<String, GridPoint> outputs, Bounds box, List<GridPoint> loadedInputs) {

        LogicBlock moved(int deltaX, int deltaY) {
            return new LogicBlock(elements.translate(deltaX, deltaY), moved(inputs, deltaX, deltaY),
                    moved(outputs, deltaX, deltaY), box.translate(deltaX, deltaY),
                    loadedInputs.stream().map(point -> point.translate(deltaX, deltaY)).toList());
        }

        private static Map<String, GridPoint> moved(Map<String, GridPoint> points, int deltaX, int deltaY) {
            Map<String, GridPoint> moved = new LinkedHashMap<>();
            points.forEach((name, point) -> moved.put(name, point.translate(deltaX, deltaY)));
            return moved;
        }

        /** Whether a gate or wire of the block takes the input arriving at {@code point}. */
        boolean loads(GridPoint point) {
            return loadedInputs.contains(point);
        }
    }

    private LogicBlock logic() {
        String title = "";
        CircuitFragment generated = plan.minimization()
                .map(minimization -> CircuitGenerator.generate(minimization.spec(), minimization,
                        plan.options().gates(), registry).fragment())
                .orElseGet(() -> CircuitGenerator.generateAsWritten(title, MachineConversion.variables(plan.table()),
                        plan.lines(), true, registry).fragment());
        Map<String, GridPoint> inputs = new LinkedHashMap<>();
        Map<String, GridPoint> outputs = new LinkedHashMap<>();
        List<Component> kept = new ArrayList<>();
        for (Component component : generated.components()) {
            GridPoint point = registry.typeOf(component).pinLocation(component, 0);
            switch (component.typeId()) {
                case StandardComponentTypes.INPUT_PIN -> inputs.put(component.label(), point);
                case StandardComponentTypes.OUTPUT_PIN -> outputs.put(component.label(), point);
                default -> kept.add(renamed(component, new ElementId("logic-" + component.id().value())));
            }
        }
        List<Wire> logicWires = generated.wires().stream()
                .map(wire -> new Wire(new ElementId("logic-" + wire.id().value()), wire.start(), wire.end()))
                .toList();
        List<GridPoint> loaded = inputs.values().stream()
                .filter(point -> logicWires.stream().anyMatch(wire -> wire.contains(point))).toList();
        Frame frame = generated.frames().getFirst();
        Bounds box = new Bounds(frame.topLeft().x(), frame.topLeft().y(), frame.width(), frame.height());
        List<TextLabel> labels = generated.labels().stream()
                .map(label -> label.placed(new ElementId("logic-" + label.id().value()), label.position()))
                .toList();
        return new LogicBlock(new CircuitFragment(kept, logicWires, labels), inputs, outputs, box, loaded);
    }

    private static Component renamed(Component component, ElementId id) {
        return new Component(id, component.typeId(), component.position(), component.rotation(),
                component.parameters(), component.label(), component.labelOffset(), component.appearance(),
                component.memoryContents());
    }

    // --- the flip-flops ---

    /** What a control pin of a flip-flop is wired to. */
    private enum ControlNet {
        CLOCK,
        RESET
    }

    /** Where a pin sits on its part's box, which says from where its wire comes. */
    private enum Edge {
        TOP,
        BOTTOM,
        LEFT
    }

    /** A wired control pin: its index, its net, its edge and the row its wire runs along to the trunk. */
    private record ControlPin(int pin, ControlNet net, Edge edge, int row) {
    }

    /** One flip-flop: its part (placed once the column's x is known), its control pins. */
    private record Slot(Component part, List<ControlPin> controls) {
    }

    /** The flip-flops, top to bottom in state bit order, and the row under the column. */
    private List<Slot> slots(int left) {
        List<Slot> slots = new ArrayList<>();
        int top = FLIP_FLOPS_TOP;
        List<String> bits = plan.codes().bitNames();
        for (int index = 0; index < bits.size(); index++) {
            Component prototype = flipFlop(index, new GridPoint(left, 0), bits.get(index));
            ComponentType type = registry.typeOf(prototype);
            Bounds box = type.bounds(prototype);
            List<Map.Entry<Integer, ControlNet>> nets = controlNets(type, index);
            long topCount = nets.stream().filter(entry -> edge(type, entry.getKey(), box) == Edge.TOP).count();
            int y = top + LABEL_ROWS + (int) topCount;
            List<ControlPin> controls = new ArrayList<>();
            int topRow = y - LABEL_ROWS;
            int bottomRow = y + box.height() + 1;
            for (Map.Entry<Integer, ControlNet> entry : nets) {
                Edge edge = edge(type, entry.getKey(), box);
                int row = switch (edge) {
                    case TOP -> topRow--;
                    case BOTTOM -> bottomRow++;
                    case LEFT -> y + type.pin(entry.getKey()).position().y();
                };
                controls.add(new ControlPin(entry.getKey(), entry.getValue(), edge, row));
            }
            slots.add(new Slot(prototype.withPosition(new GridPoint(left, y)), controls));
            top = bottomRow + 1;
        }
        return slots;
    }

    private Component flipFlop(int index, GridPoint position, String bit) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put(CLEAR_AND_PRESET, true);
        if (plan.options().flipFlops() == FlipFlopKind.D) {
            parameters.put(StandardComponentTypes.SHOW_INVERTED, false);
        }
        Component part = registry.require(plan.options().flipFlops().typeId()).newComponent(
                new ElementId("flip-flop-" + index), position, Rotation.R0, parameters, bit);
        return part.withLabelOffset(Optional.of(FLIP_FLOP_LABEL));
    }

    /**
     * The control pins of flip-flop {@code index} and their nets: the clock; {@code CLR} on {@code RST}, except with
     * one flip-flop per state the initial state's (the first), whose {@code PRE} is. Without T2's pins, only the clock.
     */
    private List<Map.Entry<Integer, ControlNet>> controlNets(ComponentType type, int index) {
        List<Map.Entry<Integer, ControlNet>> nets = new ArrayList<>();
        nets.add(Map.entry(type.pinIndexOf(CLOCK_PIN).orElseThrow(), ControlNet.CLOCK));
        boolean presetOnReset = plan.codes().encoding() == StateEncoding.ONE_HOT && index == 0;
        pinNamed(type, presetOnReset ? PRESET_PINS : CLEAR_PINS)
                .ifPresent(pin -> nets.add(Map.entry(pin, ControlNet.RESET)));
        return nets;
    }

    private static OptionalInt pinNamed(ComponentType type, Set<String> names) {
        for (int index = 0; index < type.pinCount(); index++) {
            if (names.contains(type.pin(index).name().toLowerCase(Locale.ROOT))) {
                return OptionalInt.of(index);
            }
        }
        return OptionalInt.empty();
    }

    private static Edge edge(ComponentType type, int pin, Bounds box) {
        GridPoint position = type.pin(pin).position();
        if (position.y() == box.height()) {
            return Edge.BOTTOM;
        }
        if (position.y() == 0) {
            return Edge.TOP;
        }
        if (position.x() == 0) {
            return Edge.LEFT;
        }
        throw new IllegalStateException(type.id() + ": a control pin on the right edge cannot be wired: "
                + type.pin(pin).name());
    }

    // --- assembling ---

    /** Places everything around {@code logic}; the gates as placed. */
    private LogicBlock assemble(LogicBlock logic) {
        Layout layout = new Layout(logic);
        layout.left();
        layout.flipFlopsAndGates();
        layout.right();
        layout.nextStateLoop();
        layout.trunks();
        return layout.logic;
    }

    /** The placement, in the order it is decided: left column, flip-flops and gates, right column, the loop. */
    private final class Layout {

        private final LogicBlock unplaced;
        private final boolean inputBus = MachineBody.isBus(machine, MachinePinEdits.Side.INPUT);
        private final boolean outputBus = MachineBody.isBus(machine, MachinePinEdits.Side.OUTPUT);
        private LogicBlock logic;
        private List<Slot> slots;
        private int returnTrackX;
        private int clockTrunkX;
        private int resetTrunkX;
        private int flipFlopsLeft;
        /** The first row under the flip-flops' column and their wires, with room for a pin's label. */
        private int inputsTop;

        Layout(LogicBlock unplaced) {
            this.unplaced = unplaced;
        }

        /** The interface pins of the left column that do not depend on the gates, and the columns' x. */
        void left() {
            place(MachineLimits.RESET, new GridPoint(0, RESET_ROW - 1));
            place(MachineLimits.CLOCK, new GridPoint(0, CLOCK_ROW - 1));
            int splitterRight = PIN_SIZE;
            if (inputBus && splitterNeeded()) {
                Component prototype = busPart(StandardComponentTypes.BUS_SPLITTER, GridPoint.ORIGIN);
                splitterRight = PIN_SIZE + GAP + registry.typeOf(prototype).bounds(prototype).width();
            }
            returnTrackX = splitterRight + GAP;
            int excitationCount = plan.table().excitationNames().size();
            clockTrunkX = returnTrackX + excitationCount + 1;
            if (needsClockInverter(machine)) {
                clockTrunkX = Math.max(clockTrunkX, PIN_SIZE + 1 + inverterWidth() + 1);
            }
            resetTrunkX = clockTrunkX + 1;
            flipFlopsLeft = resetTrunkX + LABEL_ROOM;
            slots = slots(flipFlopsLeft);
            slots.forEach(slot -> parts.add(slot.part()));
            int lowest = slots.stream().mapToInt(this::lowestRow).max().orElse(FLIP_FLOPS_TOP);
            inputsTop = lowest + 1 + LABEL_HEIGHT + 1;
        }

        private boolean splitterNeeded() {
            return machine.inputs().size() > 1 && !plan.table().inputBitNames().isEmpty();
        }

        /** The gates moved down until the channel between them and the flip-flops can be routed. */
        void flipFlopsAndGates() {
            int start = startRow();
            for (int shift = 0; shift <= MAXIMUM_SHIFT; shift++) {
                LogicBlock candidate = unplaced.moved(0, start + shift);
                List<ChannelRouting.Connection> connections = leftConnections(candidate);
                Optional<int[]> tracks = ChannelRouting.tracks(connections);
                if (tracks.isPresent()) {
                    int firstTrackX = flipFlopRight() + GAP;
                    int boxLeft = firstTrackX + ChannelRouting.trackCount(tracks.get()) + 1;
                    int deltaX = boxLeft - candidate.box().x();
                    logic = candidate.moved(deltaX, 0);
                    List<ChannelRouting.Connection> moved = leftConnections(logic);
                    draw(moved, tracks.get(), firstTrackX);
                    parts.addAll(logic.elements().components());
                    wires.addAll(logic.elements().wires());
                    return;
                }
            }
            throw new IllegalStateException("the channel between the flip-flops and the gates cannot be routed");
        }

        /** The gates' first row: the first state bit level with the first flip-flop, inputs below the column. */
        private int startRow() {
            List<String> bits = plan.codes().bitNames();
            int stateAligned = slots.isEmpty() ? 0
                    : outputRow(slots.getFirst()) - unplaced.inputs().get(bits.getFirst()).y();
            if (inputBus) {
                return stateAligned;
            }
            int firstInputRow = plan.table().inputBitNames().stream().mapToInt(name -> unplaced.inputs().get(name).y())
                    .min().orElse(Integer.MAX_VALUE);
            return firstInputRow == Integer.MAX_VALUE ? stateAligned
                    : Math.max(stateAligned, inputsTop - firstInputRow);
        }

        /**
         * The nets from the flip-flops' Q and the inputs to the gates' inputs they load. Places the input pins (level
         * with their gate inputs) or the bus pin and its splitter under the flip-flops.
         */
        private List<ChannelRouting.Connection> leftConnections(LogicBlock block) {
            List<ChannelRouting.Connection> connections = new ArrayList<>();
            List<String> bits = plan.codes().bitNames();
            for (int index = 0; index < bits.size(); index++) {
                GridPoint target = block.inputs().get(bits.get(index));
                if (block.loads(target)) {
                    connections.add(new ChannelRouting.Connection(outputPoint(slots.get(index)), target));
                }
            }
            List<ConversionColumns.PinBit> inputBits = ConversionColumns.inputBits(machine);
            for (ConversionColumns.PinBit bit : inputBits) {
                GridPoint target = block.inputs().get(bit.column());
                if (block.loads(target)) {
                    connections.add(new ChannelRouting.Connection(inputSource(bit, target), target));
                }
            }
            return connections;
        }

        /** Where input {@code bit} leaves the left column: its pin level with {@code target}, or a splitter's pin. */
        private GridPoint inputSource(ConversionColumns.PinBit bit, GridPoint target) {
            if (inputBus && splitterNeeded()) {
                GridPoint at = new GridPoint(PIN_SIZE + GAP, inputsTop);
                Component part = busPart(StandardComponentTypes.BUS_SPLITTER, at);
                ComponentType type = registry.typeOf(part);
                return type.pinLocation(part, type.pinIndexOf("b" + bit.bit()).orElseThrow());
            }
            return new GridPoint(PIN_SIZE, target.y());
        }

        private void draw(List<ChannelRouting.Connection> connections, int[] tracks, int firstTrackX) {
            for (int index = 0; index < connections.size(); index++) {
                path(ChannelRouting.path(connections.get(index), tracks[index], firstTrackX));
            }
            placeInputPins(connections);
        }

        /** The input pins: level with their wires, the bus pin before its splitter, unused ones underneath. */
        private void placeInputPins(List<ChannelRouting.Connection> connections) {
            int nextRow = inputsTop;
            for (ChannelRouting.Connection connection : connections) {
                nextRow = Math.max(nextRow, connection.source().y() + PIN_PITCH);
            }
            if (inputBus) {
                placeInputBus(connections, nextRow);
                return;
            }
            for (ConversionColumns.PinBit bit : ConversionColumns.pinBits(machine, MachinePinEdits.Side.INPUT)) {
                Optional<GridPoint> wired = Optional.ofNullable(logic.inputs().get(bit.column()))
                        .filter(logic::loads).filter(point -> plan.table().inputBitNames().contains(bit.column()));
                if (wired.isPresent()) {
                    place(bit.name(), new GridPoint(0, wired.get().y() - 1));
                } else {
                    place(bit.name(), new GridPoint(0, nextRow - 1));
                    nextRow += PIN_PITCH;
                }
            }
        }

        private void placeInputBus(List<ChannelRouting.Connection> connections, int nextRow) {
            String name = MachineBody.busName(machine, MachinePinEdits.Side.INPUT);
            if (machine.inputs().isEmpty()) {
                return;
            }
            if (splitterNeeded()) {
                GridPoint at = new GridPoint(PIN_SIZE + GAP, inputsTop);
                parts.add(busPart(StandardComponentTypes.BUS_SPLITTER, at));
                place(name, new GridPoint(0, inputsTop - 1));
                path(List.of(new GridPoint(PIN_SIZE, inputsTop), at));
                return;
            }
            Optional<GridPoint> wired = connections.stream().map(ChannelRouting.Connection::source)
                    .filter(source -> source.x() == PIN_SIZE).findFirst();
            place(name, new GridPoint(0, wired.map(GridPoint::y).orElse(nextRow) - 1));
        }

        /** The output pins level with the gates' outputs, or a bus pin after a joiner; the trunks' x after them. */
        void right() {
            int firstTrackX = logic.box().x() + logic.box().width() + 1;
            int outputsX = firstTrackX + plan.table().excitationNames().size() + GAP;
            List<ConversionColumns.PinBit> outputs = ConversionColumns.outputBits(machine);
            if (outputBus && outputs.size() > 1) {
                joinOutputs(outputs, outputsX);
                return;
            }
            for (ConversionColumns.PinBit bit : outputs) {
                GridPoint source = logic.outputs().get(bit.column());
                String name = outputBus ? MachineBody.busName(machine, MachinePinEdits.Side.OUTPUT) : bit.name();
                place(name, new GridPoint(outputsX, source.y() - 1));
                path(List.of(source, new GridPoint(outputsX, source.y())));
            }
        }

        private void joinOutputs(List<ConversionColumns.PinBit> outputs, int outputsX) {
            int firstRow = logic.outputs().get(outputs.getFirst().column()).y() - 1;
            for (int shift = 0; shift <= MAXIMUM_SHIFT; shift++) {
                Component probe = busPart(StandardComponentTypes.BUS_JOINER, new GridPoint(0, firstRow + shift));
                List<ChannelRouting.Connection> probes = joinerConnections(outputs, probe);
                Optional<int[]> tracks = ChannelRouting.tracks(probes);
                if (tracks.isPresent()) {
                    int joinerX = outputsX + ChannelRouting.trackCount(tracks.get()) + 1;
                    Component joiner = probe.withPosition(new GridPoint(joinerX, firstRow + shift));
                    parts.add(joiner);
                    List<ChannelRouting.Connection> connections = joinerConnections(outputs, joiner);
                    for (int index = 0; index < connections.size(); index++) {
                        path(ChannelRouting.path(connections.get(index), tracks.get()[index], outputsX));
                    }
                    ComponentType type = registry.typeOf(joiner);
                    GridPoint bus = type.pinLocation(joiner, type.pinIndexOf("bus").orElseThrow());
                    GridPoint pin = bus.translate(GAP, 0);
                    place(MachineBody.busName(machine, MachinePinEdits.Side.OUTPUT),
                            new GridPoint(pin.x(), pin.y() - 1));
                    path(List.of(bus, pin));
                    return;
                }
            }
            throw new IllegalStateException("the channel to the bus joiner cannot be routed");
        }

        private List<ChannelRouting.Connection> joinerConnections(List<ConversionColumns.PinBit> outputs,
                                                                  Component joiner) {
            ComponentType type = registry.typeOf(joiner);
            List<ChannelRouting.Connection> connections = new ArrayList<>();
            for (ConversionColumns.PinBit bit : outputs) {
                connections.add(new ChannelRouting.Connection(logic.outputs().get(bit.column()),
                        type.pinLocation(joiner, type.pinIndexOf("b" + bit.bit()).orElseThrow())));
            }
            return connections;
        }

        /**
         * Each excitation output goes right to its own track, down to its own lane under everything, left to its own
         * track left of the trunks and up to its flip-flop's input.
         */
        void nextStateLoop() {
            int firstTrackX = logic.box().x() + logic.box().width() + 1;
            int lane = lowestPoint() + GAP;
            List<String> names = plan.table().excitationNames();
            List<String> inputPins = plan.options().flipFlops().inputPins();
            for (int index = 0; index < names.size(); index++) {
                Slot slot = slots.get(index / inputPins.size());
                ComponentType type = registry.typeOf(slot.part());
                GridPoint input = type.pinLocation(slot.part(),
                        type.pinIndexOf(inputPins.get(index % inputPins.size())).orElseThrow());
                GridPoint output = logic.outputs().get(names.get(index));
                int right = firstTrackX + index;
                int left = returnTrackX + index;
                int row = lane + index;
                path(List.of(output, new GridPoint(right, output.y()), new GridPoint(right, row),
                        new GridPoint(left, row), new GridPoint(left, input.y()), input));
            }
        }

        /** The clock and reset pins to their trunks, the trunks down the column, a branch to each control pin. */
        void trunks() {
            GridPoint clockStart = new GridPoint(PIN_SIZE, CLOCK_ROW);
            if (needsClockInverter(machine)) {
                Component inverter = registry.require(StandardComponentTypes.BUFFER).newComponent(
                        new ElementId("clock-inverter"), new GridPoint(PIN_SIZE + 1, CLOCK_ROW - 2), Rotation.R0,
                        Map.of(StandardComponentTypes.NEGATE, true), "");
                parts.add(inverter);
                ComponentType type = registry.typeOf(inverter);
                path(List.of(clockStart, type.pinLocation(inverter, 0)));
                clockStart = type.pinLocation(inverter, 1);
            }
            trunk(ControlNet.CLOCK, clockStart, clockTrunkX);
            trunk(ControlNet.RESET, new GridPoint(PIN_SIZE, RESET_ROW), resetTrunkX);
        }

        private void trunk(ControlNet net, GridPoint start, int x) {
            int lowest = start.y();
            for (Slot slot : slots) {
                ComponentType type = registry.typeOf(slot.part());
                for (ControlPin control : slot.controls()) {
                    if (control.net() != net) {
                        continue;
                    }
                    GridPoint pin = type.pinLocation(slot.part(), control.pin());
                    List<GridPoint> branch = control.edge() == Edge.LEFT
                            ? List.of(new GridPoint(x, pin.y()), pin)
                            : List.of(new GridPoint(x, control.row()), new GridPoint(pin.x(), control.row()), pin);
                    path(branch);
                    lowest = Math.max(lowest, control.row());
                }
            }
            if (lowest > start.y()) {
                path(List.of(start, new GridPoint(x, start.y()), new GridPoint(x, lowest)));
            }
        }

        // --- helpers ---

        private int flipFlopRight() {
            return slots.stream().mapToInt(slot -> boxOf(slot.part()).maximumX()).max().orElse(flipFlopsLeft);
        }

        private GridPoint outputPoint(Slot slot) {
            ComponentType type = registry.typeOf(slot.part());
            return type.pinLocation(slot.part(), type.pinIndexOf(OUTPUT_PIN).orElseThrow());
        }

        private int outputRow(Slot slot) {
            return outputPoint(slot).y();
        }

        private int lowestRow(Slot slot) {
            int lowest = boxOf(slot.part()).maximumY();
            for (ControlPin control : slot.controls()) {
                lowest = Math.max(lowest, control.row());
            }
            return lowest;
        }

        private int lowestPoint() {
            int lowest = logic.box().maximumY();
            for (Slot slot : slots) {
                lowest = Math.max(lowest, lowestRow(slot));
            }
            for (Component part : parts) {
                lowest = Math.max(lowest, boxOf(part).maximumY());
            }
            for (Wire wire : wires) {
                lowest = Math.max(lowest, wire.end().y());
            }
            return lowest;
        }

        private int inverterWidth() {
            Component inverter = registry.require(StandardComponentTypes.BUFFER).newComponent(
                    new ElementId("probe"), GridPoint.ORIGIN, Rotation.R0, Map.of(), "");
            return boxOf(inverter).width();
        }

        private Component busPart(String typeId, GridPoint position) {
            String id = typeId.equals(StandardComponentTypes.BUS_SPLITTER) ? "input-splitter" : "output-joiner";
            int width = machine.pins(typeId.equals(StandardComponentTypes.BUS_SPLITTER)
                    ? MachinePinEdits.Side.INPUT : MachinePinEdits.Side.OUTPUT).size();
            return registry.require(typeId).newComponent(new ElementId(id), position, Rotation.R0,
                    Map.of(StandardComponentTypes.WIDTH, width), "");
        }
    }

    /** Puts the interface pin called {@code name} (from {@link MachineBody}, same id) at {@code position}. */
    private void place(String name, GridPoint position) {
        Component pin = pins.body().components().stream()
                .filter(component -> component.label().equals(name) && InterfacePins.isInterface(component.typeId()))
                .findFirst().orElseThrow(() -> new IllegalStateException("the machine has no pin " + name));
        parts.add(pin.withPosition(position));
    }

    /** The wires along {@code corners}, one per straight run. */
    private void path(List<GridPoint> corners) {
        for (int index = 1; index < corners.size(); index++) {
            GridPoint from = corners.get(index - 1);
            GridPoint to = corners.get(index);
            if (!from.equals(to)) {
                wires.add(new Wire(new ElementId("wire-" + nextId++), from, to));
            }
        }
    }

    private Bounds boxOf(Component part) {
        return registry.typeOf(part).bounds(part);
    }

    /** Around the gates' frame, every part (with room for the labels above) and every wire, titled. */
    private Frame frame(LogicBlock logic, String title) {
        Bounds all = logic.box();
        for (Component part : parts) {
            Bounds box = boxOf(part);
            all = all.union(new Bounds(box.x(), box.y() - LABEL_HEIGHT, box.width(), box.height() + LABEL_HEIGHT));
        }
        for (Wire wire : wires) {
            all = all.union(Bounds.of(wire.start(), wire.end()));
        }
        int left = all.x() - FRAME_MARGIN;
        int top = all.y() - FRAME_MARGIN - FRAME_TITLE_BAR;
        return new Frame(new ElementId("frame"), new GridPoint(left, top),
                Math.max(Frame.MINIMUM_WIDTH, all.maximumX() + FRAME_MARGIN - left),
                Math.max(Frame.MINIMUM_HEIGHT, all.maximumY() + FRAME_MARGIN - top), title, FrameTint.NONE, true);
    }
}
