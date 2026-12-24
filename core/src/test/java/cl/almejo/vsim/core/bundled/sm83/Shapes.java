package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.appearance.SymbolDrawing;
import cl.almejo.vsim.core.component.appearance.SymbolElement;
import cl.almejo.vsim.core.component.appearance.SymbolNode;
import cl.almejo.vsim.core.component.appearance.SymbolPath;
import cl.almejo.vsim.core.component.appearance.SymbolPoint;
import cl.almejo.vsim.core.component.appearance.SymbolTemplates;
import cl.almejo.vsim.core.component.appearance.SymbolText;
import cl.almejo.vsim.core.component.appearance.TextAlignment;
import cl.almejo.vsim.core.component.appearance.TextSize;
import cl.almejo.vsim.core.document.NoteColor;
import cl.almejo.vsim.core.geometry.GridSize;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The boxes of the CPU's sheets that look like what they are, as books draw them: the ALU with its notch, the
 * selectors as trapezoids, the registers as cells. Only drawings: they never show a value.
 */
final class Shapes {

    /** From an edge to the name of its pin. */
    private static final double NAME_GAP = 0.8;
    /** How much of an ALU's or a selector's height each slanted edge takes. */
    private static final double SLANT = 0.25;
    private static final double SELECTOR_SLANT = 0.15;
    /** Half the opening of an ALU's notch and its depth, as parts of its height. */
    private static final double NOTCH = 0.05;
    private static final double NOTCH_DEPTH = 0.1;

    private final GridSize size;
    private final List<SymbolElement> elements = new ArrayList<>();

    private Shapes(GridSize size) {
        this.size = size;
    }

    /**
     * The two operands at the left with the notch between them, the results at the right; the pins of the upper and
     * lower edges reach the slanted sides.
     */
    static SymbolDrawing alu(GridSize size, List<PinSpec> pins, String name) {
        Shapes shape = new Shapes(size);
        double width = size.width();
        double height = size.height();
        double slant = height * SLANT;
        double middle = height / 2;
        shape.add(SymbolTemplates.polygon(List.of(at(0, 0), at(width, slant), at(width, height - slant), at(0, height),
                at(0, middle + height * NOTCH), at(height * NOTCH_DEPTH, middle), at(0, middle - height * NOTCH)),
                true));
        for (PinSpec pin : pins) {
            double x = pin.position().x();
            if (pin.position().y() == 0) {
                shape.line(x, 0, x, slant * x / width);
            } else if (pin.position().y() == size.height()) {
                shape.line(x, height, x, height - slant * x / width);
            }
            shape.pinName(pin);
        }
        shape.text(width * 0.56, middle, name, TextSize.LARGE);
        return shape.drawing(false);
    }

    static SymbolDrawing selector(GridSize size) {
        Shapes shape = new Shapes(size);
        double slant = size.height() * SELECTOR_SLANT;
        shape.add(SymbolTemplates.polygon(List.of(at(0, 0), at(size.width(), slant),
                at(size.width(), size.height() - slant), at(0, size.height())), true));
        shape.text(size.width() / 2.0, size.height() / 2.0, "MUX", TextSize.MEDIUM);
        return shape.drawing(true);
    }

    /** A box with cells of {@code columns} columns, {@code names} by rows, the first at the point. */
    static SymbolDrawing cells(GridSize size, double left, double top, GridSize cell, int columns,
                               List<String> names) {
        Shapes shape = box(size);
        for (int index = 0; index < names.size(); index++) {
            double x = left + index % columns * cell.width();
            double y = top + (double) (index / columns) * cell.height();
            shape.rectangle(x, y, cell.width(), cell.height());
            shape.text(x + cell.width() / 2.0, y + cell.height() / 2.0, names.get(index), TextSize.MEDIUM);
        }
        return shape.drawing(true);
    }

    /** The microcode's table with the row of the moment marked (always the same one: it is a drawing). */
    static SymbolDrawing table(GridSize size) {
        Shapes shape = box(size);
        double left = 8.5;
        double top = 4;
        double width = 7;
        int rows = 7;
        int marked = 3;
        for (int row = 0; row < rows; row++) {
            if (row != marked) {
                shape.rectangle(left, top + 2 * row, width, 2);
            }
        }
        shape.add(SymbolTemplates.rectangle(at(left, top + 2 * marked), at(left + width, top + 2 * marked + 2), false)
                .coloured(NoteColor.YELLOW, NoteColor.NONE));
        for (double column : new double[] {2.5, 4.75}) {
            shape.line(left + column, top, left + column, top + 2 * rows);
        }
        return shape.drawing(true);
    }

