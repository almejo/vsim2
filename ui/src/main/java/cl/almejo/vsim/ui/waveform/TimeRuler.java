package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;

import javax.swing.JComponent;
import javax.swing.ToolTipManager;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * The ruler above the traces: 1-2-5 ticks in simulation units (none before t = 0), «t = …» (the current time) at the
 * right end, or beside the handle of now when that is there, and «cursor t = …» next to the cursor. Dragging the
 * handle of now moves the simulation ({@link NowMouse}), dragging the rest pans the time axis; its tooltip says since
 * when the history is complete.
 */
final class TimeRuler extends JComponent {

    /** Taller than the ruler was, so the handle of now fits under the tick numbers (the spec says how much). */
    private static final int RULER_HEIGHT = 30;
    private static final int TICK_LENGTH = 6;
    /** Between the mark of a tick and its number. */
    private static final int TICK_GAP = 3;
    private static final int PADDING = 4;

    /** The height of the ruler at the current interface size. */
    static int rulerHeight() {
        return WaveformPainter.scaled(RULER_HEIGHT);
    }

    private final WaveformPanel panel;
    private int dragX;

    TimeRuler(WaveformPanel panel) {
        this.panel = panel;
        setOpaque(true);
        ToolTipManager.sharedInstance().registerComponent(this);
        new NowMouse(panel, this, NowHandle.Zone.RULER, Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR)) {
            @Override
            void pressedElsewhere(MouseEvent press) {
                dragX = press.getX();
            }

            @Override
            void draggedElsewhere(MouseEvent event) {
                panel.scrollBy(dragX - event.getX());
                dragX = event.getX();
            }
        }.install();
    }

    /** «cursor t = 1 234» while a cursor is set. */
    Optional<String> cursorLabel() {
        OptionalLong cursor = panel.axis().cursor();
        return cursor.isPresent()
                ? Optional.of(Messages.format("waveform.cursorTime", TimeAxis.format(cursor.getAsLong())))
                : Optional.empty();
    }

    /** The axis ticks the ruler labels: none before t = 0, where nothing is ever recorded. */
    List<Long> visibleTicks() {
        return panel.axis().ticks().stream().filter(tick -> tick >= 0).toList();
    }

    @Override
    public String getToolTipText(MouseEvent event) {
        return panel.grabsNow(event.getPoint(), NowHandle.Zone.RULER) ? panel.nowToolTip() : panel.rulerToolTip();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(100, rulerHeight());
    }

    /** Where «t = …» goes: at the right end, or just before the body of the handle where they would meet. */
    private Rectangle timeLabelPlace(FontMetrics metrics, String label, NowHandle.Place handlePlace) {
        int width = metrics.stringWidth(label) + 2 * PADDING;
        Rectangle handle = NowHandle.outline(handlePlace).getBounds();
        boolean meet = handle.x < getWidth() && handle.x + handle.width > getWidth() - width;
        return new Rectangle((meet ? handle.x : getWidth()) - width, 0, width, labelHeight(metrics));
    }

    private static int labelHeight(FontMetrics metrics) {
        return metrics.getHeight() + 2;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D graphics2D = (Graphics2D) graphics.create();
        try {
            ColorScheme scheme = panel.scheme();
            TimeAxis axis = panel.axis();
            graphics2D.setColor(scheme.diagramBackground());
            graphics2D.fillRect(0, 0, getWidth(), getHeight());
            graphics2D.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            FontMetrics metrics = graphics2D.getFontMetrics();
            int baseline = metrics.getAscent() + 2;
            WaveMarks marks = panel.marks();
            NowHandle.Place handlePlace = new NowHandle.Place(
                    WaveformPainter.nowMiddle(axis, marks.now(), getWidth()), getWidth(), getHeight());
            String now = TimeAxis.timeLabel(panel.displayed().time());
            Rectangle nowPlace = timeLabelPlace(metrics, now, handlePlace);
            graphics2D.setColor(scheme.diagramTrace());
            paintTicks(graphics2D, axis, metrics, baseline, nowPlace);
            graphics2D.drawString(now, nowPlace.x + PADDING, baseline);
            paintCursorMark(graphics2D, scheme, axis, metrics, baseline);
            // over the cursor: after a step both are at now, and the handle is what can be dragged
            NowHandle.paint(graphics2D, scheme, marks, handlePlace);
        } finally {
            graphics2D.dispose();
        }
    }

    /** The marks and numbers of the ticks, but for the numbers that would be under the label of now. */
    private void paintTicks(Graphics2D graphics, TimeAxis axis, FontMetrics metrics, int baseline,
                            Rectangle nowPlace) {
        for (long tick : visibleTicks()) {
            int x = (int) Math.floor(axis.xOf(tick));
            graphics.drawLine(x, getHeight() - WaveformPainter.scaled(TICK_LENGTH), x, getHeight());
            String number = TimeAxis.format(tick);
            if (!nowPlace.intersects(x + TICK_GAP, 0, metrics.stringWidth(number), nowPlace.height)) {
                graphics.drawString(number, x + TICK_GAP, baseline);
            }
        }
    }

    /** The cursor's line, with «cursor t = …» beside it, while a cursor is set. */
    private void paintCursorMark(Graphics2D graphics, ColorScheme scheme, TimeAxis axis, FontMetrics metrics,
                                 int baseline) {
        Optional<String> label = cursorLabel();
        if (label.isEmpty()) {
            return;
        }
        int x = (int) Math.floor(axis.xOf(axis.cursor().getAsLong()));
        int labelWidth = metrics.stringWidth(label.get());
        graphics.setColor(scheme.selection());
        graphics.drawLine(x, 0, x, getHeight());
        graphics.fillRect(x + 1, 0, labelWidth + 2 * PADDING, labelHeight(metrics));
        graphics.setColor(scheme.diagramBackground());
        graphics.drawString(label.get(), x + 1 + PADDING, baseline);
    }
}
