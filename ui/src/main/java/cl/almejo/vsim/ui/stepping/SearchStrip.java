package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.WordWrap;
import cl.almejo.vsim.ui.panels.CanvasNotice;
import cl.almejo.vsim.ui.panels.CardLook;
import cl.almejo.vsim.ui.panels.ComponentEvents;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ComponentListener;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;
import java.util.List;
import java.util.Objects;

/**
 * The strip over the top centre of the circuit while a search for a wire's change goes on («Buscando el próximo cambio
 * de «Lleno»… t = 12.345» and «Detener (Esc)», spec 2026-12-16-hasta-que-cambie-un-cable §3.3): it says what is
 * happening when a search takes a while, and its button stops it. It lives in the window's layered pane, so nothing
 * under it moves, and looks like the other notices over the canvas ({@link CanvasNotice}: the tooltip colours of the
 * theme, read when it paints). Its sizes follow the interface size: they are measured in text heights. The button
 * takes no focus: the canvas keeps the keyboard, and Esc is the keyboard's way to stop. One per view; {@link #show}
 * again only changes the text and what the button runs. EDT only.
 */
final class SearchStrip {

    /** The text height the paddings below are given at, in pixels (the standard interface size). */
    private static final float REFERENCE_TEXT_HEIGHT = 16f;
    private static final int MARGIN = 16;
    private static final int PADDING_X = 14;
    private static final int PADDING_Y = 8;
    private static final int GAP = 10;

    private final JComponent over;
    private final StripPanel panel = new StripPanel();
    private final ComponentListener followsTheArea = ComponentEvents.onResized(this::reposition);
    private final HierarchyListener followsTheTab = this::hierarchyChanged;
    private Runnable onStop = () -> { };
    /** Between {@link #show} and {@link #hide}: the strip is wanted, though not shown while its tab is not. */
    private boolean wanted;
    /** The layered pane of the window the canvas is in now, while the strip is in it. */
    private JLayeredPane layers;

    /** A strip for the circuit area {@code over}; nothing is shown until {@link #show}. */
    SearchStrip(JComponent over) {
        this.over = Objects.requireNonNull(over, "over");
        panel.stopButton.addActionListener(event -> onStop.run());
    }

    /**
     * Shows {@code text} and, on the button, «Detener (Esc)» that runs {@code onStop}; when it is already shown, only
     * the text and the button's action change. It is over the canvas only while the canvas is showing (the window's
     * layered pane is above every tab) and follows it to another window; nothing happens for an area that is in none.
     */
    void show(String text, Runnable onStop) {
        this.onStop = Objects.requireNonNull(onStop, "onStop");
        panel.label.setText(Objects.requireNonNull(text, "text"));
        panel.stopButton.setText(Messages.text("wireChange.strip.stop"));
        if (!wanted) {
            wanted = true;
            over.addComponentListener(followsTheArea);
            over.addHierarchyListener(followsTheTab);
        }
        place();
    }

    /** Takes the strip away; twice is once. */
    void hide() {
        if (!wanted) {
            return;
        }
        wanted = false;
        over.removeComponentListener(followsTheArea);
        over.removeHierarchyListener(followsTheTab);
        place();
    }

    /** The text shown. */
    String text() {
        return panel.label.text();
    }

    /** The button that stops the search. */
    JButton stopButton() {
        return panel.stopButton;
    }

    /** The strip itself, where it sits over the area: for the layout and the tests. */
    JComponent component() {
        return panel;
    }

    private void hierarchyChanged(HierarchyEvent event) {
        long relevant = HierarchyEvent.SHOWING_CHANGED | HierarchyEvent.PARENT_CHANGED
                | HierarchyEvent.DISPLAYABILITY_CHANGED;
        if ((event.getChangeFlags() & relevant) != 0) {
            place();
        }
    }

    /** Puts the strip in the layered pane the canvas has now if it is wanted and shows; else takes it out. */
    private void place() {
        JRootPane rootPane = wanted && canvasShows() ? SwingUtilities.getRootPane(over) : null;
        JLayeredPane target = rootPane == null ? null : rootPane.getLayeredPane();
        if (target != layers) {
            if (layers != null) {
                Rectangle bounds = panel.getBounds();
                layers.remove(panel);
                layers.repaint(bounds);
            }
            layers = target;
            if (layers != null) {
                layers.add(panel, JLayeredPane.POPUP_LAYER);
            }
        }
        if (layers != null) {
            reposition();
        }
    }

    /** Whether the canvas and everything it is in is visible (another tab of the card layout hides it). */
    private boolean canvasShows() {
        for (Container ancestor = over; ancestor != null; ancestor = ancestor.getParent()) {
            if (!ancestor.isVisible()) {
                return false;
            }
        }
        return true;
    }

