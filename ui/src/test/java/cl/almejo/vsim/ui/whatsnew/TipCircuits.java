package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.bundled.BundledExamples;
import cl.almejo.vsim.core.command.MirrorElementsCommand;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.BreakpointTypes;
import cl.almejo.vsim.core.component.standard.ConstantValue;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.WiringTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Probe;
import cl.almejo.vsim.core.document.ProbeTarget;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Frame;
import cl.almejo.vsim.core.document.FrameTint;
import cl.almejo.vsim.core.document.StickyColor;
import cl.almejo.vsim.core.document.StickyNote;
import cl.almejo.vsim.core.document.StickyText;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.layout.CircuitTidy;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBuilder;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.LoopSide;
import cl.almejo.vsim.core.machine.MachineDefinitions;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.ConversionOptions;
import cl.almejo.vsim.core.machine.convert.MachineConversion;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.wiring.CanvasTextBoxes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * The tips' circuits, built in Java like the bundled examples, so they stay tidy and are easy to change:
 * {@code VSIM_WRITE_BUNDLED=1 ./gradlew :ui:test --tests '*TipCircuitsTest.writeTheResources'} writes them to
 * {@code ui/src/main/resources/tips/}, and {@link TipCircuitsTest} checks the committed files are what is built here.
 */
final class TipCircuits {

    private static final Map<String, Object> ON = Map.of("value", "1");
    private static final Map<String, Object> OFF = Map.of("value", "0");
    private static final Map<String, Object> NO_PARAMETERS = Map.of();
    /** The component with one bit of the ALU in the example «Game Boy por dentro». */
    private static final String ONE_BIT_ID = "sm83-one-bit";
    private static final String HALF_ADDER_ID = "semisumador";

    private TipCircuits() {
    }

    /** Every tip circuit by its resource name, in the tips file's order. */
    static Map<String, Supplier<CircuitDocument>> builders() {
        Map<String, Supplier<CircuitDocument>> builders = new LinkedHashMap<>();
        builders.put("look-inside.vsim", TipCircuits::lookInside);
        builders.put("tidy-circuit-before.vsim", TipCircuits::tidyBefore);
        builders.put("tidy-circuit-after.vsim", TipCircuits::tidyAfter);
        builders.put("continuous-wire.vsim", TipCircuits::continuousWire);
        builders.put("wire-segment-select.vsim", TipCircuits::wireSegmentSelect);
        builders.put("duplicate-before.vsim", () -> duplicate(1));
        builders.put("duplicate-after.vsim", () -> duplicate(2));
        builders.put("next-problem.vsim", TipCircuits::nextProblem);
        builders.put("clean-wires-before.vsim", TipCircuits::cleanWiresBefore);
        builders.put("clean-wires-after.vsim", TipCircuits::cleanWiresAfter);
        builders.put("find.vsim", TipCircuits::find);
        builders.put("find-action.vsim", TipCircuits::findAction);
        builders.put("split-view.vsim", TipCircuits::splitView);
        builders.put("place-several-before.vsim", () -> placeSeveral(1));
        builders.put("place-several-after.vsim", () -> placeSeveral(4));
        builders.put("mirror-before.vsim", () -> mirrorParts(false));
        builders.put("mirror-after.vsim", () -> mirrorParts(true));
        builders.put("slide-wire-before.vsim", () -> slideWire(8));
        builders.put("slide-wire-after.vsim", () -> slideWire(12));
        builders.put("tunnels.vsim", TipCircuits::tunnels);
        builders.put("zoom-to-fit.vsim", TipCircuits::zoomToFit);
        builders.put("arrow-keys-before.vsim", () -> arrowKeys(5));
        builders.put("arrow-keys-after.vsim", () -> arrowKeys(4));
        builders.put("edit-in-place.vsim", () -> editInPlace("L1"));
        builders.put("frame-selection.vsim", TipCircuits::frameSelection);
        builders.put("sticky-note.vsim", TipCircuits::stickyNote);
        builders.put("bit-selector.vsim", TipCircuits::bitSelector);
        builders.put("width-follows.vsim", TipCircuits::widthFollows);
        builders.put("bus-splitter.vsim", TipCircuits::busSplitter);
        builders.put("show-as.vsim", TipCircuits::showAs);
        builders.put("step-by-step.vsim", TipCircuits::stepByStep);
        builders.put("restart.vsim", TipCircuits::restart);
        builders.put("breakpoint.vsim", TipCircuits::breakpoint);
        builders.put("rewind.vsim", TipCircuits::rewind);
        builders.put("drag-now.vsim", TipCircuits::dragNow);
        builders.put("wire-change.vsim", TipCircuits::wireChange);
        builders.put("short-circuit.vsim", TipCircuits::shortCircuit);
        builders.put("truth-table.vsim", TipCircuits::truthTable);
        builders.put("circuit-from-expressions.vsim", TipCircuits::circuitFromExpressions);
        builders.put("highlight-net.vsim", TipCircuits::highlightNet);
        builders.put("state-machine.vsim", TipCircuits::stateMachine);
        builders.put("state-machine-converted.vsim", TipCircuits::stateMachineConverted);
        builders.put("game-boy-core.vsim", TipCircuits::gameBoyCore);
        builders.put("instruction-step.vsim", TipCircuits::instructionStep);
        builders.put("cpu-6502.vsim", TipCircuits::cpu6502);
        builders.put("dmg-cpu.vsim", TipCircuits::dmgCpu);
        builders.put("game-boy-inside.vsim", TipCircuits::gameBoyInside);
        builders.put("riscv-core.vsim", TipCircuits::riscvCore);
        builders.put("runs-alone.vsim", TipCircuits::runsAlone);
        return builders;
    }

    /**
     * The circuits whose picture is about a problem, with how many rows the Problems list shows for them; every other
     * tip circuit shows none.
     */
    static final Map<String, Integer> PROBLEMS_SHOWN = Map.of("next-problem.vsim", 1, "short-circuit.vsim", 1);

    /** A small document with its own registry (the standard types and the document's definitions). */
    private static final class Builder {

        final CircuitDocument document = new CircuitDocument();
        final ComponentTypeRegistry registry = StandardComponentTypes.registry();

        Builder(String name) {
            document.setName(name);
            registry.addResolver(SubcircuitTypes.resolverFor(document));
        }

