package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.command.Command;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.library.PlaceDefinitionTool;
import cl.almejo.vsim.ui.window.EditorView;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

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
        CONVERT("command.convertMachine", "machine.place.cancelled.convert", PlaceDefinitionTool.AfterPlacing.STAY),
        DUPLICATE("command.duplicateMachine", "machine.place.cancelled.duplicate", PlaceDefinitionTool.AfterPlacing.STAY),
        INFER("command.inferMachine", "machine.place.cancelled.infer", PlaceDefinitionTool.AfterPlacing.OPEN_ITS_TAB);

        private final String undoLabel;
        private final String cancelledKey;
        private final PlaceDefinitionTool.AfterPlacing afterPlacing;

        Kind(String undoLabel, String cancelledKey, PlaceDefinitionTool.AfterPlacing afterPlacing) {
            this.undoLabel = undoLabel;
            this.cancelledKey = cancelledKey;
            this.afterPlacing = afterPlacing;
        }
    }

    private MachinePlacing() {
    }

    /** Arms placing a piece of {@code definition} in {@code shown}'s circuit. */
    static void arm(EditorView shown, ComponentDefinition definition, Kind kind) {
        arm(shown, definition, kind, document -> List.of());
    }

    /** As above; {@code alongside} gives the edits that join the placing's undo step when the click comes. */
    static void arm(EditorView shown, ComponentDefinition definition, Kind kind,
                    Function<CircuitDocument, List<Command>> alongside) {
        arm(shown, definition, kind, alongside, Optional::empty);
    }

    /** As above; {@code refusal}, asked at the click, may refuse the placing with its reason. */
    static void arm(EditorView shown, ComponentDefinition definition, Kind kind,
                    Function<CircuitDocument, List<Command>> alongside, Supplier<Optional<String>> refusal) {
        DefinitionBundle bundle = DefinitionBundle.of(definition,
                shown.openDocument().circuit().document()::definition);
        PlaceDefinitionTool.Extras extras = PlaceDefinitionTool.Extras.of(kind.undoLabel,
                Messages.format("machine.place.hint", definition.name()),
                Messages.format(kind.cancelledKey, definition.name()), kind.afterPlacing, alongside)
                .refusingWhen(refusal);
        PlaceDefinitionTool.arm(shown, bundle, extras);
    }
}
