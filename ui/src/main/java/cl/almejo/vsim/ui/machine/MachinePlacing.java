package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.library.PlaceDefinitionTool;
import cl.almejo.vsim.ui.window.EditorView;

/**
 * What «Convertir a circuito…», «Duplicar como otra máquina» and «¿Qué máquina es?» do with the component they make:
 * not put it somewhere (it might land on wires and join them) but leave the editor placing it, as if the user had
 * chosen it in the palette. The definition joins the circuit with the click, in the same undo step as the piece; if
 * the tool ends without a click (Esc, a right click, another tool) nothing was added (a definition with no piece is
 * not listed in the palette and saving drops it), and the status line says so. While it is active the status bar
 * says what to do.
 */
final class MachinePlacing {

    /** The three ways to get a component to place: its undo step, its cancel sentence and what happens after. */
    enum Kind {
        CONVERT("command.convertMachine", "machine.place.cancelled.convert", false),
        DUPLICATE("command.duplicateMachine", "machine.place.cancelled.duplicate", false),
        INFER("command.inferMachine", "machine.place.cancelled.infer", true);

        private final String undoLabel;
        private final String cancelledKey;
        private final boolean enterPlaced;

        Kind(String undoLabel, String cancelledKey, boolean enterPlaced) {
            this.undoLabel = undoLabel;
            this.cancelledKey = cancelledKey;
            this.enterPlaced = enterPlaced;
        }
    }

    private MachinePlacing() {
    }

    /** Arms placing a piece of {@code definition} in {@code shown}'s circuit. */
    static void arm(EditorView shown, ComponentDefinition definition, Kind kind) {
        DefinitionBundle bundle = DefinitionBundle.of(definition,
                shown.openDocument().circuit().document()::definition);
        PlaceDefinitionTool.Extras extras = PlaceDefinitionTool.Extras.of(kind.undoLabel,
                Messages.format("machine.place.hint", definition.name()),
                Messages.format(kind.cancelledKey, definition.name()), kind.enterPlaced);
        shown.setToolOnEveryPane(() -> new PlaceDefinitionTool(bundle, extras));
        shown.canvas().requestFocusInWindow();
    }
}