        /** Places {@code typeId} so its pin {@code pinIndex} lands on {@code pinPoint}. */
        Component placeByPin(String typeId, GridPoint pinPoint, int pinIndex, Map<String, Object> parameters,
                             String label) {
            GridPoint local = registry.require(typeId).specializedFor(parameters).pin(pinIndex).position();
            Component component = registry.require(typeId).newComponent(document.newComponentId(),
                    new GridPoint(pinPoint.x() - local.x(), pinPoint.y() - local.y()), Rotation.R0, parameters,
                    label);
            document.add(component);
            return component;
        }

        /** Places {@code typeId} with its top-left corner at ({@code left}, {@code top}). */
        Component placeAt(String typeId, int left, int top, String label) {
            Component component = registry.require(typeId).newComponent(document.newComponentId(),
                    new GridPoint(left, top), Rotation.R0, NO_PARAMETERS, label);
            document.add(component);
            return component;
        }

        /** A 4-bit counter with its top-left corner at ({@code left}, {@code top}). */
        void counterAt(int left, int top) {
            place(StandardComponentTypes.COUNTER, new GridPoint(left, top), Rotation.R0,
                    Map.of(StandardComponentTypes.WIDTH, 4), "");
        }

        GridPoint pin(Component component, int pinIndex) {
            return registry.typeOf(component).pinLocation(component, pinIndex);
        }

        void route(GridPoint... points) {
            for (int index = 1; index < points.length; index++) {
                document.add(new Wire(document.newWireId(), points[index - 1], points[index]));
            }
        }

        /** A 1-bit switch whose box starts at ({@code left}, {@code top}); its output is at (left + 4, top + 1). */
        void switchAt(int left, int top, String label, boolean on) {
            place(StandardComponentTypes.SWITCH, new GridPoint(left, top), Rotation.R0, on ? ON : OFF, label);
        }

        /** An LED whose box starts at ({@code left}, {@code top}); its input is at (left + 1, top + 3), below. */
        void ledAt(int left, int top, String label) {
            place(StandardComponentTypes.LED, new GridPoint(left, top), Rotation.R0, NO_PARAMETERS, label);
        }

        /**
         * A 2-input gate at ({@code left}, {@code top}): inputs (left, top) and (left, top + 4), output
         * (left + 4, top + 2).
         */
        void gate(String typeId, int left, int top) {
            placeAt(typeId, left, top, "");
        }

        /** A NOT (a negated buffer) at ({@code left}, {@code top}): input (left, top + 2), output (left + 4, top + 2).
         */
        void not(int left, int top) {
            place(StandardComponentTypes.BUFFER, new GridPoint(left, top), Rotation.R0,
                    Map.of(StandardComponentTypes.NEGATE, true), "");
        }

        /** Straight wires through the points {@code x0, y0, x1, y1, …}. */
        void wire(int... coordinates) {
            for (int index = 2; index + 1 < coordinates.length; index += 2) {
                document.add(new Wire(document.newWireId(),
                        new GridPoint(coordinates[index - 2], coordinates[index - 1]),
                        new GridPoint(coordinates[index], coordinates[index + 1])));
            }
        }

        /** An LED turned a quarter clockwise, its input (now on its left) at ({@code pinX}, {@code pinY}). */
        void ledTurnedAt(int pinX, int pinY) {
            GridPoint input = registry.require(StandardComponentTypes.LED).pin(0).position();
            GridPoint turned = Rotation.R90.apply(input);
            place(StandardComponentTypes.LED, new GridPoint(pinX - turned.x(), pinY - turned.y()), Rotation.R90,
                    NO_PARAMETERS, "");
        }

        /** A wire tunnel of {@code typeId} named {@code name} with its pin at {@code pinPoint}. */
        void tunnel(String typeId, GridPoint pinPoint, String name) {
            placeByPin(typeId, pinPoint, 0, Map.of("name", name), "");
        }

        /**
         * The half adder of {@link #wireSegmentSelect()} shifted {@code shift} units to the right: switches A and B,
         * an XOR and an AND, the sum and carry LEDs. Its gates are at (16 + shift, 4) and (16 + shift, 10).
         */
        void halfAdder(int shift) {
            switchAt(2 + shift, 3, "A", true);
            switchAt(2 + shift, 7, "B", false);
            gate(StandardComponentTypes.XOR, 16 + shift, 4);
            gate(StandardComponentTypes.AND, 16 + shift, 10);
            wire(6 + shift, 4, 10 + shift, 4);
            wire(10 + shift, 4, 16 + shift, 4);
            wire(10 + shift, 4, 10 + shift, 10, 16 + shift, 10);
            wire(6 + shift, 8, 12 + shift, 8);
            wire(12 + shift, 8, 16 + shift, 8);
            wire(12 + shift, 8, 12 + shift, 14, 16 + shift, 14);
            wire(20 + shift, 6, 26 + shift, 6, 26 + shift, 4);
            ledAt(25 + shift, 1, "S");
            wire(20 + shift, 12, 30 + shift, 12, 30 + shift, 10);
            ledAt(29 + shift, 7, "C");
        }

        /** A Constante of {@code width} bits whose pin is at {@code pinPoint}. */
        Component constant(GridPoint pinPoint, int width, String value, Map<String, Object> more) {
            Map<String, Object> parameters = new java.util.HashMap<>(more);
            parameters.put(StandardComponentTypes.WIDTH, width);
            parameters.put(StandardComponentTypes.VALUE, value);
            return placeByPin(StandardComponentTypes.CONSTANT, pinPoint, 0, parameters, "");
        }

        void text(int x, int y, String text) {
            document.add(new TextLabel(document.newLabelId(), new GridPoint(x, y), text));
        }

        private void place(String typeId, GridPoint position, Rotation rotation, Map<String, Object> parameters,
                           String label) {
            document.add(registry.require(typeId).newComponent(document.newComponentId(), position, rotation,
                    parameters, label));
        }

        /** An LED standing two rows above the end of a wire that leaves {@code from} to the right. */
        void ledAfter(GridPoint from, int length, String label) {
            GridPoint end = from.translate(length, 0);
            GridPoint ledPin = end.translate(0, -2);
            route(from, end, ledPin);
            placeByPin(StandardComponentTypes.LED, ledPin, 0, Map.of("color", "green"), label);
        }
    }

