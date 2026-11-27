package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.export.ContentPicture;
import cl.almejo.vsim.ui.machine.MachineDiagramPicture;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;

import javax.swing.JComponent;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The machine's diagram in steps 1 and 2, fitted to the room it gets: the picture the image export takes
 * ({@link MachineDiagramPicture}), on the diagram's background, in the colours of the scheme read at paint time.
 */
final class MachineDiagramView extends JComponent {

    private static final int PREFERRED_WIDTH = 420;
    private static final int PREFERRED_HEIGHT = 240;

    private final Optional<ContentPicture> picture;
    private final transient Supplier<ColorScheme> scheme;

    MachineDiagramView(StateMachine machine, Supplier<ColorScheme> scheme) {
        this.picture = MachineDiagramPicture.of(machine);
        this.scheme = scheme;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(UIScale.scale(PREFERRED_WIDTH), UIScale.scale(PREFERRED_HEIGHT));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        ColorScheme colours = scheme.get();
        Graphics2D target = (Graphics2D) graphics.create();
        try {
            target.setColor(colours.background());
            target.fillRect(0, 0, getWidth(), getHeight());
            picture.ifPresent(shown -> paintFitted(target, shown, colours));
        } finally {
            target.dispose();
        }
    }

    /** The picture scaled to fit, never above its own size, centred. */
    private void paintFitted(Graphics2D target, ContentPicture shown, ColorScheme colours) {
        Bounds bounds = shown.gridBounds();
        double width = (double) bounds.width() * GridPoint.PIXELS_PER_UNIT;
        double height = (double) bounds.height() * GridPoint.PIXELS_PER_UNIT;
        double scale = Math.min(1.0, Math.min(getWidth() / width, getHeight() / height));
        target.translate((getWidth() - width * scale) / 2, (getHeight() - height * scale) / 2);
        target.scale(scale, scale);
        target.translate(-(double) bounds.x() * GridPoint.PIXELS_PER_UNIT,
                -(double) bounds.y() * GridPoint.PIXELS_PER_UNIT);
        shown.paint(target, colours, false);
    }
}
