package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.bundled.sm83.SheetBody.Pin;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;
import java.util.Optional;

/**
 * A sheet inside one of the CPU's sheets, as a box: its inputs go down the left side and its outputs down the right
 * one. It is what {@link Sheet} is for the sheets of the CPU, with pins of its own that no other sheet sees.
 */
record WiredSubSheet(String id, String title, List<Pin> inputs, List<Pin> outputs) {

    private static final int BOX_WIDTH = 18;

    WiredSubSheet {
        inputs = List.copyOf(inputs);
        outputs = List.copyOf(outputs);
    }

    /** The sheet drawn in {@code body} as a component, with the ones it uses. */
    DefinitionBundle define(CircuitBuilder body) {
        return SheetBody.define(id, title, SheetBody.boxSize(BOX_WIDTH, inputs.size(), outputs.size()),
                SheetBody.sides(BOX_WIDTH, inputs, outputs, 0), Optional.empty(), body);
    }
}
