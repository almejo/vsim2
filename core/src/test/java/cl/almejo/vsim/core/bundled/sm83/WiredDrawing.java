package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.component.standard.ConstantValue;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Draws a sheet with its wires in sight: parts placed by their top-left corner and wires that run by the lanes they are
 * given, every one declared as an intended join.
 */
final class WiredDrawing extends SheetParts {

    /** How far under a register its clear and its clock run. */
    private static final int CLEAR_DROP = 2;
    private static final int CLOCK_DROP = 4;
    private static final String REGISTER_CLEAR = "CLR";
    private static final String REGISTER_CLOCK = "CLK";

    WiredDrawing(String title) {
        super(title);
    }

    @Override
    CircuitBuilder finish() {
        return builder;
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

    /** A decoder of {@code inputBits}, whose output {@code Yn} is the line of code n. */
    Component decoder(int inputBits, int left, int top, String label) {
        return place(StandardComponentTypes.DECODER, left, top, Map.of("inputBits", inputBits), label);
    }

    /**
     * Takes the clear and the clock to {@code registers}, one above the other: each goes by a column at their left and
     * leaves it under every register. The first register is the farthest from the inputs.
     */
    void clocks(End clear, int clearColumn, End clock, int clockColumn, Component... registers) {
        for (int index = 0; index < registers.length; index++) {
            fromColumn(clear, clearColumn, end(registers[index], REGISTER_CLEAR), CLEAR_DROP, index == 0);
            fromColumn(clock, clockColumn, end(registers[index], REGISTER_CLOCK), CLOCK_DROP, index == 0);
        }
    }

    private void fromColumn(End source, int column, End pin, int drop, boolean first) {
        int row = location(pin).y() + drop;
        if (first) {
            wire(source, pin, column, row);
        } else {
            branch(column, row, source, pin);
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

    /** The pin of the {@code index}-th group of a splitter or a joiner, as its groups were written. */
    static End group(Component busPart, int index) {
        return new End(busPart, index + 1);
    }

    /** A box of one of the sheet's own components. */
    Component box(DefinitionBundle bundle, int left, int top) {
        return box(bundle, left, top, bundle.root().name());
    }

    /**
     * A wire that leaves {@code from} sideways and turns at each lane: a column, a row, a column… After the last one it
     * turns towards {@code to}.
     */
    void wire(End from, End to, int... lanes) {
        draw(location(from), true, from, to, lanes);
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
        GridPoint target = location(to);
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
}
