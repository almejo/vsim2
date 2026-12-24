package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.geometry.Orientation;

import java.awt.geom.Point2D;
import java.util.Map;
import java.util.Optional;

/**
 * The painter of a part whose face has places a click chooses something with, like the rows of the «DMG-CPU» that open
 * a block. It only says which parameter and value are under a point; setting it is shared (one undo step, none when it
 * is already so). The tools find these parts by this interface, not by type.
 */
public interface FaceChoicePainter extends ComponentPainter {

    /** What a click on a place of the face sets: {@code parameter} to {@code value}. */
    record Choice(String parameter, Object value) {
    }

    /**
     * The choice under {@code bodyPixels} (the part's own pixels, before its turn) of a part of {@code type} with
     * {@code parameters}, turned as {@code orientation}; empty when there is none.
     */
    Optional<Choice> choiceAt(ComponentType type, Map<String, Object> parameters, Orientation orientation,
                              Point2D bodyPixels);
}
