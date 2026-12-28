package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.ui.theme.ReadableColors;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * The pieces the faces of the CPU parts and of the Game Boy's other parts are made of, in local pixels: a titled panel
 * like the memories' windows, a cell that is lit when its value changed, a lamp, and the texts (upright, along the
 * part's own x axis). Each one is drawn where its caller says: none knows a part's layout.
 * Every colour comes from the {@link ColorScheme} given, read when it paints.
 */
final class PartPanels {

    /** Between two notes that share a line of a face. */
    static final String NOTES_SEPARATOR = " · ";
    /** The height of a panel's title strip. */
    static final double TITLE_STRIP = 18;
    static final float PANEL_TITLE_SIZE = 7f;
    static final float VALUE_SIZE = 10f;
    static final float SMALL_SIZE = 8f;
    /** The little letters of the cells and notes, and the pair names and 16-bit values: a step off the small size. */
    static final float LETTER_SIZE = SMALL_SIZE - 1;
    static final float PAIR_SIZE = SMALL_SIZE + 1;
    /** The smallest a text is shrunk to so that it fits. */
    static final float SMALLEST_SIZE = 6.5f;

    /** How far a cell's label sits from its left edge and its value from its right one. */
    record CellInsets(double label, double value) {
    }

    private static final double PANEL_ARC = 5;
    /** How far a panel's title sits from its left edge. */
    private static final double TITLE_LEFT = 8;
    private static final double CELL_ARC = 3;
    private static final int PANEL_FILL_ALPHA = 26;
    private static final int PANEL_LINE_ALPHA = 80;
    private static final int DIM_ALPHA = 150;
    /** The lamp of a flag: a glow around a disc, and the glow's strength. */
    private static final double LAMP_GLOW_RADIUS = 11;
    private static final double LAMP_RADIUS = 7;
    private static final int LAMP_GLOW_ALPHA = 70;
    private static final String LAMP_ON_DIGIT = "1";
    private static final String LAMP_OFF_DIGIT = "0";
    private static final BasicStroke THIN = new BasicStroke(1f);
    private static final BasicStroke LAMP_RIM = new BasicStroke(1.5f);
    private static final BasicStroke WENT_OUT_RIM = new BasicStroke(2.5f);
    private static final Font MONOSPACED_BOLD = new Font(Font.MONOSPACED, Font.BOLD, 10);
    private static final Font MONOSPACED = new Font(Font.MONOSPACED, Font.PLAIN, 10);

    private PartPanels() {
    }

    /**
     * What a changed value is lit with: the scheme's warning gold, since the memories' blue and orange
     * are accesses.
     */
    static Color lit(ColorScheme scheme) {
        return scheme.warning();
    }

    /** The colour of what is read and of what is written, as the memories use them. */
    static Color read(ColorScheme scheme) {
        return scheme.memoryRead();
    }

    static Color write(ColorScheme scheme) {
        return scheme.memoryWrite();
    }

    /** The colour of a stopped part: the scheme's conflict red. */
    static Color stopped(ColorScheme scheme) {
        return scheme.wireConflict();
    }

    /**
     * A colour for a text of {@code color}'s meaning that reads on the panel: the colour itself, darkened
     * if needed.
     */
    static Color readable(Color color, ColorScheme scheme) {
        return ReadableColors.readableOn(color, scheme.componentFill());
    }

    /** The muted text of labels. */
    static Color dim(ColorScheme scheme) {
        return PainterSupport.withAlpha(scheme.text(), DIM_ALPHA);
    }

    /** A panel with its title in small capitals at the top left of its strip. */
    static void panel(Graphics2D graphics, Rectangle2D area, String title, ColorScheme scheme) {
        RoundRectangle2D shape = new RoundRectangle2D.Double(area.getX(), area.getY(), area.getWidth(),
                area.getHeight(), PANEL_ARC, PANEL_ARC);
        graphics.setColor(PainterSupport.withAlpha(scheme.text(), PANEL_FILL_ALPHA));
        graphics.fill(shape);
        graphics.setColor(PainterSupport.withAlpha(scheme.text(), PANEL_LINE_ALPHA));
        graphics.setStroke(THIN);
        graphics.draw(shape);
        graphics.draw(new Line2D.Double(area.getX(), area.getY() + TITLE_STRIP, area.getMaxX(),
                area.getY() + TITLE_STRIP));
        text(graphics, title, area.getX() + TITLE_LEFT, area.getY() + TITLE_STRIP / 2, PANEL_TITLE_SIZE, dim(scheme),
                PainterSupport.ALIGN_LEFT, false);
    }

    /** A rounded cell: dark, or {@code lit} when its value changed. */
    private static void cell(Graphics2D graphics, Rectangle2D area, boolean lit, ColorScheme scheme) {
        graphics.setColor(lit ? lit(scheme) : scheme.background());
        graphics.fill(new RoundRectangle2D.Double(area.getX(), area.getY(), area.getWidth(), area.getHeight(),
                CELL_ARC, CELL_ARC));
    }

