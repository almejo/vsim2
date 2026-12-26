package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.appearance.SymbolDrawing;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.DefinitionBundle;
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
        return SheetBody.define(id, title, size, pins, shape, body);
    }
}