    /**
     * «Mirar adentro»: two switches into a «Semisumador» of the user (an XOR and an AND inside), its sum and carry on
     * two LEDs. A is on, so the sum shows lit.
     */
    static CircuitDocument lookInside() {
        Builder builder = new Builder("Mirar adentro");
        builder.document.putDefinition(halfAdder());
        Component block = builder.placeAt(SubcircuitTypes.typeIdOf(HALF_ADDER_ID), 14, 4, "");
        GridPoint inputA = builder.pin(block, 0);
        GridPoint inputB = builder.pin(block, 1);
        // the switches stand apart, above and below the block's pins, so their labels have room
        GridPoint switchA = inputA.translate(-8, -3);
        builder.placeByPin(StandardComponentTypes.SWITCH, switchA, 0, ON, "A");
        builder.route(switchA, switchA.translate(5, 0), inputA.translate(-3, 0), inputA);
        GridPoint switchB = inputB.translate(-8, 3);
        builder.placeByPin(StandardComponentTypes.SWITCH, switchB, 0, OFF, "B");
        builder.route(switchB, switchB.translate(5, 0), inputB.translate(-3, 0), inputB);
        builder.ledAfter(builder.pin(block, 2), 4, "S");
        builder.ledAfter(builder.pin(block, 3), 8, "C");
        return builder.document;
    }

    /** «Semisumador»: S = A xor B, C = A · B, made from a body with input and output pins as a user would. */
    private static ComponentDefinition halfAdder() {
        Builder body = new Builder("Semisumador");
        Component inputA = body.placeByPin(InterfacePins.INPUT_PIN, new GridPoint(6, 6), 0, NO_PARAMETERS, "A");
        Component inputB = body.placeByPin(InterfacePins.INPUT_PIN, new GridPoint(6, 10), 0, NO_PARAMETERS, "B");
        body.placeAt(StandardComponentTypes.XOR, 12, 6, "");
        body.placeAt(StandardComponentTypes.AND, 12, 14, "");
        body.route(new GridPoint(6, 6), new GridPoint(12, 6));
        body.route(new GridPoint(9, 6), new GridPoint(9, 14), new GridPoint(12, 14));
        body.route(new GridPoint(6, 10), new GridPoint(12, 10));
        body.route(new GridPoint(10, 10), new GridPoint(10, 18), new GridPoint(12, 18));
        body.route(new GridPoint(16, 8), new GridPoint(20, 8));
        body.route(new GridPoint(16, 16), new GridPoint(20, 16));
        body.placeByPin(InterfacePins.OUTPUT_PIN, new GridPoint(20, 8), 0, NO_PARAMETERS, "S");
        body.placeByPin(InterfacePins.OUTPUT_PIN, new GridPoint(20, 16), 0, NO_PARAMETERS, "C");
        List<ElementId> everything = body.document.elements().stream().map(DocumentElement::id).toList();
        return DefinitionBuilder.fromSelection(body.document, everything, HALF_ADDER_ID, "Semisumador",
                DefinitionBuilder.defaultPinOrder(body.document, everything), body.registry).root();
    }

    /**
     * «Ordenar circuito», before: Y = A · B + C placed by hand and left messy: the switches, the gates and the LED out
     * of line, the wires with steps, two loose wire ends (one up from A's wire, one past the LED's corner) and C's
     * wire in two pieces.
     */
    static CircuitDocument tidyBefore() {
        Builder builder = new Builder("Ordenar circuito");
        builder.placeAt(StandardComponentTypes.AND, 11, 6, "");
        builder.placeAt(StandardComponentTypes.OR, 20, 11, "");
        builder.placeByPin(StandardComponentTypes.SWITCH, new GridPoint(4, 4), 0, ON, "A");
        builder.route(new GridPoint(4, 4), new GridPoint(9, 4), new GridPoint(9, 6), new GridPoint(11, 6));
        builder.route(new GridPoint(9, 4), new GridPoint(9, 1));
        builder.placeByPin(StandardComponentTypes.SWITCH, new GridPoint(3, 12), 0, ON, "B");
        builder.route(new GridPoint(3, 12), new GridPoint(7, 12), new GridPoint(7, 10), new GridPoint(11, 10));
        builder.placeByPin(StandardComponentTypes.SWITCH, new GridPoint(5, 18), 0, OFF, "C");
        builder.route(new GridPoint(5, 18), new GridPoint(10, 18), new GridPoint(17, 18), new GridPoint(17, 15),
                new GridPoint(20, 15));
        builder.route(new GridPoint(15, 8), new GridPoint(17, 8), new GridPoint(17, 11), new GridPoint(20, 11));
        builder.route(new GridPoint(24, 13), new GridPoint(27, 13), new GridPoint(30, 13));
        builder.route(new GridPoint(27, 13), new GridPoint(27, 9));
        builder.placeByPin(StandardComponentTypes.LED, new GridPoint(27, 9), 0, Map.of("color", "green"), "Y");
        return builder.document;
    }

    /**
     * «Ordenar circuito», after: {@link #tidyBefore} as Editar ▸ «Ordenar circuito» leaves it with its default options
     * (what a fresh install's preferences hold) and the canvas's text boxes.
     */
    static CircuitDocument tidyAfter() {
        return tidied(tidyBefore());
    }

    /** {@code before} as Editar ▸ «Ordenar circuito» leaves it: its default options, the canvas's text boxes. */
    private static CircuitDocument tidied(CircuitDocument before) {
        ComponentTypeRegistry registry = StandardComponentTypes.registry();
        Set<ElementId> everything = before.elements().stream().map(DocumentElement::id)
                .collect(Collectors.toUnmodifiableSet());
        CircuitDocument after = CircuitTidy.plan(before, registry, everything,
                AppPreferences.inMemory().tidyOptions(), new CanvasTextBoxes(registry), () -> false, stage -> { })
                .orElseThrow().after();
        after.setName(before.name());
        return after;
    }

    /**
     * «Cable continuo y el codo», to try: a switch and an LED higher up, not wired yet, so «Probarlo» leaves the user
     * the wire to draw (and its elbow to flip with Espacio).
     */
    static CircuitDocument continuousWire() {
        Builder builder = new Builder("Cable continuo y el codo");
        builder.switchAt(2, 7, "A", true);
        builder.ledAt(13, 2, "Y");
        return builder.document;
    }

    /** «Doble clic: un tramo»: a half adder whose inputs fan out with T junctions: a wire has a stretch and a net. */
    static CircuitDocument wireSegmentSelect() {
        Builder builder = new Builder("Doble clic: un tramo; triple: la red");
        builder.switchAt(2, 3, "A", true);
        builder.switchAt(2, 7, "B", false);
        builder.gate(StandardComponentTypes.XOR, 16, 4);
        builder.gate(StandardComponentTypes.AND, 16, 10);
        builder.wire(6, 4, 10, 4);
        builder.wire(10, 4, 16, 4);
        builder.wire(10, 4, 10, 10, 16, 10);
        builder.wire(6, 8, 12, 8);
        builder.wire(12, 8, 16, 8);
        builder.wire(12, 8, 12, 14, 16, 14);
        builder.wire(20, 6, 26, 6, 26, 4);
        builder.ledAt(25, 1, "S");
        builder.wire(20, 12, 30, 12, 30, 10);
        builder.ledAt(29, 7, "C");
        return builder.document;
    }

