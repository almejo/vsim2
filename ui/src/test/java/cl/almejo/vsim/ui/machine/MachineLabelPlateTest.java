package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.ColorSchemes;
import org.junit.jupiter.api.Test;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;

import static org.assertj.core.api.Assertions.assertThat;

/** An arrow's condition is drawn on a plate of the diagram's colour, so no line runs through its letters. */
class MachineLabelPlateTest {

    private static final int SIZE = 200;
    private static final String LABEL = "x1 / Z=1";

    @Test
    void aLineUnderALabelIsHiddenWhereThePlateIs() {
        ColorScheme scheme = ColorSchemes.LIGHT;
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(MachineColors.background(scheme));
        graphics.fillRect(0, 0, SIZE, SIZE);
        graphics.setColor(Color.BLACK);
        graphics.setStroke(new BasicStroke(3f));
        Point2D anchor = new Point2D.Double(SIZE / 2.0, SIZE / 2.0);
        graphics.drawLine(0, SIZE / 2, SIZE, SIZE / 2);
        graphics.setFont(MachineDiagramPainter.labelFont());
        FontMetrics metrics = graphics.getFontMetrics();

        MachineDiagramPainter.paintLabel(graphics, LABEL, anchor, Color.BLUE, scheme);
        graphics.dispose();

        int justInsideTheLeftEdge = (int) (anchor.getX() - metrics.stringWidth(LABEL) / 2.0) - 1;
        assertThat(image.getRGB(justInsideTheLeftEdge, SIZE / 2)).isEqualTo(MachineColors.background(scheme).getRGB());
        assertThat(image.getRGB(2, SIZE / 2)).as("the line stays outside the plate").isEqualTo(Color.BLACK.getRGB());
        assertThat(image.getRGB(SIZE - 3, SIZE / 2)).isEqualTo(Color.BLACK.getRGB());
    }
}
