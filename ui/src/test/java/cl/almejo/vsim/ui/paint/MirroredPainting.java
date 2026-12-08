package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The mirror check for painters (espejar-piezas): a part is painted through {@link ComponentDrawing} in each of the
 * eight orientations into a {@link GlyphRecordingGraphics}, and no text may come out mirrored. For a mirrored
 * orientation the body itself must be drawn mirrored, so a part that ignored the mirror would not pass. Every
 * painter's test may call {@link #assertTextsReadableInEveryOrientation}.
 */
final class MirroredPainting {

    private static final GridPoint POSITION = new GridPoint(16, 16);
    private static final int IMAGE_SIZE = 512;

    private MirroredPainting() {
    }

    /** {@code type} with {@code parameters} painted in {@code orientation}, with what it drew recorded. */
    static GlyphRecordingGraphics painted(PainterRegistry painters, ComponentType type,
                                          Map<String, Object> parameters, VisibleState state,
                                          Orientation orientation) {
        Component component = type.newComponent(new ElementId("mirror-check"), POSITION, orientation, parameters,
                "");
        GlyphRecordingGraphics graphics = GlyphRecordingGraphics.onImage(IMAGE_SIZE, IMAGE_SIZE);
        try {
            ComponentDrawing.paint(graphics, type, component, state, ColorScheme.LIGHT, painters);
        } finally {
            graphics.dispose();
        }
        return graphics;
    }

    /** The box of {@code type} placed as {@link #painted} places it, in the image's pixels. */
    static Rectangle2D placedBox(ComponentType type, Map<String, Object> parameters, Orientation orientation) {
        Component component = type.newComponent(new ElementId("mirror-check"), POSITION, orientation, parameters,
                "");
        return ComponentDrawing.documentBounds(type, component);
    }

    /** Where the local point ({@code localX}, {@code localY}), in pixels, of the placed part lands in the image. */
    static Point2D placedPoint(ComponentType type, Map<String, Object> parameters, Orientation orientation,
                               double localX, double localY) {
        Component component = type.newComponent(new ElementId("mirror-check"), POSITION, orientation, parameters,
                "");
        return PartTransform.placement(type, component).transform(new Point2D.Double(localX, localY), null);
    }

    /**
     * Paints {@code type} in all eight orientations and checks that no text is drawn mirrored and that the body of a
     * mirrored orientation is drawn mirrored; returns how many texts were drawn in all, so a caller can check that
     * the part draws texts at all.
     */
    static int assertTextsReadableInEveryOrientation(PainterRegistry painters, ComponentType type,
                                                     Map<String, Object> parameters, VisibleState state) {
        return assertTextsReadableIn(painters, type, parameters, state, Orientation.all());
    }

    /** As {@link #assertTextsReadableInEveryOrientation} but only in {@code orientations}. */
    static int assertTextsReadableIn(PainterRegistry painters, ComponentType type, Map<String, Object> parameters,
                                     VisibleState state, List<Orientation> orientations) {
        int texts = 0;
        for (Orientation orientation : orientations) {
            GlyphRecordingGraphics graphics = painted(painters, type, parameters, state, orientation);
            String part = type.id() + " " + parameters + " in " + orientation;
            for (GlyphRecordingGraphics.GlyphRun run : graphics.glyphRuns()) {
                assertThat(run.mirrored()).as("«%s» of %s drawn mirrored with %s", run.text(), part,
                        run.transform()).isFalse();
            }
            if (orientation.mirrored()) {
                assertThat(graphics.shapeTransforms()).as("the body of %s is drawn mirrored", part)
                        .anyMatch(MirroredPainting::flips);
            }
            texts += graphics.glyphRuns().size();
        }
        return texts;
    }

    private static boolean flips(AffineTransform transform) {
        return transform.getDeterminant() < 0;
    }
}
