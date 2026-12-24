package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.component.PinDirection;
import cl.almejo.vsim.core.component.PinSpec;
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

/**
 * A sheet inside one of the CPU's sheets, as a box: its inputs go down the left side and its outputs down the right
 * one. It is what {@link Sheet} is for the sheets of the CPU, with pins of its own that no other sheet sees.
 */
record WiredSubSheet(String id, String title, List<Pin> inputs, List<Pin> outputs) {

    private static final int BOX_WIDTH = 18;
    private static final int PIN_SPACING = 3;

    /** A pin of the box; the drawing has an input or output pin with this label and this width. */
    record Pin(String name, int width) {

        static Pin of(Net net) {
            return new Pin(net.text(), net.width());
        }

        static Pin bit(String name) {
            return new Pin(name, 1);
        }
    }

    WiredSubSheet {
        inputs = List.copyOf(inputs);
        outputs = List.copyOf(outputs);
    }

    /** The sheet drawn in {@code body} as a component, with the ones it uses. */
    DefinitionBundle define(CircuitBuilder body) {
        CircuitDocument document = body.document();
        List<DefinitionPin> pinout = new ArrayList<>();
        addPins(pinout, document, inputs, PinDirection.INPUT);
        addPins(pinout, document, outputs, PinDirection.OUTPUT);
        CircuitFragment drawn = CircuitFragment.of(document,
                document.elements().stream().map(DocumentElement::id).toList(), body.registry());
        CircuitFragment plain = new CircuitFragment(drawn.components(), drawn.wires(), drawn.labels(), List.of(),
                drawn.frames(), drawn.stickyNotes());
        GridSize size = new GridSize(BOX_WIDTH, PIN_SPACING * (Math.max(inputs.size(), outputs.size()) + 1));
        return new DefinitionBundle(new ComponentDefinition(id, title, "", size, pinout, plain),
                document.definitions());
    }

    private void addPins(List<DefinitionPin> pinout, CircuitDocument document, List<Pin> pins,
                         PinDirection direction) {
        boolean input = direction == PinDirection.INPUT;
        for (int row = 0; row < pins.size(); row++) {
            Pin pin = pins.get(row);
            GridPoint position = new GridPoint(input ? 0 : BOX_WIDTH, PIN_SPACING * (row + 1));
            Component drawn = drawnPin(document, input ? InterfacePins.INPUT_PIN : InterfacePins.OUTPUT_PIN, pin);
            pinout.add(new DefinitionPin(new PinSpec(pin.name(), position, direction, pin.width()), drawn.id()));
        }
    }

    private Component drawnPin(CircuitDocument document, String typeId, Pin pin) {
        List<Component> found = document.components().stream()
                .filter(component -> component.typeId().equals(typeId) && component.label().equals(pin.name()))
                .toList();
        if (found.size() != 1 || InterfacePins.widthOf(found.getFirst()) != pin.width()) {
            throw new IllegalStateException(title + " needs one pin " + pin + ", and has " + found);
        }
        return found.getFirst();
    }
}
