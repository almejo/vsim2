package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.function.Supplier;

/**
 * A viewer of rows of the same height in monospaced text, painting only the rows in view (it sits in a scroll pane).
 */
abstract class GameBoyRowList extends GameBoyLiveViewer {

    /** The width a scroll pane around a list leaves for its bar, before the interface size. */
    static final int SCROLL_BAR_ROOM = 24;

    GameBoyRowList(Supplier<GameBoyVideoState> source, Supplier<ColorScheme> scheme) {
        super(source, scheme);
    }

    /** The height of every row. */
    abstract int rowHeight();

    final Font textFont() {
        Font base = getFont();
        return new Font(Font.MONOSPACED, Font.PLAIN, base == null ? UIScale.scale(12) : base.getSize());
    }

    /** The first and the last of the {@code count} rows the clip of {@code painter} reaches, as {first, last}. */
    final int[] rowsInView(Graphics2D painter, int count) {
        Rectangle clip = painter.getClipBounds() == null ? new Rectangle(getPreferredSize()) : painter.getClipBounds();
        return new int[] {Math.max(0, clip.y / rowHeight()),
                Math.min(count - 1, (clip.y + clip.height) / rowHeight())};
    }

    /** The row at height {@code y} of {@code count} rows, or −1. */
    final int rowAt(int y, int count) {
        int row = y / rowHeight();
        return y < 0 || row >= count ? -1 : row;
    }

    /** Fills the row starting at {@code top} with {@code color} made see-through. */
    final void tint(Graphics2D painter, Color color, int alpha, int top) {
        painter.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
        painter.fillRect(0, top, getWidth(), rowHeight());
    }

    /** The baseline of text centred in the row starting at {@code top}. */
    final int baseline(Graphics2D painter, int top) {
        FontMetrics metrics = painter.getFontMetrics();
        return top + (rowHeight() + metrics.getAscent() - metrics.getDescent()) / 2;
    }
}