    /** «Duplicar»: a switch, a NOT and an LED in a row; after, the same row twice. */
    static CircuitDocument duplicate(int rows) {
        Builder builder = new Builder("Duplicar sin el portapapeles");
        for (int row = 0; row < rows; row++) {
            int top = row * 8;
            builder.switchAt(2, top + 4, "", true);
            builder.wire(6, top + 5, 8, top + 5);
            builder.not(8, top + 3);
            builder.wire(12, top + 5, 16, top + 5, 16, top + 3);
            builder.ledAt(15, top, "");
        }
        return builder.document;
    }

    /**
     * «Saltar al próximo problema»: the outputs of an AND and an OR tied to one LED, a usual first mistake. With A = 1
     * and B = 0 the AND gives 0 and the OR 1: a short circuit, the only row of the Problems list.
     */
    static CircuitDocument nextProblem() {
        Builder builder = new Builder("Saltar al próximo problema");
        builder.switchAt(2, 3, "A", true);
        builder.switchAt(2, 11, "B", false);
        builder.gate(StandardComponentTypes.AND, 14, 4);
        builder.gate(StandardComponentTypes.OR, 14, 10);
        builder.wire(6, 4, 10, 4);
        builder.wire(10, 4, 14, 4);
        builder.wire(10, 4, 10, 10, 14, 10);
        builder.wire(6, 12, 12, 12);
        builder.wire(12, 12, 12, 8, 14, 8);
        builder.wire(12, 12, 12, 14, 14, 14);
        builder.wire(18, 6, 22, 6, 22, 9);
        builder.wire(18, 12, 22, 12, 22, 9);
        builder.wire(22, 9, 26, 9, 26, 7);
        builder.ledAt(25, 4, "Y");
        return builder.document;
    }

    /**
     * «Limpiar cables», before: a switch, a NOT and an LED, the wires cut in pieces in a straight line and two loose
     * ends hanging from them (one with a corner).
     */
    static CircuitDocument cleanWiresBefore() {
        Builder builder = new Builder("Limpiar cables");
        builder.switchAt(2, 4, "A", true);
        builder.not(10, 3);
        builder.ledAt(17, 0, "Y");
        builder.wire(6, 5, 8, 5);
        builder.wire(8, 5, 10, 5);
        builder.wire(8, 5, 8, 8);
        builder.wire(14, 5, 16, 5);
        builder.wire(16, 5, 18, 5, 18, 3);
        builder.wire(16, 5, 16, 8, 19, 8);
        return builder.document;
    }

    /** «Limpiar cables», after: {@link #cleanWiresBefore} as «Ordenar circuito» leaves it. */
    static CircuitDocument cleanWiresAfter() {
        return tidied(cleanWiresBefore());
    }

    /** «Buscar»: Y = A·B + C, its parts labelled and the formula as a text, all of which the search finds. */
    static CircuitDocument find() {
        Builder builder = new Builder("Buscar");
        builder.switchAt(2, 2, "A", true);
        builder.switchAt(2, 6, "B", true);
        builder.switchAt(2, 12, "C", false);
        builder.wire(6, 3, 10, 3);
        builder.wire(6, 7, 10, 7);
        builder.gate(StandardComponentTypes.AND, 10, 3);
        builder.wire(14, 5, 18, 5);
        builder.wire(6, 13, 16, 13, 16, 9, 18, 9);
        builder.gate(StandardComponentTypes.OR, 18, 5);
        builder.wire(22, 7, 26, 7, 26, 5);
        builder.ledAt(25, 2, "Y");
        builder.text(19, 13, "Y = A·B + C");
        return builder.document;
    }

    /** «Buscar una acción»: any small circuit to try the palette on; two switches, an XOR and an LED. */
    static CircuitDocument findAction() {
        Builder builder = new Builder("Buscar una acción");
        builder.switchAt(2, 3, "A", true);
        builder.switchAt(2, 7, "B", false);
        builder.wire(6, 4, 12, 4);
        builder.wire(6, 8, 12, 8);
        builder.gate(StandardComponentTypes.XOR, 12, 4);
        builder.wire(16, 6, 22, 6, 22, 4);
        builder.ledAt(21, 1, "Y");
        return builder.document;
    }

    /**
     * «Dividir la vista»: two switches into an XOR, then a NOT and an LED. The XOR sits in the middle of the circuit,
     * so the picture's zoomed-in pane (which shows the middle) shows it big.
     */
    static CircuitDocument splitView() {
        Builder builder = new Builder("Dividir la vista");
        builder.placeByPin(StandardComponentTypes.SWITCH, new GridPoint(4, 6), 0, ON, "A");
        builder.placeByPin(StandardComponentTypes.SWITCH, new GridPoint(4, 10), 0, ON, "B");
        builder.placeAt(StandardComponentTypes.XOR, 9, 6, "");
        builder.route(new GridPoint(4, 6), new GridPoint(9, 6));
        builder.route(new GridPoint(4, 10), new GridPoint(9, 10));
        builder.route(new GridPoint(13, 8), new GridPoint(15, 8));
        Component inverter = builder.placeByPin(StandardComponentTypes.BUFFER, new GridPoint(15, 8), 0,
                Map.of(StandardComponentTypes.NEGATE, true), "");
        builder.ledAfter(builder.pin(inverter, 1), 2, "Y");
        return builder.document;
    }

    /**
     * «Colocar varias seguidas»: four switches whose wires end where a LED turned with {@code edit.rotateClockwise}
     * fits; before, the first LED is placed; after, Mayús+clic placed the other three.
     */
    private static CircuitDocument placeSeveral(int leds) {
        Builder builder = new Builder("Colocar varias seguidas");
        for (int row = 0; row < 4; row++) {
            int pinRow = 2 + row * 3;
            builder.switchAt(2, pinRow - 1, "", row % 2 == 0);
            builder.wire(6, pinRow, 12, pinRow);
            if (row < leds) {
                builder.ledTurnedAt(12, pinRow);
            }
        }
        return builder.document;
    }

