package cl.almejo.vsim.ui.paint;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

/**
 * The icons of the Game Boy parts and the Game pad, on the square of {@link IconDrawing}: chips with a name, a sprite,
 * a gear or a loudspeaker, and the cartridge and the control with their own outlines.
 */
final class GameBoyIcons {

    static final IconDrawing CORE = ChipIcon.named("SM", "83");
    static final IconDrawing VIDEO = ChipIcon.with(GameBoyIcons::paintScreen);
    static final IconDrawing SYSTEM = ChipIcon.with(GameBoyIcons::paintGear);
    static final IconDrawing SOUND = ChipIcon.with(GameBoyIcons::paintLoudspeaker);
    static final IconDrawing CARTRIDGE = GameBoyIcons::paintCartridge;
    static final IconDrawing GAME_PAD = GameBoyIcons::paintGamePad;

    private static final double CENTER = IconDrawing.SIZE / 2;

    private static final List<String> SPRITE = List.of(
            "..##..",
            ".####.",
            "##..##",
            "######",
            ".#..#.",
            "#.##.#");
    private static final double SPRITE_START = 7.2;
    private static final double SPRITE_PIXEL = 1.6;

    private static final int GEAR_TEETH = 8;
    private static final double GEAR_RADIUS = 6.7;
    private static final double GEAR_WHEEL = 5;
    private static final double GEAR_HOLE = 2.2;
    private static final double GEAR_TOOTH = 2.7;

    private static final double WAVE_CENTER_X = 12.2;
    private static final double[] WAVE_RADII = {3, 5.7};
    private static final double WAVE_ANGLE = 96;

    private static final int CONTACTS = 4;
    private static final double CONTACT_STEP = 3;

    private GameBoyIcons() {
    }

    private static void paintScreen(Graphics2D graphics, ColorScheme scheme) {
        graphics.setColor(scheme.displayBackground());
        graphics.fill(new RoundRectangle2D.Double(5.7, 5.2, 12.6, 13.6, 1.5, 1.5));
        graphics.setColor(ChipIcon.standingOut(scheme.wireOne(), scheme.displayBackground()));
        Area sprite = new Area();
        for (int row = 0; row < SPRITE.size(); row++) {
            for (int column = 0; column < SPRITE.get(row).length(); column++) {
                if (SPRITE.get(row).charAt(column) == '#') {
                    sprite.add(new Area(new Rectangle2D.Double(SPRITE_START + column * SPRITE_PIXEL,
                            SPRITE_START + row * SPRITE_PIXEL, SPRITE_PIXEL, SPRITE_PIXEL)));
                }
            }
        }
        graphics.fill(sprite);
    }

    private static void paintGear(Graphics2D graphics, ColorScheme scheme) {
        Area gear = new Area(circle(CENTER, CENTER, GEAR_WHEEL));
        for (int tooth = 0; tooth < GEAR_TEETH; tooth++) {
            Area shape = new Area(new Rectangle2D.Double(CENTER - GEAR_TOOTH / 2, CENTER - GEAR_RADIUS, GEAR_TOOTH,
                    GEAR_RADIUS));
            shape.transform(AffineTransform.getRotateInstance(2 * Math.PI * tooth / GEAR_TEETH, CENTER,
                    CENTER));
            gear.add(shape);
        }
        gear.subtract(new Area(circle(CENTER, CENTER, GEAR_HOLE)));
        graphics.setColor(ChipIcon.signColor(scheme));
        graphics.fill(gear);
    }

    private static void paintLoudspeaker(Graphics2D graphics, ColorScheme scheme) {
        Path2D loudspeaker = new Path2D.Double();
        loudspeaker.moveTo(5.9, 9.7);
        loudspeaker.lineTo(8.7, 9.7);
        loudspeaker.lineTo(12.1, 6.7);
        loudspeaker.lineTo(12.1, 17.3);
        loudspeaker.lineTo(8.7, 14.3);
        loudspeaker.lineTo(5.9, 14.3);
        loudspeaker.closePath();
        graphics.setColor(ChipIcon.signColor(scheme));
        graphics.fill(loudspeaker);
        graphics.setStroke(ChipIcon.OUTLINE);
        for (double radius : WAVE_RADII) {
            graphics.draw(new Arc2D.Double(WAVE_CENTER_X - radius, CENTER - radius, 2 * radius, 2 * radius,
                    -WAVE_ANGLE / 2, WAVE_ANGLE, Arc2D.OPEN));
        }
    }

    /** The cartridge as it is held: the notch top right, two grip ridges, the label and the contacts at the bottom. */
    private static void paintCartridge(Graphics2D graphics, ColorScheme scheme) {
        Path2D outline = new Path2D.Double();
        outline.moveTo(3.5, 2);
        outline.lineTo(17.5, 2);
        outline.lineTo(17.5, 4.5);
        outline.lineTo(20.5, 4.5);
        outline.lineTo(20.5, 20);
        outline.quadTo(20.5, 22, 18.5, 22);
        outline.lineTo(5.5, 22);
        outline.quadTo(3.5, 22, 3.5, 20);
        outline.closePath();
        ChipIcon.paintBody(graphics, outline, scheme);
        graphics.setColor(ChipIcon.signColor(scheme));
        graphics.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.draw(new Line2D.Double(6.5, 5.2, 14.5, 5.2));
        graphics.draw(new Line2D.Double(6.5, 7.4, 14.5, 7.4));
        for (int contact = 0; contact < CONTACTS; contact++) {
            double x = 7.5 + contact * CONTACT_STEP;
            graphics.draw(new Line2D.Double(x, 18.8, x, 21.5));
        }
        graphics.setColor(ChipIcon.standingOut(scheme.memoryRead(), scheme.componentFill()));
        graphics.fill(new RoundRectangle2D.Double(6.2, 9.8, 11.6, 6.4, 1.5, 1.5));
    }

    private static void paintGamePad(Graphics2D graphics, ColorScheme scheme) {
        ChipIcon.paintBody(graphics, new RoundRectangle2D.Double(1.2, 5, 21.6, 14, 9, 9), scheme);
        graphics.setColor(ChipIcon.signColor(scheme));
        graphics.fill(new Rectangle2D.Double(4.4, 10.8, 7.2, 2.4));
        graphics.fill(new Rectangle2D.Double(6.8, 8.4, 2.4, 7.2));
        graphics.setColor(ChipIcon.standingOut(scheme.segmentOn(), scheme.componentFill()));
        graphics.fill(circle(15.1, 13.5, 1.9));
        graphics.fill(circle(19, 10.5, 1.9));
    }

    private static Ellipse2D circle(double centerX, double centerY, double radius) {
        return new Ellipse2D.Double(centerX - radius, centerY - radius, 2 * radius, 2 * radius);
    }
}
