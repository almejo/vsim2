package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Graphics2D;
import java.util.Map;
import java.util.Optional;

/**
 * The «Sistema Game Boy» (mockup 2026-12-21): a body with its pins named with their width (the clock with its
 * triangle) and, inside, the face {@link GameBoySystemFace} draws. A part with an input it cannot read has a red
 * outline. Whatever its turn, the face reads upright: the pins' names go around the face where the turn put the pins.
 */
public final class GameBoySystemPainter implements ComponentPainter {

    @Override
    public Optional<IconDrawing> iconDrawing() {
        return Optional.of(GameBoyIcons.SYSTEM);
    }

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme) {
        GameBoySystemState shown = state instanceof GameBoySystemState system ? system : GameBoySystemFace.sample();
        GameBoyPartBody.paint(graphics, type, !GameBoySystemTexts.notes(shown).isEmpty(), scheme, face ->
                GameBoySystemFace.paint(face.graphics(), Messages.componentName(type.id()),
                        new GameBoySystemFace.Frame(face.frame().width(), face.frame().height()), shown, scheme));
    }
}
