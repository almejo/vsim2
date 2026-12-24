package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.command.ChangeParametersCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CpuButtons;
import cl.almejo.vsim.ui.gameboy.GameBoySoundControls;
import cl.almejo.vsim.ui.paint.CpuButtonsFace;
import cl.almejo.vsim.ui.paint.CpuButtonsPainter;
import cl.almejo.vsim.ui.paint.FaceChoicePainter;
import cl.almejo.vsim.ui.paint.FaceChoicePainter.Choice;
import cl.almejo.vsim.ui.paint.GameBoySoundFace;
import cl.almejo.vsim.ui.paint.PartTransform;

import java.awt.geom.Point2D;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The controls drawn on a part's face that a plain click works: the buttons of a CPU part and the listening controls of
 * a part that sounds, and the places of a face that choose something (the rows of the «DMG-CPU») or show a section of
 * «Propiedades» (its summaries). All are found by the part's painter, and a part may have them all.
 */
final class FaceControls {

    /**
     * The control under the pointer.
     *
     * @param works              whether a click on it does something (an off button does not)
     * @param keepsTheDialogShut whether a quick second click on it is one more click, never the part's dialog
     * @param click              what a click does
     */
    record Face(boolean works, boolean keepsTheDialogShut, Runnable click) {
    }

    private FaceControls() {
    }

    /** The control of {@code component}'s face at {@code gridPosition}; empty when there is none. */
    static Optional<Face> at(ToolContext context, Component component, Point2D gridPosition) {
        Optional<CpuButtonsPainter> cpu = context.cpuButtonsPainter(component);
        return cpu.flatMap(painter -> CpuButtons.controlAt(painter, context.openDocument(), component, gridPosition,
                        context.viewport().zoom()).map(control -> cpuButton(context, component, painter, control)))
                .or(() -> GameBoySoundControls.controlAt(context, component, gridPosition)
                        .map(control -> soundControl(context, component, control)))
                .or(() -> placeAt(context, component, gridPosition));
    }

    /** The place of the face at {@code gridPosition} that chooses a value or shows a section of «Propiedades». */
    private static Optional<Face> placeAt(ToolContext context, Component component, Point2D gridPosition) {
        return context.faceChoicePainter(component)
                .flatMap(painter -> placeAt(context, component, painter, gridPosition));
    }

    private static Optional<Face> placeAt(ToolContext context, Component component, FaceChoicePainter painter,
                                          Point2D gridPosition) {
        ComponentType type = context.openDocument().registry().typeOf(component);
        Point2D local = PartTransform.toLocal(type, component, gridPosition);
        return painter.choiceAt(type, component.parameters(), component.orientation(), local)
                .map(choice -> faceChoice(context, component, choice))
                .or(() -> painter.propertiesSectionAt(type, component.parameters(), component.orientation(), local)
                        .map(section -> propertiesSection(context, component, section)));
    }

    /** Works the control at {@code gridPosition}; true when there was one, whether it did something or not. */
    static boolean click(ToolContext context, Component component, Point2D gridPosition) {
        Optional<Face> face = at(context, component, gridPosition);
        face.filter(Face::works).ifPresent(found -> found.click().run());
        return face.isPresent();
    }

    static boolean keepsTheDialogShut(ToolContext context, Component component, Point2D gridPosition) {
        return at(context, component, gridPosition).map(Face::keepsTheDialogShut).orElse(false);
    }

    private static Face cpuButton(ToolContext context, Component component, CpuButtonsPainter painter,
                                  CpuButtonsFace.Control control) {
        boolean works = CpuButtons.offReasonOn(painter, context.openDocument(), context.displayedSnapshot(),
                component, control).isEmpty();
        return new Face(works, true, () -> context.pressCpuButton(component, control));
    }

    private static Face faceChoice(ToolContext context, Component component, Choice choice) {
        return new Face(true, true, () -> choose(context.openDocument(), component, choice));
    }

    private static Face propertiesSection(ToolContext context, Component component, String section) {
        return new Face(true, true, () -> {
            context.selection().select(component.id());
            context.showInProperties(component, section);
        });
    }

    /** One undo step that sets the choice's parameter; none when the part already has that value. */
    private static void choose(OpenDocument openDocument, Component component, Choice choice) {
        Component latest = openDocument.document().component(component.id()).orElse(component);
        ComponentType type = openDocument.registry().typeOf(latest);
        Map<String, Object> parameters = new HashMap<>(type.resolveParameters(latest.parameters()));
        if (!choice.value().equals(parameters.put(choice.parameter(), choice.value()))) {
            openDocument.execute(new ChangeParametersCommand(latest.id(), type, parameters));
        }
    }

    private static Face soundControl(ToolContext context, Component component, GameBoySoundFace.Control control) {
        return new Face(true, false, () -> GameBoySoundControls.click(context.openDocument(), component, control));
    }
}
