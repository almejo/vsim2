package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySoundState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.util.Map;
import java.util.Optional;

/**
 * The «Sonido Game Boy»: a body with its pins named with their width and, inside, the face {@link GameBoySoundFace}
 * draws. A part with an input it cannot read has a red outline. Whatever its turn, the face reads upright.
 */
public final class GameBoySoundPainter implements SoundControlsPainter {

    @Override
    public Optional<IconDrawing> iconDrawing() {
        return Optional.of(GameBoyIcons.SOUND);
    }

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme) {
        GameBoySoundState shown = state instanceof GameBoySoundState sound ? sound : GameBoySoundFace.sample();
        Listening listening = Listening.of(parameters);
        GameBoyPartBody.paint(graphics, type, !GameBoySoundTexts.notes(shown).isEmpty(), scheme, face ->
                GameBoySoundFace.paint(face.graphics(), Messages.componentName(type.id()),
                        new GameBoySoundFace.Frame(face.frame().width(), face.frame().height()), shown, listening,
                        scheme));
    }

    @Override
    public Optional<GameBoySoundFace.Control> soundControlAt(ComponentType type, Map<String, Object> parameters,
                                                             Orientation orientation, Point2D bodyPixels) {
        return GameBoySoundFace.controlAt(type, orientation, bodyPixels);
    }
}
