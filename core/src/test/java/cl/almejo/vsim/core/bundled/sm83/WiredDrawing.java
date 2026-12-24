package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TUNNEL_ENTRANCE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TUNNEL_EXIT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.component.standard.ConstantValue;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.StandardParameters;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Draws a sheet with its wires in sight: parts placed by their top-left corner and wires that run by the lanes they are
 * given, every one declared as an intended join. Only the clock and the clear reach the registers by tunnels.
 */
final class WiredDrawing {

    private static final int TUNNEL_WIRE = 2;
    private static final String REGISTER_CLEAR = "CLR";
    private static final String REGISTER_CLOCK = "CLK";

    /** One pin of a placed part. */
    record End(Component component, int pin) {
    }

    private final CircuitBuilder builder;
    /** The first tunnel of each name, the one the others are joined to. */
    private final Map<Net, Component> tunnels = new EnumMap<>(Net.class);

    WiredDrawing(String title) {
        builder = new CircuitBuilder(title);
    }

    CircuitBuilder builder() {
        return builder;
    }

    /** An input pin of the sheet whose wire starts at ({@code x}, {@code y}). */
    End input(String name, int width, int x, int y) {
        return new End(pin(InterfacePins.INPUT_PIN, name, width, x, y), 0);
    }

    End input(Net net, int x, int y) {
        return input(net.text(), net.width(), x, y);
    }

    /** An input pin that goes nowhere but into the tunnel of its name. */
    void inputByTunnel(Net net, int x, int y) {
        tunnel(input(net, x, y), TUNNEL_ENTRANCE, net);
    }

    /** An output pin of the sheet whose wire ends at ({@code x}, {@code y}). */
    End output(String name, int width, int x, int y) {
        return new End(pin(InterfacePins.OUTPUT_PIN, name, width, x, y), 0);
    }

    End output(Net net, int x, int y) {
        return output(net.text(), net.width(), x, y);
    }

    private Component pin(String typeId, String name, int width, int x, int y) {
        return builder.placeByPin(typeId, new GridPoint(x, y), 0, Rotation.R0, Map.of(WIDTH, width), name);
    }

    Component place(String typeId, int left, int top, Map<String, Object> parameters, String label) {
        return builder.placeByBox(typeId, left, top, Rotation.R0, parameters, label);
    }

    /** A gate of {@code inputs} one-bit inputs. */
    Component gate(String typeId, int inputs, boolean negated, int left, int top, String label) {
        return place(typeId, left, top, Map.of(StandardComponentTypes.GATE_INPUTS, inputs,
                StandardComponentTypes.NEGATE, negated), label);
    }

    /** A NOT of {@code width} bits. */
    Component not(int width, int left, int top, String label) {
        return place(StandardComponentTypes.BUFFER, left, top,
                Map.of(WIDTH, width, StandardComponentTypes.NEGATE, true), label);
    }

    Component triState(int width, int left, int top, String label) {
        return place(StandardComponentTypes.TRI_STATE, left, top, Map.of(WIDTH, width), label);
    }

    Component mux(int inputs, int width, int left, int top, String label) {
        return place(StandardComponentTypes.MUX, left, top, Map.of(WIDTH, width, "inputs", String.valueOf(inputs)),
                label);
    }

    /** A decoder of {@code inputBits}, whose output {@code Yn} is the line of code n. */
    Component decoder(int inputBits, int left, int top, String label) {
        return place(StandardComponentTypes.DECODER, left, top, Map.of("inputBits", inputBits), label);
    }

    /** A register on the rising edge, with its clock and its clear by tunnels. */
    Component register(int width, int left, int top, String label) {
        Component register = place(StandardComponentTypes.REGISTER, left, top,
                Map.of(WIDTH, width, StandardComponentTypes.TRIGGER, StandardParameters.RISING), label);
        attachTunnel(end(register, REGISTER_CLEAR), Net.CLEAR);
        attachTunnel(end(register, REGISTER_CLOCK), Net.CLK);
        return register;
    }

    /** The exit of the tunnel of {@code net} right at a pin. */
    void attachTunnel(End end, Net net) {
        tunnel(end, TUNNEL_EXIT, net);
    }

    private void tunnel(End end, String typeId, Net net) {
        Component tunnel = builder.attach(end.component(), end.pin(), typeId, Map.of("name", net.text()), "",
                TUNNEL_WIRE);
        Component first = tunnels.computeIfAbsent(net, ignored -> tunnel);
        if (first != tunnel) {
            builder.link(first, 0, tunnel, 0);
        }
    }