    /**
     * «Espejar»: a clock and an enable switch on a 4-bit counter, its count leaving by a wire; after, the whole group
     * mirrored left to right with {@code edit.mirrorHorizontal}, as the command does it: the pins and wires on the
     * other side, every text still readable.
     */
    private static CircuitDocument mirrorParts(boolean mirrored) {
        Builder builder = new Builder("Espejar piezas");
        builder.counterAt(10, 3);
        builder.placeByPin(StandardComponentTypes.CLOCK, new GridPoint(10, 14), 0, NO_PARAMETERS, "");
        builder.wire(10, 14, 20, 14, 20, 10);
        builder.switchAt(2, 12, "EN", true);
        builder.wire(6, 13, 16, 13, 16, 10);
        builder.wire(22, 5, 26, 5);
        if (mirrored) {
            List<ElementId> everything = builder.document.elements().stream().map(DocumentElement::id).toList();
            new MirrorElementsCommand(everything, MirrorElementsCommand.Direction.HORIZONTAL, builder.registry)
                    .apply(builder.document);
        }
        return builder.document;
    }

    /**
     * «Deslizar un cable de costado»: a switch, a NOT and an LED, the wire between the first two going around a
     * vertical stretch at {@code stretchX}, which Alt+drag slides sideways (8 before, 12 after).
     */
    private static CircuitDocument slideWire(int stretchX) {
        Builder builder = new Builder("Deslizar un cable de costado");
        builder.switchAt(2, 3, "A", true);
        builder.wire(6, 4, stretchX, 4, stretchX, 10, 16, 10);
        builder.not(16, 8);
        builder.wire(20, 10, 24, 10, 24, 8);
        builder.ledAt(23, 5, "Y");
        return builder.document;
    }

    /** «Túneles»: a switch on a tunnel's entrance far from an exit that feeds an LED: no wire between. */
    private static CircuitDocument tunnels() {
        Builder builder = new Builder("Túneles");
        builder.switchAt(2, 3, "A", true);
        builder.wire(6, 4, 9, 4);
        builder.tunnel(StandardComponentTypes.TUNNEL_ENTRANCE, new GridPoint(9, 4), "A");
        builder.tunnel(StandardComponentTypes.TUNNEL_EXIT, new GridPoint(22, 14), "A");
        builder.wire(22, 14, 28, 14, 28, 12);
        builder.ledAt(27, 9, "Y");
        return builder.document;
    }

    /**
     * «Ver todo y la selección»: a half adder and, far to its right, a lone chain: the zoom that shows both (or just
     * the half adder, the selection) is what the tip is about.
     */
    private static CircuitDocument zoomToFit() {
        Builder builder = new Builder("Ver todo y la selección");
        builder.halfAdder(0);
        builder.switchAt(46, 4, "", true);
        builder.wire(50, 5, 54, 5);
        builder.not(54, 3);
        builder.wire(58, 5, 62, 5, 62, 3);
        builder.ledAt(61, 0, "");
        return builder.document;
    }

    /**
     * «Mover con las flechas»: an AND whose wires jog because it sits one grid step too low; after, ↑ moved it one
     * step (the gate's top at {@code gateTop}: 5 before, 4 after) and the wires run straight.
     */
    private static CircuitDocument arrowKeys(int gateTop) {
        Builder builder = new Builder("Mover con las flechas");
        builder.switchAt(2, 3, "A", true);
        builder.switchAt(2, 7, "B", true);
        builder.gate(StandardComponentTypes.AND, 12, gateTop);
        int offset = gateTop - 4;
        if (offset == 0) {
            builder.wire(6, 4, 12, 4);
            builder.wire(6, 8, 12, 8);
        } else {
            builder.wire(6, 4, 9, 4, 9, 4 + offset, 12, 4 + offset);
            builder.wire(6, 8, 9, 8, 9, 8 + offset, 12, 8 + offset);
        }
        builder.wire(16, 6 + offset, 22, 6 + offset, 22, 4);
        builder.ledAt(21, 1, "");
        return builder.document;
    }

    /**
     * «Editar el texto en el lugar»: a switch and an LED labelled {@code label}, for «Probarlo» to rename it (the
     * picture is a capture).
     */
    private static CircuitDocument editInPlace(String label) {
        Builder builder = new Builder("Editar el texto en el lugar");
        builder.switchAt(2, 3, "A", true);
        builder.wire(6, 4, 14, 4);
        builder.ledAt(13, 1, label);
        return builder.document;
    }

    /**
     * «Marcos»: two switches into an XOR and an LED, with a titled frame around just the XOR, with air on every side:
     * the inputs and the LED stay outside, and only the wires going sideways cross its border (none the title bar).
     */
    private static CircuitDocument frameSelection() {
        Builder builder = new Builder("Marcos");
        builder.switchAt(2, 3, "A", true);
        builder.switchAt(2, 7, "B", false);
        builder.wire(6, 4, 12, 4);
        builder.wire(6, 8, 12, 8);
        builder.gate(StandardComponentTypes.XOR, 12, 4);
        builder.wire(16, 6, 22, 6);
        builder.ledTurnedAt(22, 6);
        builder.document.add(new Frame(builder.document.newFrameId(), new GridPoint(9, 1), 11, 9, "A + B",
                FrameTint.NONE, false));
        return builder.document;
    }

    /**
     * «Máquinas de estado»: a clock, a reset, a button and the machine with one lamp, with neutral names like the other
     * tips (RST, CLK, B, L; the machine «FSM», its states OFF and ON) so it reads the same in any language. The machine
     * toggles its lamp on every press of the button (a Moore machine of two states), and is no example of the menu.
     */
    private static CircuitDocument stateMachine() {
        return stateMachineCircuit(false);
    }

    /**
     * «Pasa tu máquina a flip-flops y compuertas», after: {@link #stateMachine} with the machine's part replaced by
     * the component «Convertir a circuito…» builds from it (Gray code, D flip-flops): the same pins, in the same
     * places, so every wire stays.
     */
    private static CircuitDocument stateMachineConverted() {
        return stateMachineCircuit(true);
    }

