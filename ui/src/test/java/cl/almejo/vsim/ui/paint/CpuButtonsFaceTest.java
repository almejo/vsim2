package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.ui.paint.CpuButtonsFace.Control;
import cl.almejo.vsim.ui.paint.CpuButtonsFace.Look;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The buttons are one drawing for any CPU part: a test-only face of another size, not an SM83, gets them, their hit
 * test and their turns.
 */
class CpuButtonsFaceTest {

    /** Any part will do as the body: its size is not the Game Boy core's. */
    private static final ComponentType OTHER = StandardComponentTypes.registry()
            .require(StandardComponentTypes.GAME_BOY_SOUND);
    private static final Rectangle2D ROW = new Rectangle2D.Double(20, 30, 100, 24);

    /** A CPU face that is not the Game Boy's: a fixed row on whatever face it gets. */
    private static final class TestCpuPainter implements CpuButtonsPainter {

        @Override
        public Optional<Rectangle2D> buttonsRow(ComponentType type, Map<String, Object> parameters,
                                                double faceWidth, double faceHeight) {
            return Optional.of(ROW);
        }

        @Override
        public boolean stopped(VisibleState state) {
            return false;
        }

        @Override
        public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters,
                          VisibleState state, ColorScheme scheme, Look look) {
            CpuButtonsFace.paint(graphics, ROW, look, scheme);
        }
    }

    private static BufferedImage draw(Look look, ColorScheme scheme) {
        BufferedImage image = new BufferedImage(160, 90, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(scheme.componentFill());
        graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        new TestCpuPainter().paint(graphics, OTHER, Map.of(), VisibleState.NONE, scheme, look);
        graphics.dispose();
        return image;
    }

    /** A pixel of a button's fill, left of its icon. */
    private static Color fill(BufferedImage image, Control control) {
        Rectangle2D box = CpuButtonsFace.boxOf(ROW, control);
        return new Color(image.getRGB((int) box.getX() + 3, (int) box.getCenterY()));
    }

    private static int inked(BufferedImage image, Control control, Color background) {
        Rectangle2D box = CpuButtonsFace.boxOf(ROW, control);
        int count = 0;
        for (int x = (int) box.getX() + 3; x < box.getMaxX() - 3; x++) {
            for (int y = (int) box.getY() + 3; y < box.getMaxY() - 3; y++) {
                count += new Color(image.getRGB(x, y)).equals(background) ? 0 : 1;
            }
        }
        return count;
    }

    @Test
    void theFourButtonsGoInOrderWithoutOverlapping() {
        List<Rectangle2D> boxes = List.of(Control.values()).stream()
                .map(control -> CpuButtonsFace.boxOf(ROW, control)).toList();

        for (int index = 0; index < boxes.size(); index++) {
            assertThat(ROW.contains(boxes.get(index))).isTrue();
            if (index > 0) {
                assertThat(boxes.get(index).getX()).isGreaterThan(boxes.get(index - 1).getMaxX());
            }
        }
    }

    @Test
    void eachButtonDrawsItsOwnIcon() {
        BufferedImage image = draw(Look.NONE, ColorScheme.LIGHT);

        for (Control control : Control.values()) {
            assertThat(inked(image, control, fill(image, control))).as("%s", control).isPositive();
        }
    }

    @Test
    void theLitButtonTakesTheSchemesSelectionColourAtPaintTimeAndOnlyIt() {
        for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorSchemes.DARK)) {
            BufferedImage image = draw(new Look(Optional.of(Control.PLAY), Set.of()), scheme);

            assertThat(fill(image, Control.PLAY)).isEqualTo(scheme.selection());
            assertThat(fill(image, Control.PAUSE)).isNotEqualTo(scheme.selection());
        }
    }

    @Test
    void anOffButtonIsDrawnDimmed() {
        BufferedImage on = draw(Look.NONE, ColorScheme.LIGHT);
        BufferedImage off = draw(new Look(Optional.empty(), Set.of(Control.BACK)), ColorScheme.LIGHT);

        Rectangle2D box = CpuButtonsFace.boxOf(ROW, Control.BACK);
        int centre = (int) box.getCenterY();
        double darkestOn = darkest(on, box, centre);
        double darkestOff = darkest(off, box, centre);

        assertThat(darkestOff).isGreaterThan(darkestOn);
    }

    private static double darkest(BufferedImage image, Rectangle2D box, int y) {
        double darkest = 255 * 3;
        for (int x = (int) box.getX() + 3; x < box.getMaxX() - 3; x++) {
            Color color = new Color(image.getRGB(x, y));
            darkest = Math.min(darkest, color.getRed() + color.getGreen() + color.getBlue());
        }
        return darkest;
    }

    @Test
    void aPointOnAButtonIsThatButtonAndAGapOrOutsideIsNone() {
        for (Control control : Control.values()) {
            Rectangle2D box = CpuButtonsFace.boxOf(ROW, control);

            assertThat(CpuButtonsFace.controlAt(ROW, new Point2D.Double(box.getCenterX(), box.getCenterY()), 1))
                    .contains(control);
        }
        double gap = CpuButtonsFace.boxOf(ROW, Control.BACK).getMaxX() + 1;
        assertThat(CpuButtonsFace.controlAt(ROW, new Point2D.Double(gap, ROW.getCenterY()), 1)).isEmpty();
        assertThat(CpuButtonsFace.controlAt(ROW, new Point2D.Double(5, 5), 1)).isEmpty();
    }

    @Test
    void underTenPixelsHighOnScreenNoButtonIsClickable() {
        Point2D centre = new Point2D.Double(CpuButtonsFace.boxOf(ROW, Control.PLAY).getCenterX(), ROW.getCenterY());

        assertThat(CpuButtonsFace.controlAt(ROW, centre, 10 / ROW.getHeight())).contains(Control.PLAY);
        assertThat(CpuButtonsFace.controlAt(ROW, centre, 9.9 / ROW.getHeight())).isEmpty();
    }

    @Test
    void theButtonsAreFoundOnTheTestPartWhateverItsTurn() {
        TestCpuPainter painter = new TestCpuPainter();
        double width = OTHER.size().width() * PainterSupport.UNIT;
        double height = OTHER.size().height() * PainterSupport.UNIT;
        for (Rotation rotation : Rotation.values()) {
            Orientation orientation = new Orientation(rotation, false);
            UprightFace face = UprightFace.of(width, height, orientation);
            for (Control control : Control.values()) {
                Rectangle2D box = CpuButtonsFace.boxOf(ROW, control);
                Point2D body = face.faceToBody().transform(
                        new Point2D.Double(box.getCenterX(), box.getCenterY()), null);

                assertThat(painter.controlAt(OTHER, Map.of(), orientation, body, 1)).as("%s %s", control, rotation)
                        .contains(control);
            }
        }
    }
}
