package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUS_JOINER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUS_SPLITTER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CONSTANT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GROUPS;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.MUX;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TUNNEL_ENTRANCE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TUNNEL_EXIT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.VALUE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws a sheet with its wires in sight: the pins are named, not numbered, and a wire is a list of lanes. Every wire
 * of one source shares what it can with the others (see {@link WireTree}), so a trunk with branches needs no care.
 */
final class SheetDrawing {

    private static final int TUNNEL_WIRE = 2;

    private final CircuitBuilder builder;
    private final Map<End, WireTree> trees = new LinkedHashMap<>();
    private final Map<Net, List<Component>> exits = new EnumMap<>(Net.class);

    /** One pin of one placed part. */
    record End(Component component, int pinIndex) {
    }

    SheetDrawing(String title) {
        builder = new CircuitBuilder(title);
    }

    /** The sheet's own pin for {@code net}, with its wire end at the point. */
    End input(Net net, int x, int y) {
        return sheetPin(InterfacePins.INPUT_PIN, net.text(), net.width(), x, y);
    }

    End output(Net net, int x, int y) {
        return sheetPin(InterfacePins.OUTPUT_PIN, net.text(), net.width(), x, y);
    }

    /** The sheet's own pin for the pin {@code name} of its box. */
    End pin(InnerSheet sheet, String name, int x, int y) {
        PinSpec spec = sheet.pin(name);
        return sheetPin(spec.isInput() ? InterfacePins.INPUT_PIN : InterfacePins.OUTPUT_PIN, name, spec.width(), x, y);
    }

    private End sheetPin(String typeId, String name, int width, int x, int y) {
        return new End(builder.placeByPin(typeId, new GridPoint(x, y), 0, Rotation.R0, Map.of(WIDTH, width), name), 0);
    }

    Component part(String typeId, int left, int top, Map<String, Object> parameters, String label) {
        return builder.placeByBox(typeId, left, top, Rotation.R0, parameters, label);
    }

    /** A box of {@code bundle}'s component, which comes along with everything it is made of. */
    Component box(DefinitionBundle bundle, int left, int top, String label) {
        bundle.all().forEach(builder::define);
        return part(SubcircuitTypes.typeIdOf(bundle.root().id()), left, top, Map.of(), label);
    }

    Component mux(int inputs, int width, int left, int top, String label) {
        return part(MUX, left, top, Map.of("inputs", String.valueOf(inputs), WIDTH, width), label);
    }

    /** A constant whose wire starts at the point. */
    End constant(String value, int width, int x, int y) {
        return new End(builder.placeByPin(CONSTANT, new GridPoint(x, y), 0, Rotation.R0,
                Map.of(VALUE, value, WIDTH, width), ""), 0);
    }

    /** A bus splitter with its bus at the corner; {@code groups} as in the part, empty for one pin per bit. */
    Component splitter(int width, String groups, int left, int top) {
        return part(BUS_SPLITTER, left, top, Map.of(WIDTH, width, GROUPS, groups), "");
    }

    Component joiner(int width, String groups, int left, int top) {
        return part(BUS_JOINER, left, top, Map.of(WIDTH, width, GROUPS, groups), "");
    }

    /** The bits of {@code field} inside its half of the microcode's word, as a splitter's group. */
    static String bitsOf(MicroField field) {
        return bits(field.firstBitInHalf(), field.width());
    }

    private static String bits(int first, int width) {
        return width == 1 ? String.valueOf(first) : first + "-" + (first + width - 1);
    }

    /** The end of a splitter or a joiner that carries {@code group}, written as in its groups. */
    End group(Component busPart, String group) {
        return end(busPart, "b" + group);
    }

    /** The data input of {@code mux} that the code of {@code signal} chooses. */
    End data(Component mux, Enum<?> signal) {
        return end(mux, "D" + signal.ordinal());
    }

    End end(Component component, String pinName) {
        return new End(component, builder.registry().typeOf(component).pinIndexOf(pinName)
                .orElseThrow(() -> new IllegalArgumentException(component.typeId() + " has no pin " + pinName)));
    }

    /**
     * Joins two pins. It leaves {@code source} horizontally and turns at each lane: a column, then a row, then a
     * column… After the last lane it goes on to {@code target}'s row or column, and then to the pin.
     */
    void wire(End source, End target, int... lanes) {
        builder.link(source.component(), source.pinIndex(), target.component(), target.pinIndex());
        WireTree tree = trees.computeIfAbsent(source, end -> new WireTree(location(end)));
        GridPoint goal = location(target);
        GridPoint current = location(source);
        boolean horizontal = true;
        for (int lane : lanes) {
            current = tree.lineTo(current, horizontal ? new GridPoint(lane, current.y())
                    : new GridPoint(current.x(), lane));
            horizontal = !horizontal;
        }
        current = tree.lineTo(current, horizontal ? new GridPoint(goal.x(), current.y())
                : new GridPoint(current.x(), goal.y()));
        tree.lineTo(current, goal);
        tree.stopAt(goal);
    }

    /** Joins a pin of a lower edge to {@code target}: down to {@code row} and then along it. */
    void wireDown(End source, End target, int row) {
        wire(source, target, location(source).x(), row);
    }

    void text(int x, int y, String text) {
        builder.text(x, y, text);
    }

    int rowOf(End end) {
        return location(end).y();
    }

    /** The entrance of the tunnel of {@code net}, its wire end at the point, after all its exits. */
    End tunnelFrom(Net net, int x, int y) {
        Component entrance = builder.placeByPin(TUNNEL_ENTRANCE, new GridPoint(x, y), 0, Rotation.R0,
                Map.of("name", net.text()), "");
        exits.get(net).forEach(exit -> builder.link(entrance, 0, exit, 0));
        return new End(entrance, 0);
    }

    /** An exit of the tunnel of {@code net} right at {@code target}. */
    void tunnelTo(Net net, End target) {
        exits.computeIfAbsent(net, ignored -> new ArrayList<>()).add(builder.attach(target.component(),
                target.pinIndex(), TUNNEL_EXIT, Map.of("name", net.text()), "", TUNNEL_WIRE));
    }

    private GridPoint location(End end) {
        return builder.pin(end.component(), end.pinIndex());
    }

    /** The finished sheet: the wires are drawn now, when every branch is known. */
    CircuitBuilder finish() {
        trees.values().forEach(tree -> tree.draw(builder));
        trees.clear();
        return builder;
    }
}
