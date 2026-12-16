package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.theme.ReadableColors;

import javax.swing.UIManager;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.Optional;

/**
 * What the waveforms write in the strip under their rows, free while the plot is taller than them, so no row's value is
 * covered: «sin historia» next to the edge of the saved history, and the time of now while it is dragged. Every size
 * goes through {@link WaveformPainter#scaled}.
 */
final class WaveFoot {

    private static final int PADDING = 4;
    private static final int GAP = 5;

    private WaveFoot() {
    }

    /**
     * «sin historia» in {@code foot} (the strip under the rows), ending at the edge of the hatched {@code part}; left
     * out when it does not fit there (the tooltip over that part says it).
     */
    static void paintNoHistoryLabel(Graphics2D graphics, ColorScheme scheme, Optional<WithoutHistory> part,
                                    Rectangle foot) {
        if (part.isEmpty() || !setSmallFont(graphics)) {
            return;
        }
        String label = Messages.text("waveform.noHistory");
        FontMetrics metrics = graphics.getFontMetrics();
        int padding = WaveformPainter.scaled(PADDING);
        double left = part.get().right() - metrics.stringWidth(label) - padding;
        if (left - padding < part.get().left() || !hasRoom(foot, metrics)) {
            return;
        }
        graphics.setColor(scheme.waveEdge());
        graphics.drawString(label, (float) left, foot.y + WaveformPainter.scaled(GAP) + metrics.getAscent());
    }

    /**
     * While now is dragged, its time under the line: in {@code foot} with room there, else at the bottom of what is
     * {@code visible} of the plot, over the rows (it is there only while dragging).
     */
    static void paintTimeChip(Graphics2D graphics, ColorScheme scheme, WaveMarks marks, TimeAxis axis, Rectangle foot,
                              Rectangle visible) {
        if (!marks.dragging() || !setSmallFont(graphics)) {
            return;
        }
        String time = TimeAxis.timeLabel(marks.now());
        FontMetrics metrics = graphics.getFontMetrics();
        int padding = WaveformPainter.scaled(PADDING);
        int width = metrics.stringWidth(time) + 2 * padding;
        int height = metrics.getHeight();
        int middle = WaveformPainter.nowMiddle(axis, marks.now(), foot.width);
        int left = Math.max(0, Math.min(middle - width / 2, foot.width - width));
        int top = hasRoom(foot, metrics) ? foot.y + WaveformPainter.scaled(GAP)
                : visible.y + visible.height - height;
        graphics.setColor(scheme.waveNow());
        graphics.fillRect(left, top, width, height);
        graphics.setColor(ReadableColors.readableOn(scheme.diagramBackground(), scheme.waveNow()));
        graphics.drawString(time, left + padding, top + metrics.getAscent());
    }

    private static boolean hasRoom(Rectangle foot, FontMetrics metrics) {
        return foot.height >= metrics.getHeight() + WaveformPainter.scaled(GAP);
    }

    /**
     * Sets on {@code graphics} the interface's font, a little smaller, as the values of the buses; false (and the font
     * left as it was) without a look and feel.
     */
    private static boolean setSmallFont(Graphics2D graphics) {
        Font font = UIManager.getFont("Label.font");
        if (font == null) {
            return false;
        }
        graphics.setFont(font.deriveFont(WaveformPainter.busTextSize()));
        return true;
    }
}