    private static CircuitDocument stateMachineCircuit(boolean converted) {
        Builder builder = new Builder("Máquinas de estado");
        StateMachine machine = toggleMachine();
        String machineId = "fsm";
        ComponentDefinition definition = MachineDefinitions.create(machineId, "FSM").withMachine(machine);
        String partId = machineId;
        if (converted) {
            partId = "fsm-circuit";
            definition = MachineConversion.build(machine,
                    MachineConversion.plan(machine, ConversionOptions.DEFAULTS), partId, "FSM · circuit", "FSM",
                    builder.registry).root();
        }
        builder.document.putDefinition(definition);
        Component part = builder.placeAt(SubcircuitTypes.typeIdOf(partId), 30, 10, "");
        // pinout: B 0, RST 1, CLK 2, L 3
        builder.placeByPin(StandardComponentTypes.SWITCH, new GridPoint(18, 6), 0, OFF, "B");
        builder.route(new GridPoint(18, 6), new GridPoint(24, 6), new GridPoint(24, 12), builder.pin(part, 0));
        builder.placeByPin(StandardComponentTypes.SWITCH, new GridPoint(18, 14), 0, OFF, "RST");
        builder.route(new GridPoint(18, 14), builder.pin(part, 1));
        builder.placeByPin(StandardComponentTypes.CLOCK, new GridPoint(18, 22), 0,
                Map.of("time-up", 1000, "time-down", 1000), "CLK");
        builder.route(new GridPoint(18, 22), new GridPoint(26, 22), new GridPoint(26, 16), builder.pin(part, 2));
        builder.placeByPin(StandardComponentTypes.LED, new GridPoint(54, 12), 0, Map.of("color", "green"), "L");
        builder.route(builder.pin(part, 3), new GridPoint(54, 12));
        return builder.document;
    }

