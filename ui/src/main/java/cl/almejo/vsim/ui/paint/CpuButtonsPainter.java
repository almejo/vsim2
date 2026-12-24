package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.geometry.Orientation;

import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Map;
import java.util.Optional;

/**
 * The painter of a CPU part with the buttons |◀ ⏸ ▶ ▶| ({@link CpuButtonsFace}). It only says where their row goes
 * on its face and draws them there; the hit test is shared. A part's face is upright whatever its turn, as wide as
 * the body or, turned a quarter, as tall. The canvas and the tools find these parts by this interface, not by type.
 */
public interface CpuButtonsPainter extends ComponentPainter {

    /**
     * The row of the buttons on a face of {@code faceWidth} × {@code faceHeight} pixels of a part of {@code type} with
     * {@code parameters}, in the face's pixels; empty when it shows none.
     */
    Optional<Rectangle2D> buttonsRow(ComponentType type, Map<String, Object> parameters, double faceWidth,
                                     double faceHeight);

    /**
     * Whether {@code state}, the part's, says the CPU is stopped by a problem: ▶| is off then, as it would reach no
     * next instruction.
     */
    boolean stopped(VisibleState state);

    /** Paints the part with its buttons showing {@code look}. */
    void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
               ColorScheme scheme, CpuButtonsFace.Look look);

    @Override
    default void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                       ColorScheme scheme) {
        paint(graphics, type, parameters, state, scheme, CpuButtonsFace.Look.NONE);
    }

    /**
     * The button under {@code bodyPixels} (the part's own pixels, before its turn) of a part turned as
     * {@code orientation} and shown at {@code screenScale} screen pixels per own pixel; empty when there is none.
     */
    default Optional<CpuButtonsFace.Control> controlAt(ComponentType type, Map<String, Object> parameters,
                                                       Orientation orientation, Point2D bodyPixels,
                                                       double screenScale) {
        UprightFace face = UprightFace.of(type, orientation);
        return buttonsRow(type, parameters, face.width(), face.height())
                .flatMap(row -> CpuButtonsFace.controlAt(row, face.toFace(bodyPixels), screenScale));
    }
}
