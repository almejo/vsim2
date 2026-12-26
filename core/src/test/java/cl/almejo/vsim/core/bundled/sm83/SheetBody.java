package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.component.PinDirection;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.appearance.SymbolDrawing;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.DefinitionPin;
import cl.almejo.vsim.core.library.InterfacePins;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** Makes a component of a drawn sheet: how its box is laid out and which drawn pin is each of the box's. */
final class SheetBody {

    private static final int PIN_SPACING = 3;
    /** The width of the box of a sheet inside another. */
    private static final int INNER_WIDTH = 18;

    private SheetBody() {
    }

    /** A pin of a box; the drawing has an input or output pin with this label and this width. */
    record Pin(String name, int width) {

        static Pin of(Net net) {
            return new Pin(net.text(), net.width());
        }

        static Pin bit(String name) {
            return new Pin(name, 1);
        }
    }

    /** The size of a box {@code width} wide with this many pins on its fuller side. */
    static GridSize boxSize(int width, int inputs, int outputs) {
        return new GridSize(width, PIN_SPACING * (Math.max(inputs, outputs) + 1));
    }

    /**
     * The pins of a box {@code width} wide: the inputs down its left side and the outputs down its right one, these
     * beginning {@code outputRows} rows lower.
     */
    static List<PinSpec> sides(int width, List<Pin> inputs, List<Pin> outputs, int outputRows) {
        List<PinSpec> pins = new ArrayList<>();
        addSide(pins, inputs, PinDirection.INPUT, 0, 0);
        addSide(pins, outputs, PinDirection.OUTPUT, width, outputRows);
        return pins;
    }

    private static void addSide(List<PinSpec> pins, List<Pin> side, PinDirection direction, int column, int rows) {
        for (int row = 0; row < side.size(); row++) {
            GridPoint position = new GridPoint(column, PIN_SPACING * (rows + row + 1));
            pins.add(new PinSpec(side.get(row).name(), position, direction, side.get(row).width()));
        }
    }

    /** The sheet drawn in {@code body} as the box of a sheet inside another, its pins down its two sides. */
    static DefinitionBundle define(String id, String title, List<Pin> inputs, List<Pin> outputs, int outputRows,
                                   Function<GridSize, Optional<SymbolDrawing>> shape, CircuitBuilder body) {
        GridSize size = boxSize(INNER_WIDTH, inputs.size(), outputs.size());
        return define(id, title, size, sides(INNER_WIDTH, inputs, outputs, outputRows), shape.apply(size), body);
    }

    /**
     * The sheet drawn in {@code body} as a component, with the ones of its own that it uses. The body has exactly one
     * input or output pin for each of {@code pins}, labeled with its name and as wide as it.
     */
    static DefinitionBundle define(String id, String title, GridSize size, List<PinSpec> pins,
                                   Optional<SymbolDrawing> shape, CircuitBuilder body) {
        CircuitDocument document = body.document();
        List<DefinitionPin> pinout = pins.stream()
                .map(pin -> new DefinitionPin(pin, drawnPin(document, title, pin).id())).toList();
        CircuitFragment drawn = CircuitFragment.of(document,
                document.elements().stream().map(DocumentElement::id).toList(), body.registry());
        CircuitFragment plain = new CircuitFragment(drawn.components(), drawn.wires(), drawn.labels(), List.of(),
                drawn.frames(), drawn.stickyNotes());
        return new DefinitionBundle(new ComponentDefinition(id, title, "", size, pinout, plain, shape, 1),
                document.definitions());
    }

    private static Component drawnPin(CircuitDocument document, String title, PinSpec pin) {
        String typeId = pin.isInput() ? InterfacePins.INPUT_PIN : InterfacePins.OUTPUT_PIN;
        List<Component> found = document.components().stream()
                .filter(component -> component.typeId().equals(typeId) && component.label().equals(pin.name()))
                .toList();
        if (found.size() != 1 || InterfacePins.widthOf(found.getFirst()) != pin.width()) {
            throw new IllegalStateException(title + " needs one pin «" + pin.name() + "» of " + pin.width()
                    + " bits, and has " + found);
        }
        return found.getFirst();
    }
}
