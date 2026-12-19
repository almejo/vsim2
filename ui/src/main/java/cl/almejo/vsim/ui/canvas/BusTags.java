package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;

import java.awt.FontMetrics;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Where each bus's value is written, clear of the parts' bodies ({@link BusLabelPlacement}), kept for the next paint
 * of the same labels: a frame painted in several pieces places them once. EDT only.
 */
final class BusTags {

    /** Gap between a bus and its value, in document pixels. */
    private static final double GAP = 4;
    /** How far the tag's backdrop goes past its text on each side. */
    private static final double BACKDROP = 2;

    /** {@code text} written from {@code left} at {@code baseline}; its backdrop fills {@code box} (document pixels). */
    record Tag(String text, double left, double baseline, Rectangle2D box) {

        private static Tag of(BusLabels.BusLabel label, FontMetrics metrics, List<Rectangle2D> bodies) {
            double textWidth = metrics.stringWidth(label.text());
            int ascent = metrics.getAscent();
            int descent = metrics.getDescent();
            double left = label.vertical() ? label.x() + GAP : label.x() - textWidth / 2;
            double baseline = label.vertical() ? label.y() + (ascent - descent) / 2.0 : label.y() - GAP;
            Point2D spot = BusLabelPlacement.clearOf(new Point2D.Double(left, baseline), textWidth, ascent, descent,
                    GAP, bodies);
            return new Tag(label.text(), spot.getX(), spot.getY(), new Rectangle2D.Double(spot.getX() - BACKDROP,
                    spot.getY() - ascent, textWidth + 2 * BACKDROP, ascent + descent));
        }
    }

    private List<BusLabels.BusLabel> placedLabels = List.of();
    private FontMetrics placedWith;
    private Map<ElementId, Component> placedPreviews = Map.of();
    private List<Tag> tags = List.of();

    /**
     * The tags of {@code labels} (those {@link HighlightCache#busLabels} gives for {@code state}) written with
     * {@code metrics}, off the {@code bodies} of the parts as {@code state} shows them.
     */
    List<Tag> of(RenderState state, List<BusLabels.BusLabel> labels, FontMetrics metrics,
                 Supplier<List<Rectangle2D>> bodies) {
        if (labels.isEmpty()) {
            return List.of();
        }
        // another document or revision gives another list of labels, so their identity stands for both
        boolean known = labels == placedLabels && metrics.equals(placedWith)
                && state.previewedParts().equals(placedPreviews);
        if (!known) {
            List<Rectangle2D> clearOf = bodies.get();
            tags = labels.stream().map(label -> Tag.of(label, metrics, clearOf)).toList();
            placedLabels = labels;
            placedWith = metrics;
            placedPreviews = state.previewedParts();
        }
        return tags;
    }
}
