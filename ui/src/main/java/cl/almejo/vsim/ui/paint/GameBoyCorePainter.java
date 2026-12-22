package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Graphics2D;
import java.util.Map;

/**
 * The «Núcleo Game Boy (SM83)» (spec §6, drawing approved 2026-12-19): a body with its pins named with their width
 * (the clock with its triangle) and, inside, the face {@link GameBoyCoreFace} draws. «Mostrar el bus» takes the bus
 * lines out of the instruction panel and «Mostrar registros» leaves only that panel (the part is shorter). A stopped
 * core has a red outline. Whatever its turn, the face reads upright: turned a quarter, its panels are stacked in the
 * tall body (spec §12).
 */
public final class GameBoyCorePainter implements ComponentPainter {

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme) {
        Map<String, Object> resolved = type.resolveParameters(parameters);
        GameBoyCoreState shown = state instanceof GameBoyCoreState core ? core : GameBoyCoreFace.sample();
        GameBoyPartBody.paint(graphics, type, shown.state().problem() != null, scheme,
                face -> paintFace(face, type, resolved, shown, scheme));
    }

    /** The face in the body's upright frame: the registers and the bus lines as the part's properties say. */
    private static void paintFace(GameBoyPartBody.Face face, ComponentType type, Map<String, Object> resolved,
                                  GameBoyCoreState shown, ColorScheme scheme) {
        GameBoyCoreFace.Frame frame = new GameBoyCoreFace.Frame(face.frame().width(), face.frame().height(),
                GameBoyCoreTypes.showsRegisters(resolved), !Boolean.FALSE.equals(resolved.get(
                GameBoyCoreTypes.SHOW_BUS)));
        GameBoyCoreFace.paint(face.graphics(), Messages.componentName(type.id()), frame, shown, scheme);
    }
}