    /** OFF -B-> ON -B-> OFF, staying put without B; L lit in ON. */
    private static StateMachine toggleMachine() {
        List<MachineState> states = List.of(
                new MachineState("off", "OFF", new DiagramPoint(0, 0), List.of()),
                new MachineState("on", "ON", new DiagramPoint(260, 0), List.of(new OutputAssignment("L", true))));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t1", "off", "on", "B", List.of()),
                new MachineTransition("t2", "off", "off", "B'", List.of(), Optional.of(LoopSide.TOP)),
                new MachineTransition("t3", "on", "off", "B", List.of()),
                new MachineTransition("t4", "on", "on", "B'", List.of(), Optional.of(LoopSide.TOP)));
        return new StateMachine(states, transitions, Optional.of("off"), List.of("B"), List.of("L"), false, false,
                StateMachine.EDGE_FALLING, List.of());
    }

    /** «Notas adhesivas»: a switch, a NOT and an LED with a yellow note beside them. */
    private static CircuitDocument stickyNote() {
        Builder builder = new Builder("Notas adhesivas");
        builder.switchAt(2, 5, "A", true);
        builder.wire(6, 6, 8, 6);
        builder.not(8, 4);
        builder.wire(12, 6, 16, 6, 16, 4);
        builder.ledAt(15, 1, "Y");
        builder.document.add(new StickyNote(builder.document.newStickyNoteId(), new GridPoint(22, 1), 8, 6,
                StickyColor.YELLOW, new StickyText("A = 1"), false));
        return builder.document;
    }

    /**
     * «Buses y selector de bits»: an 8-bit Constante (0xA5) on a bus into a bit selector, a 3-bit Constante picking
     * group 2, and the LED that shows that bit (a 1, so it is lit).
     */
    private static CircuitDocument bitSelector() {
        Builder builder = new Builder("Buses y selector de bits");
        builder.constant(new GridPoint(6, 6), 8, "0xA5", Map.of());
        builder.wire(6, 6, 12, 6);
        builder.placeByPin(WiringTypes.BIT_SELECTOR, new GridPoint(12, 6), 0, NO_PARAMETERS, "");
        builder.constant(new GridPoint(10, 12), 3, "2", Map.of());
        builder.wire(10, 12, 15, 12, 15, 9);
        builder.wire(18, 6, 24, 6, 24, 4);
        builder.ledAt(23, 1, "");
        return builder.document;
    }

    /** «El ancho sigue al bus»: an 8-bit Constante wired to an LED that took its 8 bits, as the wire joined them. */
    private static CircuitDocument widthFollows() {
        Builder builder = new Builder("El ancho sigue al bus");
        builder.constant(new GridPoint(8, 6), 8, "0x2A", Map.of());
        builder.wire(8, 6, 12, 6);
        builder.placeByPin(StandardComponentTypes.LED, new GridPoint(12, 6), 0,
                Map.of(StandardComponentTypes.WIDTH, 8), "");
        return builder.document;
    }

    /**
     * «Separador y unión de bus»: a 4-bit Constante, a splitter two squares from its pin (where «Agregar separador de
     * bus» puts it) and one LED on each bit, fanned out so the wires do not cross.
     */
    private static CircuitDocument busSplitter() {
        Builder builder = new Builder("Separador y unión de bus");
        builder.constant(new GridPoint(4, 8), 4, "0b0110", Map.of());
        builder.wire(4, 8, 6, 8);
        builder.placeByPin(StandardComponentTypes.BUS_SPLITTER, new GridPoint(6, 8), 0,
                Map.of(StandardComponentTypes.WIDTH, 4), "");
        for (int bit = 0; bit < 4; bit++) {
            int pinRow = 9 + bit;
            int ledRow = 9 + bit * 3;
            int turnX = 9 + (3 - bit);
            if (bit == 0) {
                builder.wire(8, pinRow, 16, pinRow);
            } else {
                builder.wire(8, pinRow, turnX, pinRow, turnX, ledRow, 16, ledRow);
            }
            builder.ledTurnedAt(16, ledRow);
        }
        return builder.document;
    }

    /** «Mostrar como»: one 8-bit Constante (65) on four output pins: binary, hexadecimal, decimal and character. */
    private static CircuitDocument showAs() {
        Builder builder = new Builder("Mostrar como");
        builder.constant(new GridPoint(8, 8), 8, "65", Map.of());
        String[] formats = {ConstantValue.BINARY, ConstantValue.HEX, ConstantValue.DECIMAL, ConstantValue.ASCII};
        builder.wire(8, 8, 14, 8, 14, 3, 14, 15);
        for (int row = 0; row < formats.length; row++) {
            int y = 3 + row * 4;
            builder.wire(14, y, 18, y);
            builder.placeByPin(InterfacePins.OUTPUT_PIN, new GridPoint(18, y), 0,
                    Map.of(StandardComponentTypes.WIDTH, 8, ConstantValue.FORMAT, formats[row]), "");
        }
        return builder.document;
    }

    /** «Paso a paso»: a switch and three NOTs in a row on an LED, a gate for each step of the signal. */
    private static CircuitDocument stepByStep() {
        Builder builder = new Builder("Paso a paso");
        builder.switchAt(2, 5, "A", true);
        builder.wire(6, 6, 8, 6);
        builder.not(8, 4);
        builder.wire(12, 6, 14, 6);
        builder.not(14, 4);
        builder.wire(18, 6, 20, 6);
        builder.not(20, 4);
        builder.wire(24, 6, 28, 6, 28, 4);
        builder.ledAt(27, 1, "Y");
        return builder.document;
    }

    /** «Reiniciar»: a clock on a 4-bit counter, held on by a switch that stays on after a restart. */
    private static CircuitDocument restart() {
        Builder builder = new Builder("Reiniciar sin tocar los interruptores");
        builder.counterAt(10, 3);
        builder.placeByPin(StandardComponentTypes.CLOCK, new GridPoint(10, 14), 0, NO_PARAMETERS, "");
        builder.wire(10, 14, 20, 14, 20, 10);
        builder.switchAt(2, 12, "EN", true);
        builder.wire(6, 13, 16, 13, 16, 10);
        return builder.document;
    }

    /** «Punto de parada»: a clock and a 4-bit counter whose count goes to a breakpoint set to 9. */
    private static CircuitDocument breakpoint() {
        Builder builder = new Builder("Punto de parada");
        builder.counterAt(4, 3);
        builder.placeByPin(StandardComponentTypes.CLOCK, new GridPoint(4, 14), 0, NO_PARAMETERS, "");
        builder.wire(4, 14, 14, 14, 14, 10);
        builder.wire(16, 5, 22, 5);
        builder.placeByPin(BreakpointTypes.BREAKPOINT, new GridPoint(22, 5), 0,
                Map.of(StandardComponentTypes.WIDTH, 4, StandardComponentTypes.VALUE, "9"), "");
        return builder.document;
    }

    /** «Volver atrás»: a clock on a 4-bit counter, to step forward a few events and go back with F4. */
    private static CircuitDocument rewind() {
        Builder builder = new Builder("Volver atrás");
        builder.counterAt(10, 3);
        builder.placeByPin(StandardComponentTypes.CLOCK, new GridPoint(10, 14), 0, NO_PARAMETERS, "");
        builder.wire(10, 14, 20, 14, 20, 10);
        return builder.document;
    }

    /** «Arrastra la línea roja»: the same clock and counter, with their waves already in the panel to drag over. */
    private static CircuitDocument dragNow() {
        Builder builder = new Builder("Arrastra la línea roja");
        builder.counterAt(10, 3);
        Component clock = builder.placeByPin(StandardComponentTypes.CLOCK, new GridPoint(10, 14), 0, NO_PARAMETERS, "");
        builder.wire(10, 14, 20, 14, 20, 10);
        Component counter = builder.document.components().stream()
                .filter(candidate -> candidate.typeId().equals(StandardComponentTypes.COUNTER)).findFirst()
                .orElseThrow();
        builder.document.setProbes(List.of(
                new Probe("p1", new ProbeTarget.PinTarget(clock.id(), 0), "reloj"),
                new Probe("p2", new ProbeTarget.PinTarget(counter.id(), 5), "cuenta")));
        return builder.document;
    }

    /** «Un circuito que sigue solo»: a clock and a counter, something to leave counting behind another tab. */
    private static CircuitDocument runsAlone() {
        Builder builder = new Builder("Un circuito que sigue solo");
        builder.counterAt(10, 3);
        builder.placeByPin(StandardComponentTypes.CLOCK, new GridPoint(10, 14), 0, NO_PARAMETERS, "");
        builder.wire(10, 14, 20, 14, 20, 10);
        builder.text(10, 17, "Prueba: cambia de pestaña y haz clic en el ⏸ de esta");
        return builder.document;
    }

    /** «Salta hasta que cambie un cable»: a clock and a 4-bit counter whose carry, the wire «Lleno», changes rarely. */
    private static CircuitDocument wireChange() {
        Builder builder = new Builder("Salta hasta que cambie un cable");
        builder.counterAt(10, 3);
        builder.placeByPin(StandardComponentTypes.CLOCK, new GridPoint(10, 14), 0, NO_PARAMETERS, "");
        builder.wire(10, 14, 20, 14, 20, 10);
        builder.wire(22, 8, 26, 8, 26, 5);
        builder.ledAt(25, 2, "Lleno");
        builder.text(10, 17, "Prueba: clic derecho en el cable de «Lleno»");
        return builder.document;
    }

    /**
     * «Mira una CPU pensar»: a Núcleo Game Boy and a ROM holding INC A / JR back, on one clock: A counts up in the
     * core's panel while the bus lines move.
     */
    private static CircuitDocument gameBoyCore() {
        return coreRunning("Mira una CPU pensar", "@0 3C 18 FD",
                "Prueba: el programa de la ROM es INC A y volver: mira subir A en el panel del núcleo");
    }

    /** «Avanza de a una instrucción»: the same parts with instructions of different lengths (INC A, LD B,A, JR). */
    private static CircuitDocument instructionStep() {
        return coreRunning("Avanza de a una instrucción", "@0 3C 47 18 FC",
                "Prueba: pausa con ⏸ y avanza con ▶| en el núcleo, de a una instrucción");
    }

    /** «Un Game Boy con una sola pieza»: the DMG-CPU with its clock, the four blocks in the rows of its face. */
    private static CircuitDocument dmgCpu() {
        Builder builder = new Builder("Un Game Boy con una sola pieza");
        builder.placeByPin(StandardComponentTypes.CLOCK, new GridPoint(6, 6), 0, NO_PARAMETERS, "Reloj");
        builder.placeByPin(StandardComponentTypes.DMG_CPU, new GridPoint(10, 6), 0, NO_PARAMETERS, "");
        builder.wire(6, 6, 10, 6);
        return builder.document;
    }

    /** «Abre una CPU hasta sus compuertas»: one bit of the ALU, as it is inside the example «Game Boy por dentro». */
    private static CircuitDocument gameBoyInside() {
        ComponentDefinition bit = gameBoyInsideExample().definition(ONE_BIT_ID).orElseThrow();
        CircuitDocument document = new CircuitDocument();
        document.setName("One bit");
        // without its paragraph: a tip's picture has as little text as possible
        bit.body().elements().stream().filter(element -> !(element instanceof TextLabel)).forEach(document::add);
        return document;
    }

    private static CircuitDocument gameBoyInsideExample() {
        try {
            return BundledExamples.open("game-boy-por-dentro", StandardComponentTypes.registry());
        } catch (CircuitFormatException exception) {
            throw new IllegalStateException("The bundled example does not open", exception);
        }
    }

    /** A Núcleo Game Boy running the ROM's {@code program} on one clock. */
    private static CircuitDocument coreRunning(String name, String program, String invitation) {
        Builder builder = new Builder(name);
        builder.placeByPin(StandardComponentTypes.CLOCK, new GridPoint(6, 6), 0, NO_PARAMETERS, "Reloj");
        builder.placeByPin(StandardComponentTypes.GAME_BOY_CORE, new GridPoint(10, 6), 0, NO_PARAMETERS, "Núcleo");
        builder.placeByPin(StandardComponentTypes.ROM, new GridPoint(80, 6), 0,
                Map.of(MemoryTypes.WORDS, "65536", MemoryTypes.CONTENTS, program), "ROM");
        builder.wire(6, 6, 10, 6);
        builder.wire(68, 6, 80, 6);
        builder.wire(94, 6, 98, 6, 98, 40, 6, 40, 6, 20, 10, 20);
        builder.text(10, 44, invitation);
        return builder.document;
    }

    /**
     * «Arma un computador con un 6502»: the CPU, a ROM holding INC A / BRA back and the 1 of the inputs nobody uses: A
     * counts up in the CPU's panel while the bus lines move.
     */
    private static CircuitDocument cpu6502() {
        Builder builder = new Builder("Arma un computador con un 6502");
        builder.placeByPin(StandardComponentTypes.CLOCK, new GridPoint(6, 6), 0, NO_PARAMETERS, "Reloj");
        builder.placeByPin(StandardComponentTypes.CONSTANT, new GridPoint(4, 12), 0,
                Map.of(StandardComponentTypes.WIDTH, 1, "value", "1"), "");
        builder.placeByPin(StandardComponentTypes.CPU_6502, new GridPoint(10, 6), 0, NO_PARAMETERS, "CPU");
        builder.placeByPin(StandardComponentTypes.ROM, new GridPoint(80, 6), 0, Map.of(MemoryTypes.WORDS, "65536",
                MemoryTypes.CONTENTS, "@8000 1A 80 FD @FFFC 00 80"), "ROM");
        builder.wire(6, 6, 10, 6);
        builder.wire(4, 12, 10, 12);
        builder.wire(8, 12, 8, 28, 10, 28);
        builder.wire(8, 18, 10, 18);
        builder.wire(8, 23, 10, 23);
        builder.wire(68, 6, 80, 6);
        builder.wire(68, 12, 72, 12, 72, 20, 98, 20, 98, 6, 94, 6);
        builder.text(10, 46, "Prueba: el programa de la ROM es INC A y volver: mira subir A en el panel de la CPU");
        return builder.document;
    }

    /**
     * «Corre Linux en tu circuito»: the CPU and a ROM holding addi a0,a0,1 / jal zero back to it: a0 counts up in the
     * CPU's panel. The whole computer, and Linux, are in its example.
     */
    private static CircuitDocument riscvCore() {
        Builder builder = new Builder("Corre Linux en tu circuito");
        builder.placeByPin(StandardComponentTypes.CLOCK, new GridPoint(6, 6), 0, NO_PARAMETERS, "Reloj");
        builder.placeByPin(StandardComponentTypes.PUSH_BUTTON, new GridPoint(8, 15), 0, NO_PARAMETERS, "Reset");
        builder.placeByPin(StandardComponentTypes.RISCV_CORE, new GridPoint(10, 6), 0, NO_PARAMETERS, "CPU");
        builder.placeByPin(StandardComponentTypes.BUS_SPLITTER, new GridPoint(90, 6), 0,
                Map.of(StandardComponentTypes.WIDTH, 32, "groups", "2-7"), "");
        builder.placeByPin(StandardComponentTypes.ROM, new GridPoint(98, 7), 0, Map.of(MemoryTypes.WORDS, "64",
                StandardComponentTypes.WIDTH, 32, MemoryTypes.CONTENTS, "@0 150513 FFDFF06F"), "ROM");
        builder.wire(6, 6, 10, 6);
        builder.wire(8, 15, 10, 15);
        builder.wire(86, 6, 90, 6);
        builder.wire(93, 7, 98, 7);
        builder.wire(116, 7, 120, 7, 120, 56, 0, 56, 0, 23, 10, 23);
        builder.text(10, 60, "Prueba: el programa de la ROM suma 1 a a0 y vuelve: mira subir a0 en el panel de la CPU");
        return builder.document;
    }

    /** «Cortocircuitos»: two switches, one on and one off, push the same wire: red, a halo on each pin. */
    private static CircuitDocument shortCircuit() {
        Builder builder = new Builder("Cortocircuitos");
        builder.switchAt(2, 3, "A", true);
        builder.switchAt(2, 9, "B", false);
        builder.wire(6, 4, 12, 4, 12, 10, 6, 10);
        return builder.document;
    }

    /** «Tabla de verdad»: the half adder, a combinational circuit for «Probarlo» to open the table of. */
    private static CircuitDocument truthTable() {
        Builder builder = new Builder("Tabla de verdad");
        builder.halfAdder(0);
        return builder.document;
    }

    /** «Circuito desde expresiones»: the expression typed in the window, as a text, under the XOR it builds. */
    private static CircuitDocument circuitFromExpressions() {
        Builder builder = new Builder("Circuito desde expresiones");
        builder.switchAt(2, 3, "A", true);
        builder.switchAt(2, 7, "B", false);
        builder.wire(6, 4, 12, 4);
        builder.wire(6, 8, 12, 8);
        builder.gate(StandardComponentTypes.XOR, 12, 4);
        builder.wire(16, 6, 20, 6, 20, 4);
        builder.ledAt(19, 1, "S");
        builder.text(9, 12, "S = A ^ B");
        return builder.document;
    }

    /** «Resaltar la red»: two switches into an AND whose output goes to an LED and, through a branch, to a NOT. */
    private static CircuitDocument highlightNet() {
        Builder builder = new Builder("Resaltar la red");
        builder.switchAt(2, 3, "A", true);
        builder.switchAt(2, 7, "B", true);
        builder.wire(6, 4, 12, 4);
        builder.wire(6, 8, 12, 8);
        builder.gate(StandardComponentTypes.AND, 12, 4);
        builder.wire(16, 6, 20, 6, 20, 4);
        builder.ledAt(19, 1, "S");
        builder.wire(18, 6, 18, 12, 20, 12);
        builder.not(20, 10);
        builder.wire(24, 12, 28, 12, 28, 10);
        builder.ledAt(27, 7, "N");
        return builder.document;
    }
}
