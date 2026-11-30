package cl.almejo.vsim.ui.whatsnew;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;

/**
 * A picture drawn shrunk to a box in the screen's pixels (twice the box on a screen scaled 200 %), with a good
 * interpolation ({@link TutorialPictures#scaled}); the shrunk picture is kept while the picture and the box stay the
 * same. The tutorial's page picture and its big picture paint through one each.
 */
final class ScaledPicture {

    private BufferedImage scaled;
    private BufferedImage scaledFrom;

    /** Draws {@code image} into the box {@code width} × {@code height} at the painter's origin. */
    void paint(Graphics2D painter, BufferedImage image, int width, int height) {
        AffineTransform screen = painter.getTransform();
        int pixelsWide = Math.max(1, (int) Math.round(width * screen.getScaleX()));
        int pixelsHigh = Math.max(1, (int) Math.round(height * screen.getScaleY()));
        if (scaled == null || scaledFrom != image || scaled.getWidth() != pixelsWide
                || scaled.getHeight() != pixelsHigh) {
            scaled = TutorialPictures.scaled(image, pixelsWide, pixelsHigh);
            scaledFrom = image;
        }
        painter.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        painter.drawImage(scaled, 0, 0, width, height, null);
    }
}
