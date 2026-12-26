package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.CONSTANT;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.VALUE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Draws a sheet with its wires in sight: the pins are named, not numbered, and a wire is a list of lanes. Every wire
 * of one source shares what it can with the others (see {@link WireTree}), so a trunk with branches needs no care.
 */
final class SheetDrawing extends SheetParts {

    private final Map<End, WireTree> trees = new LinkedHashMap<>();

    SheetDrawing(String title) {
        super(title);
    }

    /** The sheet's own pin for the pin {@code name} of its box. */
    End pin(InnerSheet sheet, String name, int x, int y) {
        PinSpec spec = sheet.pin(name);
        return spec.isInput() ? input(name, spec.width(), x, y) : output(name, spec.width(), x, y);
    }

    /** A constant whose wire starts at the point. */
    End constant(String value, int width, int x, int y) {
        return new End(builder.placeByPin(CONSTANT, new GridPoint(x, y), 0, Rotation.R0,
                Map.of(VALUE, value, WIDTH, width), ""), 0);
    }

    /** The end of a splitter or a joiner that carries {@code group}, written as in its groups. */
    End group(Component busPart, String group) {
        return end(busPart, "b" + group);
    }

    /** The data input of {@code mux} that the code of {@code signal} chooses. */
    End data(Component mux, Enum<?> signal) {
        return end(mux, "D" + signal.ordinal());
    }

    /**
     * Joins two pins. It leaves {@code source} horizontally and turns at each lane: a column, then a row, then a
     * column… After the last lane it goes on to {@code target}'s row or column, and then to the pin.
     */
    void wire(End source, End target, int... lanes) {
        builder.link(source.component(), source.pin(), target.component(), target.pin());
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

    int rowOf(End end) {
        return location(end).y();
    }

    /** The finished sheet: the wires are drawn now, when every branch is known. */
    @Override
    CircuitBuilder finish() {
        trees.values().forEach(tree -> tree.draw(builder));
        trees.clear();
        return builder;
    }
}