    /** Centred at the top of the area, never wider than the area less its margins: the text wraps instead. */
    private void reposition() {
        Point origin = SwingUtilities.convertPoint(over, 0, 0, layers);
        int room = Math.max(0, over.getWidth() - 2 * panel.scaled(MARGIN));
        Dimension size = panel.sizeFor(room);
        panel.setSize(Math.min(size.width, room), size.height);
        panel.setLocation(origin.x + (over.getWidth() - panel.getWidth()) / 2, origin.y + panel.scaled(MARGIN));
        panel.doLayout();
        panel.repaint();
    }

    /** The rounded dark panel: the text on the left, the button at the right edge, whole whatever the width. */
    private static final class StripPanel extends JComponent {

        private final StripText label = new StripText();
        private final JButton stopButton = new JButton();

        StripPanel() {
            setOpaque(false);
            setFocusable(false);
            stopButton.setFocusable(false);
            add(label);
            add(stopButton);
        }

        /** {@code pixels} at the reference text height, grown or shrunk with the interface size. */
        int scaled(int pixels) {
            float textHeight = getFontMetrics(CardLook.textFont()).getHeight();
            return Math.round(pixels * textHeight / REFERENCE_TEXT_HEIGHT);
        }

        @Override
        public Insets getInsets() {
            return new Insets(scaled(PADDING_Y), scaled(PADDING_X), scaled(PADDING_Y), scaled(PADDING_X));
        }

        /** What the strip around the button and the paddings takes, whatever the text. */
        private int fixedWidth() {
            Insets insets = getInsets();
            return insets.left + scaled(GAP) + stopButton.getPreferredSize().width + insets.right;
        }

        /** The size at {@code maxWidth}: one line when the text fits, else wrapped into as many as it needs. */
        Dimension sizeFor(int maxWidth) {
            Insets insets = getInsets();
            int textWidth = label.wrapTo(Math.max(1, maxWidth - fixedWidth()));
            return new Dimension(fixedWidth() + textWidth, insets.top + insets.bottom
                    + Math.max(label.wrappedHeight(), stopButton.getPreferredSize().height));
        }

        @Override
        public Dimension getPreferredSize() {
            return sizeFor(Integer.MAX_VALUE);
        }

        /** The button at the right edge keeps its whole size; the text gets what is left. */
        @Override
        public void doLayout() {
            Insets insets = getInsets();
            Dimension button = stopButton.getPreferredSize();
            int height = getHeight() - insets.top - insets.bottom;
            int buttonWidth = Math.min(button.width, Math.max(0, getWidth() - insets.left - insets.right));
            stopButton.setBounds(getWidth() - insets.right - buttonWidth, insets.top + (height - button.height) / 2,
                    buttonWidth, button.height);
            int textWidth = Math.max(0, stopButton.getX() - scaled(GAP) - insets.left);
            label.wrapTo(Math.max(1, textWidth));
            label.setBounds(insets.left, insets.top, textWidth, height);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D painter = (Graphics2D) graphics.create();
            try {
                painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int corner = scaled(CardLook.CORNER);
                painter.setColor(CanvasNotice.toastBackground());
                painter.fillRoundRect(0, 0, getWidth(), getHeight(), corner, corner);
                painter.setColor(CanvasNotice.toastOutline());
                painter.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, corner, corner);
            } finally {
                painter.dispose();
            }
        }
    }

    /**
     * The strip's text in the tooltip foreground of the theme and the label font, read when it paints; a text wider
     * than its room breaks into lines at the spaces, so the time that moves is never the part that is cut.
     */
    private static final class StripText extends JComponent {

        private String text = "";
        private List<String> lines = List.of("");

        void setText(String newText) {
            text = newText;
            lines = List.of(newText);
        }

        String text() {
            return text;
        }

        /** Breaks the text to {@code width} (one line when it fits); returns the width of its widest line. */
        int wrapTo(int width) {
            FontMetrics metrics = getFontMetrics(CardLook.textFont());
            lines = metrics.stringWidth(text) <= width ? List.of(text)
                    : List.copyOf(WordWrap.lines(text.split(" "), metrics, width));
            return lines.stream().mapToInt(metrics::stringWidth).max().orElse(0);
        }

        int wrappedHeight() {
            return lines.size() * getFontMetrics(CardLook.textFont()).getHeight();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D painter = (Graphics2D) graphics.create();
            try {
                painter.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                painter.setFont(CardLook.textFont());
                painter.setColor(CanvasNotice.toastForeground());
                FontMetrics metrics = painter.getFontMetrics();
                int top = (getHeight() - wrappedHeight()) / 2 + metrics.getAscent();
                for (int index = 0; index < lines.size(); index++) {
                    painter.drawString(lines.get(index), 0, top + index * metrics.getHeight());
                }
            } finally {
                painter.dispose();
            }
        }
    }
}
