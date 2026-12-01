package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.library.PlaceDefinitionTool;
import cl.almejo.vsim.ui.window.EditorView;

/**
 * What «Convertir a circuito…», «Duplicar como otra máquina» and «¿Qué máquina es?» do with the component they make:
 * not put it somewhere (it might land on wires and join them) but leave the editor placing it, as if the user had
 * chosen it in the palette. The definition joins the circuit with the click, in the same undo step as the piece; with
 * Esc nothing was added (a definition with no piece is not listed in the palette and saving drops it), and the status
 * line says so.
 */
final class MachinePlacing {

    private MachinePlacing() {
    }

    /**
     * Arms placing a piece of {@code definition} in {@code shown}'s circuit and says what to do.
     *
     * @param cancelledKey the message key of the sentence Esc leaves ({@code machine.place.cancelled.*}), with the
     *                     component's name as its argument
     */
    static void arm(EditorView shown, ComponentDefinition definition, String cancelledKey) {
        DefinitionBundle bundle = DefinitionBundle.of(definition,
                shown.openDocument().circuit().document()::definition);
        String cancelled = Messages.format(cancelledKey, definition.name());
        shown.setToolOnEveryPane(() -> new PlaceDefinitionTool(bundle, cancelled));
        shown.canvas().requestFocusInWindow();
        shown.showNotice(Messages.format("machine.place.hint", definition.name()));
    }
}
