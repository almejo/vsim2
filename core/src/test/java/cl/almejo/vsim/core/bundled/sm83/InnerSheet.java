package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.appearance.SymbolDrawing;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.DefinitionPin;
import java.util.List;
import java.util.Optional;

/**
 * The box of a sheet inside one of the {@link Sheet}s: its pins are where its owner's wires want them. Its body has
 * one input or output pin with the name of each.
 */
record InnerSheet(String id, String title, GridSize size, List<PinSpec> pins, Optional<SymbolDrawing> shape) {

    /** One with a plain box. */
    InnerSheet(String id, String title, GridSize size, List<PinSpec> pins) {
        this(id, title, size, pins, Optional.empty());
    }

    /** The same one with a box of its own look. */
    InnerSheet shaped(SymbolDrawing newShape) {
        return new InnerSheet(id, title, size, pins, Optional.of(newShape));
    }

    InnerSheet {
        pins = List.copyOf(pins);
    }

    PinSpec pin(String name) {
        return pins.stream().filter(pin -> pin.name().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(title + " has no pin " + name));
    }

    DefinitionBundle define(CircuitBuilder body) {
        CircuitDocument document = body.document();
        List<DefinitionPin> pinout = pins.stream().map(pin -> new DefinitionPin(pin, document.components().stream()
                .filter(component -> component.label().equals(pin.name()) && component.typeId().equals(
                        pin.isInput() ? StandardComponentTypes.INPUT_PIN : StandardComponentTypes.OUTPUT_PIN))
                .findFirst().orElseThrow(() -> new IllegalStateException(title + " draws no pin " + pin.name()))
                .id())).toList();
        CircuitFragment drawn = CircuitFragment.of(document,
                document.elements().stream().map(DocumentElement::id).toList(), body.registry());
        CircuitFragment plain = new CircuitFragment(drawn.components(), drawn.wires(), drawn.labels(), List.of(),
                drawn.frames(), drawn.stickyNotes());
        return new DefinitionBundle(new ComponentDefinition(id, title, "", size, pinout, plain, shape, 1),
                document.definitions());
    }
}
