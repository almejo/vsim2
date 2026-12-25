package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.geometry.Orientation;

import java.awt.geom.Point2D;
import java.util.Map;
import java.util.Optional;

/**
 * The painter of a part with the listening controls (the speaker, the volume and «Sonido continuo») on its face. It
 * only says which one is under a point; what a click does is shared. The tools find these parts by this interface, not
 * by type.
 */
public interface SoundControlsPainter extends ComponentPainter {

    /**
     * The listening control under {@code bodyPixels} (the part's own pixels, before its turn) of a part of
     * {@code type} with {@code parameters}, turned as {@code orientation}; empty when there is none.
     */
    Optional<GameBoySoundFace.Control> soundControlAt(ComponentType type, Map<String, Object> parameters,
                                                      Orientation orientation, Point2D bodyPixels);
}