    /** A box with a register inside: its name and the triangle of the clock. */
    static SymbolDrawing register(GridSize size, String name) {
        Shapes shape = box(size);
        double left = 7;
        double top = size.height() / 2.0 - 3;
        shape.rectangle(left, top, 6, 6);
        shape.text(left + 3, top + 2, name, TextSize.MEDIUM);
        shape.add(SymbolTemplates.polygon(List.of(at(left, top + 3.75), at(left + 1.5, top + 4.5),
                at(left, top + 5.25)), false));
        return shape.drawing(true);
    }

    static SymbolDrawing adder(GridSize size) {
        Shapes shape = box(size);
        double x = size.width() / 2.0 + 1.5;
        double y = size.height() / 2.0;
        double radius = 3.5;
        shape.add(SymbolTemplates.ellipse(at(x - radius, y - radius), at(x + radius, y + radius), true));
        shape.line(x - 2, y, x + 2, y);
        shape.line(x, y - 2, x, y + 2);
        return shape.drawing(true);
    }

    /** A box with an arrow that turns. */
    static SymbolDrawing rotation(GridSize size) {
        Shapes shape = box(size);
        double x = size.width() / 2.0 - 0.5;
        double y = size.height() / 2.0 + 0.5;
        double radius = 3;
        double start = Math.toRadians(-50);
        double end = Math.toRadians(220);
        int steps = 24;
        List<SymbolNode> arc = new ArrayList<>();
        for (int step = 0; step <= steps; step++) {
            double angle = start + (end - start) * step / steps;
            arc.add(SymbolNode.straight(at(x + radius * Math.cos(angle), y + radius * Math.sin(angle))));
        }
        shape.add(new SymbolPath(arc, false, false));
        // the head goes on along the circle from the arc's end
        double headLength = 1.75;
        shape.add(SymbolTemplates.polygon(List.of(
                at(x + (radius - 1) * Math.cos(end), y + (radius - 1) * Math.sin(end)),
                at(x + (radius + 1) * Math.cos(end), y + (radius + 1) * Math.sin(end)),
                at(x + radius * Math.cos(end) - headLength * Math.sin(end),
                        y + radius * Math.sin(end) + headLength * Math.cos(end))), true));
        return shape.drawing(true);
    }

    private static Shapes box(GridSize size) {
        Shapes shape = new Shapes(size);
        shape.rectangle(0, 0, size.width(), size.height());
        return shape;
    }

    private SymbolDrawing drawing(boolean showPinNames) {
        return new SymbolDrawing(size, elements, showPinNames);
    }

    private void add(SymbolElement element) {
        elements.add(element);
    }

    private void rectangle(double left, double top, double width, double height) {
        add(SymbolTemplates.rectangle(at(left, top), at(left + width, top + height), false));
    }

    private void line(double startX, double startY, double endX, double endY) {
        add(SymbolTemplates.polygon(List.of(at(startX, startY), at(endX, endY)), false));
    }

    private void text(double x, double y, String text, TextSize textSize) {
        add(new SymbolText(at(x, y), Optional.of(text), textSize, TextAlignment.CENTER));
    }

    /** Inside next to a side pin, or beside the line of one of the upper or lower edge, clear of its wire. */
    private void pinName(PinSpec pin) {
        double x = pin.position().x();
        double y = pin.position().y();
        boolean right = x == size.width();
        double nameY = y == 0 ? 1 : y == size.height() ? y - 1 : y;
        add(new SymbolText(at(right ? x - NAME_GAP : x + NAME_GAP, nameY), Optional.of(pin.name()), TextSize.MEDIUM,
                right ? TextAlignment.RIGHT : TextAlignment.LEFT));
    }

    private static SymbolPoint at(double x, double y) {
        return new SymbolPoint((int) Math.round(x * SymbolPoint.EIGHTHS), (int) Math.round(y * SymbolPoint.EIGHTHS));
    }
}
