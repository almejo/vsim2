package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.geometry.Orientation;

import java.awt.geom.Point2D;
import java.util.Map;
import java.util.Optional;

/**
 * The painter of a part whose face has places a click chooses something with: a value of a parameter, like the rows of
 * the «DMG-CPU» that open a block, or a section of «Propiedades» to bring into sight, like its summaries. It only says
 * what is under a point; setting the parameter (one undo step, none when it is already so) and showing the section are
 * shared. The tools find these parts by this interface, not by type.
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

    /**
     * The section of «Propiedades» that a click on {@code bodyPixels} shows, by the name the part's rows there know it;
     * empty when there is none. The click changes nothing of the circuit.
     */
    default Optional<String> propertiesSectionAt(ComponentType type, Map<String, Object> parameters,
                                                 Orientation orientation, Point2D bodyPixels) {
        return Optional.empty();
    }
}