    /**
     * A {@link #cell} with its {@code label} at the left, dim unless the cell is lit, and its monospaced {@code value}
     * at the right: a register and what it holds.
     */
    static void valueCell(Graphics2D graphics, Rectangle2D area, String label, float labelSize, String value,
                          boolean lit, CellInsets insets, ColorScheme scheme) {
        cell(graphics, area, lit, scheme);
        text(graphics, label, area.getX() + insets.label(), area.getCenterY(), labelSize,
                lit ? textOn(true, scheme) : dim(scheme), PainterSupport.ALIGN_LEFT, false);
        text(graphics, value, area.getMaxX() - insets.value(), area.getCenterY(), VALUE_SIZE, textOn(lit, scheme),
                PainterSupport.ALIGN_RIGHT, true);
    }

    /** The colour of the text drawn on a cell: the normal one, or a readable one on the lit gold. */
    static Color textOn(boolean lit, ColorScheme scheme) {
        return lit ? ReadableColors.readableOn(scheme.text(), lit(scheme)) : scheme.text();
    }

    /**
     * A flag lamp: a glowing disc when it is 1 (the glow shows it is lit), a dark one when 0, with its
     * digit inside; {@code changed} (this cycle) lights a lamp that came on and rims in the lit colour one that went
     * out.
     */
    static void lamp(Graphics2D graphics, double centerX, double centerY, boolean set, boolean changed,
                     ColorScheme scheme) {
        Color on = changed ? lit(scheme) : scheme.wireOne();
        if (set) {
            graphics.setColor(PainterSupport.withAlpha(on, LAMP_GLOW_ALPHA));
            graphics.fill(disc(centerX, centerY, LAMP_GLOW_RADIUS));
        }
        graphics.setColor(set ? on : scheme.background());
        graphics.fill(disc(centerX, centerY, LAMP_RADIUS));
        boolean wentOut = changed && !set;
        graphics.setColor(set ? scheme.componentStroke() : wentOut ? lit(scheme) : dim(scheme));
        graphics.setStroke(wentOut ? WENT_OUT_RIM : LAMP_RIM);
        graphics.draw(disc(centerX, centerY, LAMP_RADIUS));
        text(graphics, set ? LAMP_ON_DIGIT : LAMP_OFF_DIGIT, centerX, centerY, SMALL_SIZE,
                set ? ReadableColors.readableOn(scheme.text(), on) : dim(scheme), PainterSupport.ALIGN_CENTER, true);
    }

    private static Ellipse2D disc(double centerX, double centerY, double radius) {
        return new Ellipse2D.Double(centerX - radius, centerY - radius, 2 * radius, 2 * radius);
    }

    /**
     * {@code text} upright on screen with its {@code alignment} along the part's own x axis, centred vertically on
     * ({@code x}, {@code y}); {@code monospaced} for hexadecimal values and the name of an instruction.
     */
    static void text(Graphics2D graphics, String text, double x, double y, float size, Color color,
                     double alignment, boolean monospaced) {
        Font font = monospaced ? MONOSPACED_BOLD : PainterSupport.BASE_FONT;
        PainterSupport.uprightText(graphics, text, x, y, size, color, PainterSupport.alongLocalX(graphics, alignment),
                font);
    }

    /** The width {@code text} takes at {@code size}, as {@link #text} would draw it. */
    static double width(Graphics2D graphics, String text, float size, boolean monospaced) {
        Font font = (monospaced ? MONOSPACED_BOLD : PainterSupport.BASE_FONT).deriveFont(size);
        return FallbackText.width(graphics.getFontMetrics(font), text, graphics);
    }

    /** {@code size}, or a smaller one (never under {@link #SMALLEST_SIZE}) so that {@code text} fits {@code room}. */
    static float fitted(Graphics2D graphics, String text, float size, boolean monospaced, double room) {
        double needed = width(graphics, text, size, monospaced);
        return needed <= room ? size : (float) Math.max(SMALLEST_SIZE, size * room / needed);
    }

    /** {@code text} cut at its spaces into lines that each fit {@code room} (a longer word keeps its own line). */
    static List<String> wrapped(Graphics2D graphics, String text, float size, boolean monospaced, double room) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String longer = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && width(graphics, longer, size, monospaced) > room) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(longer);
            }
        }
        lines.add(line.toString());
        return lines;
    }

    /**
     * {@code notes} of a face, in little letters, as many to a line as fit {@code room} with
     * {@link #NOTES_SEPARATOR} between them; no line without notes.
     */
    static List<String> packed(Graphics2D graphics, List<String> notes, double room) {
        List<String> lines = new ArrayList<>();
        String current = "";
        for (String note : notes) {
            String joined = current.isEmpty() ? note : current + NOTES_SEPARATOR + note;
            if (!current.isEmpty() && width(graphics, joined, LETTER_SIZE, false) > room) {
                lines.add(current);
                current = note;
            } else {
                current = joined;
            }
        }
        if (!current.isEmpty()) {
            lines.add(current);
        }
        return lines;
    }

    /** The same as {@link #text}, in the monospaced font without bold (the 16-bit values, quieter than the halves). */
    static void quietText(Graphics2D graphics, String text, double x, double y, float size, Color color,
                          double alignment) {
        PainterSupport.uprightText(graphics, text, x, y, size, color, PainterSupport.alongLocalX(graphics, alignment),
                MONOSPACED);
    }
}