    Component rom(int words, int width, String contents, int left, int top, String label) {
        return place(StandardComponentTypes.ROM, left, top, Map.of(MemoryTypes.WORDS, String.valueOf(words),
                MemoryTypes.WIDTH, width, MemoryTypes.CONTENTS, contents), label);
    }

    /** A constant whose pin is at ({@code x}, {@code y}); one bit shows as itself and more in hexadecimal. */
    End constant(int width, long value, int x, int y, String label) {
        Component constant = builder.placeByPin(StandardComponentTypes.CONSTANT, new GridPoint(x, y), 0, Rotation.R0,
                Map.of(WIDTH, width, StandardComponentTypes.VALUE, String.valueOf(value), ConstantValue.FORMAT,
                        width == 1 ? ConstantValue.BINARY : ConstantValue.HEX), label);
        return new End(constant, 0);
    }

    /** A splitter whose bus pin is at ({@code x}, {@code y}); {@link #group} gives its other pins. */
    Component splitter(int width, String groups, int x, int y) {
        return builder.placeByPin(StandardComponentTypes.BUS_SPLITTER, new GridPoint(x, y), 0, Rotation.R0,
                Map.of(WIDTH, width, StandardComponentTypes.GROUPS, groups), "");
    }

    /** A joiner by its top-left corner; its first group enters one row below the top. */
    Component joiner(int width, String groups, int left, int top) {
        return place(StandardComponentTypes.BUS_JOINER, left, top,
                Map.of(WIDTH, width, StandardComponentTypes.GROUPS, groups), "");
    }

    /** The pin of the {@code index}-th group of a splitter or a joiner, as its groups were written. */
    static End group(Component busPart, int index) {
        return new End(busPart, index + 1);
    }

    /** The bits {@code field} takes in its half of the word, as a splitter names a group. */
    static String groupOf(MicroField field) {
        int first = field.firstBitInHalf();
        return field.width() == 1 ? String.valueOf(first) : first + "-" + (first + field.width() - 1);
    }

    /** A box of one of the sheet's own components. */
    Component box(DefinitionBundle bundle, int left, int top) {
        return box(bundle, left, top, bundle.root().name());
    }

    Component box(DefinitionBundle bundle, int left, int top, String label) {
        bundle.all().forEach(builder::define);
        return place(SubcircuitTypes.typeIdOf(bundle.root().id()), left, top, Map.of(), label);
    }

    End end(Component component, String pinName) {
        return new End(component, builder.registry().typeOf(component).pinIndexOf(pinName).orElseThrow(
                () -> new IllegalArgumentException(component.typeId() + " has no pin " + pinName)));
    }

    /**
     * A wire that leaves {@code from} sideways and turns at each lane: a column, a row, a column… After the last one it
     * turns towards {@code to}.
     */
    void wire(End from, End to, int... lanes) {
        draw(builder.pin(from.component(), from.pin()), true, from, to, lanes);
    }

    /**
     * A wire that leaves the middle of one already drawn from {@code from}, at a right angle to it: its first lane is a
     * row when that wire is horizontal and a column when it is vertical.
     */
    void branch(int x, int y, End from, End to, int... lanes) {
        GridPoint start = new GridPoint(x, y);
        Wire crossed = builder.document().wires().stream()
                .filter(wire -> wire.contains(start) && !start.equals(wire.start()) && !start.equals(wire.end()))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("No wire passes by " + start));
        draw(start, !crossed.isHorizontal(), from, to, lanes);
    }

    private void draw(GridPoint start, boolean sideways, End from, End to, int... lanes) {
        GridPoint target = builder.pin(to.component(), to.pin());
        List<GridPoint> points = new ArrayList<>(List.of(start));
        boolean horizontal = sideways;
        for (int lane : lanes) {
            addTurn(points, horizontal, lane);
            horizontal = !horizontal;
        }
        addTurn(points, horizontal, horizontal ? target.x() : target.y());
        points.add(target);
        builder.route(points.toArray(GridPoint[]::new));
        builder.link(from.component(), from.pin(), to.component(), to.pin());
    }

    private static void addTurn(List<GridPoint> points, boolean horizontal, int lane) {
        GridPoint last = points.getLast();
        points.add(horizontal ? new GridPoint(lane, last.y()) : new GridPoint(last.x(), lane));
    }

    /** The short explanation of the sheet, for a student. */
    void explain(int x, int y, String... lines) {
        builder.text(x, y, String.join("\n", lines));
    }
}
