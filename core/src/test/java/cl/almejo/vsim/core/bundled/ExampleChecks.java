package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.bundled.sm83.GameBoyInsideExample;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Frame;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.netlist.Net;
import cl.almejo.vsim.core.netlist.Netlist;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.simulation.GameBoyCartridgeProblem;

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The checks every bundled example passes (spec M6.1 §3.3), learned from an audit of hand-drawn examples whose wires
 * shorted switches together: the nets are exactly the joins the builder meant ({@link CircuitBuilder#link}), nothing
 * is shorted, mismatched, dangling or left unconnected, no wire runs over a pin, a body or another wire, no two pins
 * share a point, and no text covers a component, a wire or another text. Texts are measured like the UI's
 * {@code LabelLayout} (10 px sans serif, 8 px per grid unit, a component label 3 px above an upright body or left of a
 * sideways one) with a safety margin, since fonts differ a little between machines. Test code only: {@code core}'s
 * main sources never touch AWT ({@code ArchitectureTest} scans {@code src/main/java}).
 */
public final class ExampleChecks {

    private static final Font FONT = new Font(Font.SANS_SERIF, Font.PLAIN, 10);
    private static final FontRenderContext RENDER_CONTEXT = new FontRenderContext(null, true, true);
    private static final double PIXELS_PER_UNIT = GridPoint.PIXELS_PER_UNIT;
    private static final double LABEL_GAP = 3 / PIXELS_PER_UNIT;
    /** Fonts differ a little between machines: texts are measured 10 % wider plus this margin on every side. */
    private static final double TEXT_MARGIN = 0.1;
    /**
     * The ascent and descent of {@link #FONT} in pixels with DejaVu Sans, the font the examples were laid out with.
     * Fixed, not asked of the font: each system's adds its own air around the letters, and these checks look for
     * letters on top of things.
     */
    private static final double LINE_HEIGHT = 11.64;
    /** Half the width of a drawn wire, in grid units, for the text checks. */
    private static final double WIRE_HALF_WIDTH = 0.2;

    /**
     * The block control inputs that may stay unconnected because they take a rest value (spec M7 §2.1: Cin = 0,
     * EN = 1, CLR = LD = 0, the D of a counter that never loads, a ROM's CS = 1, a Terminal's or Teclado's CLR = 0, a
     * Game Boy core's IRQ and DMA = 0, a RISC-V's EXT = 0), by block type and pin name, and the 7-segment
     * displays' bus input (the examples feed their displays bit by bit). Any other input alone on its net is a problem.
     */
    private static final Map<String, Set<String>> RESTING_PINS = Map.ofEntries(
            Map.entry(StandardComponentTypes.ADDER, Set.of("Cin")),
            Map.entry(StandardComponentTypes.DECODER, Set.of("EN")),
            Map.entry(StandardComponentTypes.REGISTER, Set.of("EN", "CLR")),
            Map.entry(StandardComponentTypes.COUNTER, Set.of("D", "LD", "EN", "CLR")),
            Map.entry(StandardComponentTypes.ROM, Set.of("CS")),
            Map.entry(StandardComponentTypes.RAM, Set.of("CS")),
            Map.entry(StandardComponentTypes.TERMINAL, Set.of("CLR")),
            Map.entry(StandardComponentTypes.PIXEL_SCREEN, Set.of("WE", "CLR", "INI")),
            Map.entry(StandardComponentTypes.KEYBOARD, Set.of("CLR")),
            Map.entry(StandardComponentTypes.GAME_BOY_CORE, Set.of("IRQ", "DMA")),
            Map.entry(StandardComponentTypes.RISCV_CORE, Set.of("EXT")),
            Map.entry(StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY, Set.of(StandardComponentTypes.DISPLAY_BUS_PIN)),
            Map.entry(StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY_DOUBLE,
                    Set.of(StandardComponentTypes.DISPLAY_BUS_PIN)));

    /**
     * The outputs that let the bus go (Z): the 6502's D, what each Game Boy chip answers on the core's DI, and A and
     * RD, which the core (also the one made of parts) releases while the video copies its sprites (DMA) and the video
     * then drives.
     */
    private static final Map<String, Set<String>> RELEASED_BUS_PINS = Map.of(
            GameBoyInsideExample.PROCESSOR_TYPE, Set.of("A", "RD"),
            StandardComponentTypes.CPU_6502, Set.of("D"),
            StandardComponentTypes.GAME_BOY_CORE, Set.of("A", "RD"),
            StandardComponentTypes.GAME_BOY_VIDEO, Set.of("A", "RD", "DI"),
            StandardComponentTypes.GAME_BOY_SYSTEM, Set.of("DI"),
            StandardComponentTypes.GAME_BOY_SOUND, Set.of("DI"),
            StandardComponentTypes.GAME_BOY_CARTRIDGE, Set.of("DI"));

    private ExampleChecks() {
    }

    /** A bundled example: wired and drawn cleanly, with a title, a «Prueba: …» line and every input, output and block
     * named. */
    public static void assertExample(CircuitBuilder builder) {
        List<String> problems = new ArrayList<>(wiringProblems(builder));
        problems.addAll(explanationProblems(builder));
        assertThat(problems).as("problems of «%s»", builder.document().name()).isEmpty();
    }

    /** The body of a user component (inside an example): wired and drawn cleanly, no title needed. */
    public static void assertCleanBody(CircuitBuilder builder) {
        assertThat(wiringProblems(builder)).as("problems of the body «%s»", builder.document().name()).isEmpty();
    }

    /** A console without a game: its only problem is the cartridge that has no image. */
    public static void assertOnlyTheCartridgeIsMissing(ExampleSimulation simulation) {
        assertThat(simulation.engine().snapshot().failure()).isEmpty();
        assertThat(simulation.engine().snapshot().problems()).singleElement()
                .isInstanceOfSatisfying(GameBoyCartridgeProblem.class, problem -> assertThat(problem.cause())
                        .isEqualTo(GameBoyCartridgeProblem.Cause.NO_IMAGE));
    }

    /** Every wiring, geometry and overlap problem of the builder's document, as readable lines. */
    public static List<String> wiringProblems(CircuitBuilder builder) {
        CircuitDocument document = builder.document();
        ComponentTypeRegistry registry = builder.registry();
        Netlist netlist = new NetlistCompiler(registry).compile(document);
        List<String> problems = new ArrayList<>();
        intendedJoins(builder, registry, netlist, problems);
        problems.addAll(layoutProblems(document, registry, netlist));
        return problems;
    }

    /**
     * The checks that need no list of intended joins (used on generated circuits, whose meaning the caller checks
     * with a truth table): shorts, mismatches, unconnected inputs, wires over pins, bodies or wires, pins on pins,
     * loose wire ends and covered texts.
     */
    public static List<String> layoutProblems(CircuitDocument document, ComponentTypeRegistry registry) {
        return layoutProblems(document, registry, new NetlistCompiler(registry).compile(document));
    }

    private static List<String> layoutProblems(CircuitDocument document, ComponentTypeRegistry registry,
                                               Netlist netlist) {
        List<String> problems = new ArrayList<>();
        drivers(document, registry, netlist, problems);
        wiresOverPins(document, registry, problems);
        pinsOnPins(document, registry, problems);
        wireEnds(document, registry, problems);
        wiresOverWires(document, problems);
        wiresThroughBodies(document, registry, problems);
        textOverlaps(document, registry, problems);
        frameEdges(document, registry, problems);
        return problems;
    }

    /** A free text equal to the name (the title), one starting with «Prueba: », and a label on every input/output
     * and block. */
    public static List<String> explanationProblems(CircuitBuilder builder) {
        CircuitDocument document = builder.document();
        List<String> problems = new ArrayList<>();
        if (document.labels().stream().noneMatch(label -> label.text().equals(document.name()))) {
            problems.add("no title: a free text equal to «" + document.name() + "»");
        }
        if (document.labels().stream().noneMatch(label -> label.text().startsWith("Prueba: "))) {
            problems.add("no «Prueba: …» text");
        }
        Set<String> named = Set.of(StandardComponentTypes.SWITCH, StandardComponentTypes.LED,
                StandardComponentTypes.CLOCK, StandardComponentTypes.INPUT_PIN, StandardComponentTypes.OUTPUT_PIN,
                StandardComponentTypes.ADDER, StandardComponentTypes.ALU, StandardComponentTypes.COMPARATOR,
                StandardComponentTypes.MUX, StandardComponentTypes.DECODER, StandardComponentTypes.REGISTER,
                StandardComponentTypes.COUNTER, StandardComponentTypes.ROM);
        for (Component component : document.components()) {
            if (named.contains(component.typeId()) && component.label().isBlank()
                    && !adderWithWiredCarry(builder, component)) {
                problems.add(component.typeId() + " " + component.id().value() + " has no label");
            }
        }
        return problems;
    }

    /**
     * An adder whose Cin is wired may go without a label: the label sits over its top edge, right on that wire. A free
     * text near it names it instead.
     */
    private static boolean adderWithWiredCarry(CircuitBuilder builder, Component component) {
        if (!StandardComponentTypes.ADDER.equals(component.typeId())) {
            return false;
        }
        GridPoint carry = builder.pin(component, 2);
        return builder.document().wires().stream()
                .anyMatch(wire -> wire.start().equals(carry) || wire.end().equals(carry));
    }

    private static void intendedJoins(CircuitBuilder builder, ComponentTypeRegistry registry, Netlist netlist,
                                      List<String> problems) {
        Map<PinRef, Set<PinRef>> expected = new HashMap<>();
        for (Component component : builder.document().components()) {
            for (int pinIndex = 0; pinIndex < registry.typeOf(component).pinCount(); pinIndex++) {
                PinRef pin = new PinRef(component.id(), pinIndex);
                expected.put(pin, new HashSet<>(Set.of(pin)));
            }
        }
        for (List<PinRef> link : builder.links()) {
            Set<PinRef> merged = new HashSet<>(expected.get(link.get(0)));
            merged.addAll(expected.get(link.get(1)));
            merged.forEach(pin -> expected.put(pin, merged));
        }
        Set<Set<PinRef>> wanted = new HashSet<>(expected.values());
        Set<Set<PinRef>> actual = new HashSet<>();
        for (Net net : netlist.nets()) {
            if (net.pins().isEmpty()) {
                problems.add("net " + net.id().value() + " joins no pin (a dangling wire)");
            } else {
                actual.add(new HashSet<>(net.pins()));
            }
        }
        for (Set<PinRef> net : actual) {
            if (!wanted.contains(net)) {
                problems.add("unintended net " + describe(builder.document(), net));
            }
        }
        for (Set<PinRef> net : wanted) {
            if (!actual.contains(net)) {
                problems.add("intended net missing " + describe(builder.document(), net));
            }
        }
    }

    private static void drivers(CircuitDocument document, ComponentTypeRegistry registry, Netlist netlist,
                                List<String> problems) {
        for (Net net : netlist.nets()) {
            if (net.widthMismatch()) {
                problems.add("width mismatch on " + describe(document, net.pins()));
            }
            long drivers = net.pins().stream().filter(pin -> spec(document, registry, pin).isDriver()).count();
            boolean hasInput = net.pins().stream().anyMatch(pin -> spec(document, registry, pin).isInput());
            if (drivers > 1 && !allSharedBusOutputs(document, registry, netlist, net)) {
                problems.add("short circuit: " + drivers + " drivers on " + describe(document, net.pins()));
            }
            if (hasInput && drivers == 0 && !isRestingPin(document, registry, net.pins())) {
                problems.add("unconnected input on " + describe(document, net.pins()));
            }
        }
    }

    /**
     * The outputs of memories that answer only with their chip select on may share a net, a ROM's and a RAM's Q on
     * the data bus of a CPU (the others are in Z), when each memory's CS is wired to a net with a driver of its own:
     * an unconnected CS counts as 1, and two memories on one signal are selected together, so both would be a
     * permanent short. Signals that overlap while being different nets are for the example's own run to catch.
     */
    private static boolean allSharedBusOutputs(CircuitDocument document, ComponentTypeRegistry registry,
                                               Netlist netlist, Net net) {
        List<PinRef> outputs = net.pins().stream().filter(pin -> spec(document, registry, pin).isDriver()).toList();
        List<PinRef> memories = outputs.stream().filter(pin -> !isReleasedBusPin(document, registry, pin)).toList();
        boolean allMemories = memories.stream().allMatch(pin -> {
            String typeId = document.component(pin.componentId()).orElseThrow().typeId();
            return (StandardComponentTypes.ROM.equals(typeId) || StandardComponentTypes.RAM.equals(typeId))
                    && Set.of("Q", "D").contains(spec(document, registry, pin).name());
        });
        if (!allMemories) {
            return false;
        }
        List<Optional<Net>> selects = memories.stream()
                .map(pin -> chipSelectNet(document, registry, netlist, pin)).toList();
        return selects.stream().allMatch(Optional::isPresent) && selects.stream().distinct().count() == memories.size();
    }

    /** A chip's output on a shared bus: it is in Z unless the chip is the one answering or driving. */
    private static boolean isReleasedBusPin(CircuitDocument document, ComponentTypeRegistry registry, PinRef pin) {
        String typeId = document.component(pin.componentId()).orElseThrow().typeId();
        return RELEASED_BUS_PINS.getOrDefault(typeId, Set.of()).contains(spec(document, registry, pin).name());
    }

    /** The net of the CS pin of the memory that {@code dataOutput} belongs to, when something drives it. */
    private static Optional<Net> chipSelectNet(CircuitDocument document, ComponentTypeRegistry registry,
                                               Netlist netlist, PinRef dataOutput) {
        Component memory = document.component(dataOutput.componentId()).orElseThrow();
        int selectPin = registry.typeOf(memory).pinIndexOf("CS").orElseThrow();
        PinRef select = new PinRef(memory.id(), selectPin);
        return netlist.nets().stream().filter(candidate -> candidate.pins().contains(select))
                .filter(candidate -> candidate.pins().stream()
                        .anyMatch(pin -> spec(document, registry, pin).isDriver()))
                .findFirst();
    }

    /** A lone block control input with a rest value ({@link #RESTING_PINS}). */
    private static boolean isRestingPin(CircuitDocument document, ComponentTypeRegistry registry,
                                        Set<PinRef> pins) {
        if (pins.size() != 1) {
            return false;
        }
        PinRef pin = pins.iterator().next();
        Component component = document.component(pin.componentId()).orElseThrow();
        return RESTING_PINS.getOrDefault(component.typeId(), Set.of())
                .contains(spec(document, registry, pin).name());
    }

    private static void wiresOverPins(CircuitDocument document, ComponentTypeRegistry registry,
                                      List<String> problems) {
        for (Wire wire : document.wires()) {
            for (Component component : document.components()) {
                ComponentType type = registry.typeOf(component);
                for (int pinIndex = 0; pinIndex < type.pinCount(); pinIndex++) {
                    GridPoint pin = type.pinLocation(component, pinIndex);
                    if (wire.contains(pin) && !pin.equals(wire.start()) && !pin.equals(wire.end())) {
                        problems.add("wire " + wire.id().value() + " runs over pin " + pinIndex + " of "
                                + name(component));
                    }
                }
            }
        }
    }

    private static void pinsOnPins(CircuitDocument document, ComponentTypeRegistry registry, List<String> problems) {
        Map<GridPoint, Component> owners = new HashMap<>();
        for (Component component : document.components()) {
            ComponentType type = registry.typeOf(component);
            for (int pinIndex = 0; pinIndex < type.pinCount(); pinIndex++) {
                Component previous = owners.putIfAbsent(type.pinLocation(component, pinIndex), component);
                if (previous != null && previous != component) {
                    problems.add("pins of " + name(previous) + " and " + name(component) + " share "
                            + type.pinLocation(component, pinIndex));
                }
            }
        }
    }

    private static void wireEnds(CircuitDocument document, ComponentTypeRegistry registry, List<String> problems) {
        Set<GridPoint> pins = new HashSet<>();
        for (Component component : document.components()) {
            ComponentType type = registry.typeOf(component);
            for (int pinIndex = 0; pinIndex < type.pinCount(); pinIndex++) {
                pins.add(type.pinLocation(component, pinIndex));
            }
        }
        for (Wire wire : document.wires()) {
            for (GridPoint end : List.of(wire.start(), wire.end())) {
                boolean touches = pins.contains(end) || document.wires().stream()
                        .anyMatch(other -> other != wire && other.contains(end));
                if (!touches) {
                    problems.add("wire " + wire.id().value() + " ends at " + end + " on nothing");
                }
            }
        }
    }

    private static void wiresOverWires(CircuitDocument document, List<String> problems) {
        List<Wire> wires = new ArrayList<>(document.wires());
        for (int first = 0; first < wires.size(); first++) {
            for (int second = first + 1; second < wires.size(); second++) {
                if (wires.get(first).overlapsCollinear(wires.get(second))) {
                    problems.add("wires " + wires.get(first).id().value() + " and " + wires.get(second).id().value()
                            + " overlap");
                }
            }
        }
    }

    private static void wiresThroughBodies(CircuitDocument document, ComponentTypeRegistry registry,
                                           List<String> problems) {
        for (Component component : document.components()) {
            Bounds body = registry.typeOf(component).bounds(component);
            for (Wire wire : document.wires()) {
                boolean inside = wire.isHorizontal()
                        ? wire.start().y() > body.y() && wire.start().y() < body.y() + body.height()
                        && wire.start().x() < body.x() + body.width() && wire.end().x() > body.x()
                        : wire.start().x() > body.x() && wire.start().x() < body.x() + body.width()
                        && wire.start().y() < body.y() + body.height() && wire.end().y() > body.y();
                if (inside) {
                    problems.add("wire " + wire.id().value() + " runs through the body of " + name(component));
                }
            }
        }
    }

    private static void textOverlaps(CircuitDocument document, ComponentTypeRegistry registry,
                                     List<String> problems) {
        List<Box> texts = new ArrayList<>();
        for (TextLabel label : document.labels()) {
            texts.add(freeText(label));
        }
        for (Component component : document.components()) {
            if (!component.label().isBlank()) {
                texts.add(componentLabel(component, registry.typeOf(component).bounds(component)));
            }
        }
        for (int first = 0; first < texts.size(); first++) {
            Box text = texts.get(first);
            for (int second = first + 1; second < texts.size(); second++) {
                if (text.overlaps(texts.get(second))) {
                    problems.add("text «" + text.name() + "» covers text «" + texts.get(second).name() + "»");
                }
            }
            for (Component component : document.components()) {
                Bounds body = registry.typeOf(component).bounds(component);
                if (text.overlaps(new Box("", body.x(), body.y(), body.width(), body.height()))) {
                    problems.add("text «" + text.name() + "» covers " + name(component));
                }
            }
            for (Wire wire : document.wires()) {
                Box stroke = new Box("", Math.min(wire.start().x(), wire.end().x()) - WIRE_HALF_WIDTH,
                        Math.min(wire.start().y(), wire.end().y()) - WIRE_HALF_WIDTH,
                        Math.abs(wire.end().x() - wire.start().x()) + 2 * WIRE_HALF_WIDTH,
                        Math.abs(wire.end().y() - wire.start().y()) + 2 * WIRE_HALF_WIDTH);
                if (text.overlaps(stroke)) {
                    problems.add("text «" + text.name() + "» covers wire " + wire.id().value());
                }
            }
        }
    }

    /**
     * No part and no text straddles the border of a frame: whatever touches a frame is wholly inside it (a part
     * sticking out would not move with its frame). A component's label counts with the part.
     */
    private static void frameEdges(CircuitDocument document, ComponentTypeRegistry registry, List<String> problems) {
        for (Frame frame : document.frames()) {
            Box inside = new Box("", frame.topLeft().x(), frame.topLeft().y(), frame.width(), frame.height());
            for (Component component : document.components()) {
                Bounds body = registry.typeOf(component).bounds(component);
                Box bodyBox = new Box("", body.x(), body.y(), body.width(), body.height());
                if (bodyBox.overlaps(inside) && !inside.contains(bodyBox)) {
                    problems.add(name(component) + " sticks out of frame «" + frame.title() + "»");
                } else if (bodyBox.overlaps(inside) && !component.label().isBlank()
                        && !inside.contains(componentLabel(component, body))) {
                    problems.add("label of " + name(component) + " sticks out of frame «" + frame.title() + "»");
                }
            }
            for (TextLabel label : document.labels()) {
                double width = Math.max(1, textWidth(label.text())) * 1.1;
                Box text = new Box(label.text(), label.position().x(), label.position().y(), width,
                        textHeight(label.text()));
                if (text.overlaps(inside) && !inside.contains(text) && !label.text().equals(document.name())) {
                    problems.add("text «" + label.text() + "» sticks out of frame «" + frame.title() + "» " + text);
                }
            }
        }
    }

    /** A text's box in grid units, with the safety margin. */
    private record Box(String name, double left, double top, double width, double height) {

        boolean overlaps(Box other) {
            return left < other.left + other.width && other.left < left + width
                    && top < other.top + other.height && other.top < top + height;
        }

        boolean contains(Box other) {
            return other.left >= left && other.left + other.width <= left + width
                    && other.top >= top && other.top + other.height <= top + height;
        }
    }

    private static Box freeText(TextLabel label) {
        double width = Math.max(1, textWidth(label.text()));
        return withMargin(label.text(), label.position().x(), label.position().y(), width, textHeight(label.text()));
    }

    private static Box componentLabel(Component component, Bounds body) {
        double width = textWidth(component.label());
        double height = textHeight(component.label());
        boolean sideways = component.rotation() == Rotation.R90 || component.rotation() == Rotation.R270;
        double left = sideways ? body.x() - LABEL_GAP - width : body.x() + body.width() / 2.0 - width / 2;
        double top = sideways ? body.y() + body.height() / 2.0 - height / 2 : body.y() - LABEL_GAP - height;
        return withMargin(component.label(), left, top, width, height);
    }

    private static Box withMargin(String text, double left, double top, double width, double height) {
        double wider = width * 1.1;
        return new Box(text, left - (wider - width) / 2 - TEXT_MARGIN, top - TEXT_MARGIN, wider + 2 * TEXT_MARGIN,
                height + 2 * TEXT_MARGIN);
    }

    /** The widest line of the text (a note may have several lines). */
    private static double textWidth(String text) {
        return text.lines().mapToDouble(line -> line.isEmpty() ? 0
                : FONT.getStringBounds(line, RENDER_CONTEXT).getWidth() / PIXELS_PER_UNIT).max().orElse(0);
    }

    /** One line's height times the number of lines of the text. */
    private static double textHeight(String text) {
        long lines = Math.max(1, text.lines().count());
        return lines * LINE_HEIGHT / PIXELS_PER_UNIT;
    }

    private static PinSpec spec(CircuitDocument document, ComponentTypeRegistry registry, PinRef pin) {
        return registry.typeOf(document.component(pin.componentId()).orElseThrow()).pin(pin.pinIndex());
    }

    private static String describe(CircuitDocument document, Set<PinRef> pins) {
        List<String> names = new ArrayList<>();
        for (PinRef pin : pins) {
            names.add(document.component(pin.componentId()).map(ExampleChecks::name).orElse("?") + "#"
                    + pin.pinIndex());
        }
        names.sort(null);
        return names.toString();
    }

    private static String name(Component component) {
        return component.typeId() + " " + component.id().value()
                + (component.label().isBlank() ? "" : " «" + component.label() + "»");
    }
}
