package cl.almejo.vsim.ui.export;

import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.ui.canvas.PaintPolicy;
import cl.almejo.vsim.ui.paint.ColorScheme;

import java.awt.Color;
import java.awt.Graphics2D;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A {@link ContentPicture} in {@code scheme}'s colours as a {@link PaintedImage}: what the exports and sheets paint.
 */
public final class ContentImage implements PaintedImage {

    private final ContentPicture picture;
    private final ColorScheme scheme;

    public ContentImage(ContentPicture picture, ColorScheme scheme) {
        this.picture = Objects.requireNonNull(picture, "picture");
        this.scheme = Objects.requireNonNull(scheme, "scheme");
    }

    @Override
    public Bounds gridBounds() {
        return picture.gridBounds();
    }

    @Override
    public int width(double scale) {
        return pixels(gridBounds().width(), scale);
    }

    @Override
    public int height(double scale) {
        return pixels(gridBounds().height(), scale);
    }

    private static int pixels(int units, double scale) {
        return (int) Math.ceil(units * GridPoint.PIXELS_PER_UNIT * scale);
    }

    @Override
    public void paint(Graphics2D graphics, double scale) {
        paint(graphics, scale, PaintPolicy.IMAGE, true);
    }

    @Override
    public void paint(Graphics2D graphics, double scale, PaintPolicy policy, boolean fillsBackground) {
        if (fillsBackground) {
            graphics.setColor(policy.monochrome() ? Color.WHITE : scheme.background());
            graphics.fillRect(0, 0, width(scale), height(scale));
        }
        Bounds bounds = gridBounds();
        graphics.scale(scale, scale);
        graphics.translate(-bounds.x() * GridPoint.PIXELS_PER_UNIT, -bounds.y() * GridPoint.PIXELS_PER_UNIT);
        picture.paint(graphics, scheme, policy.monochrome());
    }

    /** A picture has no elements to leave out: every sheet gets the whole of it, and the clip cuts. */
    @Override
    public PaintedImage only(Set<ElementId> ids) {
        return this;
    }

    @Override
    public Map<ElementId, Bounds> drawnBounds() {
        return Map.of();
    }
}
