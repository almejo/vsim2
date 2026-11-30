package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.Accessibles;
import cl.almejo.vsim.ui.panels.CardLook;
import cl.almejo.vsim.ui.panels.MouseClicks;
import cl.almejo.vsim.ui.theme.ThemeColors;
import com.formdev.flatlaf.util.UIScale;

import javax.accessibility.AccessibleContext;
import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GridLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;

/**
 * The step bar at the top of the tutorial's page: one numbered circle per page joined by a line, and the page's short
 * name under each circle, a little smaller than the label font so the bar fits the right panel (a name too wide for its
 * step wraps at its spaces, on two lines at most). The steps done and the current one are filled with the theme's
 * accent (the current one with a ring and a bold name), the steps to come are outlined in the muted colour. Colours
 * and fonts are read at paint time and every size scales with the interface; a click on a circle or on its name calls
 * {@code chosen} with its page, as do Enter and the space bar on a step that has the focus (a focus ring shows it);
 * each step is a button for a screen reader, named «Paso n de N: nombre». The step count is
 * not repeated under the bar: the right panel's header says it («Primeros pasos · 2 de 5»).
 */
final class StepBar extends JPanel {

    private static final int CIRCLE = 22;
    private static final int RING_GAP = 3;
    private static final float RING_WIDTH = 2f;
    private static final float LINE_WIDTH = 2f;
    private static final int LABEL_GAP = 4;
    private static final int MINIMUM_CELL = 40;
    private static final int CELL_PADDING = 4;
    private static final float DIGIT_SHRINK = 1f;
    /** The names under the circles, this much of the label font. */
    private static final float NAME_SHRINK = 0.9f;

    private final List<Step> steps = new ArrayList<>();
    private final IntConsumer chosen;
    private final int count;
    private int current = 1;

    /** A bar of {@code count} steps (page numbers from 1), on the first; a click on one calls {@code chosen}. */
    StepBar(int count, IntConsumer chosen) {
        super(new GridLayout(1, count));
        this.count = count;
        this.chosen = Objects.requireNonNull(chosen, "chosen");
        setOpaque(false);
        for (int page = 1; page <= count; page++) {
            Step step = new Step(page);
            steps.add(step);
            add(step);
        }
    }

    int current() {
        return current;
    }

    /** Marks {@code page} as the current step: the ones before it are done, the ones after still to come. */
    void setCurrent(int page) {
        current = page;
        repaint();
    }

    /** The step of {@code page} (from 1). */
    JComponent step(int page) {
        return steps.get(page - 1);
    }

    /** What a click on the step of {@code page} does. */
    void click(int page) {
        chosen.accept(page);
    }

    /** The short names under the circles, in order. */
    List<String> shortNames() {
        return steps.stream().map(step -> step.name).toList();
    }

    /** The circle's radius, in pixels now. */
    int circleRadius() {
        return UIScale.scale(CIRCLE) / 2;
    }

    /** The circle's centre from the top of a step, in pixels now. */
    int circleCentreY() {
        return circleCell() / 2;
    }

    private int circleCell() {
        return UIScale.scale(CIRCLE + 2 * (RING_GAP + (int) Math.ceil(RING_WIDTH)));
    }

    private static Font labelFont(boolean bold) {
        Font font = CardLook.textFont();
        return bold ? font.deriveFont(Font.BOLD) : font;
    }

    /** The font of the names under the circles: the label font, a little smaller, bold for the current step. */
    private static Font nameFont(boolean bold) {
        Font font = labelFont(bold);
        return font.deriveFont(font.getSize2D() * NAME_SHRINK);
    }

    /** {@code name} on one line when it fits {@code width}, else wrapped at its first space (two lines at most). */
    private static List<String> lines(String name, FontMetrics metrics, int width) {
        int space = name.indexOf(' ');
        if (metrics.stringWidth(name) <= width || space < 0) {
            return List.of(name);
        }
        return List.of(name.substring(0, space), name.substring(space + 1));
    }

    private final class Step extends JComponent {

        private final int page;
        private final String name;

        Step(int page) {
            this.page = page;
            this.name = Messages.text(TutorialPages.shortKey(page));
            String described = Messages.format("tutorial.stepName", page, count, name);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName(described);
            setToolTipText(described);
            addMouseListener(MouseClicks.onLeftClick(this::press));
            Accessibles.pressWithKeys(this, this::press);
        }

        private void press() {
            click(page);
        }

        @Override
        public AccessibleContext getAccessibleContext() {
            if (accessibleContext == null) {
                accessibleContext = Accessibles.pushButton(this, this::press);
            }
            return accessibleContext;
        }

        /**
         * As wide as the longest word of the name (a name with a space may wrap there), as tall as the circle and the
         * name's lines when it wraps in that width.
         */
        @Override
        public Dimension getPreferredSize() {
            FontMetrics metrics = getFontMetrics(nameFont(true));
            int widestWord = 0;
            for (String word : name.split(" ")) {
                widestWord = Math.max(widestWord, metrics.stringWidth(word));
            }
            int width = Math.max(UIScale.scale(MINIMUM_CELL), widestWord + UIScale.scale(CELL_PADDING));
            int lineCount = lines(name, metrics, width).size();
            return new Dimension(width, circleCell() + UIScale.scale(LABEL_GAP) + lineCount * metrics.getHeight());
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D painter = (Graphics2D) graphics.create();
            try {
                painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                painter.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                int centreX = getWidth() / 2;
                paintLines(painter, centreX);
                paintCircle(painter, centreX);
                paintName(painter, centreX);
                Accessibles.paintFocusRing(painter, this);
            } finally {
                painter.dispose();
            }
        }

        /** The line to the step before (accent once this step is reached) and to the one after (once passed). */
        private void paintLines(Graphics2D painter, int centreX) {
            painter.setStroke(new BasicStroke(Math.max(1f, UIScale.scale(LINE_WIDTH))));
            int lineY = circleCentreY();
            if (page > 1) {
                painter.setColor(page <= current ? ThemeColors.accent() : TipPicture.mutedColour());
                painter.drawLine(0, lineY, centreX, lineY);
            }
            if (page < count) {
                painter.setColor(page < current ? ThemeColors.accent() : TipPicture.mutedColour());
                painter.drawLine(centreX, lineY, getWidth(), lineY);
            }
        }

        private void paintCircle(Graphics2D painter, int centreX) {
            int radius = circleRadius();
            int centreY = circleCentreY();
            Color accent = ThemeColors.accent();
            boolean reached = page <= current;
            if (reached) {
                painter.setColor(accent);
                painter.fillOval(centreX - radius, centreY - radius, 2 * radius, 2 * radius);
            } else {
                painter.setColor(ThemeColors.ui("Panel.background", Color.WHITE));
                painter.fillOval(centreX - radius, centreY - radius, 2 * radius, 2 * radius);
                painter.setColor(TipPicture.mutedColour());
                painter.setStroke(new BasicStroke(Math.max(1f, UIScale.scale(RING_WIDTH))));
                painter.drawOval(centreX - radius, centreY - radius, 2 * radius, 2 * radius);
            }
            if (page == current) {
                int ring = radius + UIScale.scale(RING_GAP) + Math.round(UIScale.scale(RING_WIDTH) / 2f);
                painter.setColor(accent);
                painter.setStroke(new BasicStroke(Math.max(1f, UIScale.scale(RING_WIDTH))));
                painter.drawOval(centreX - ring, centreY - ring, 2 * ring, 2 * ring);
            }
            paintDigit(painter, centreX, centreY, reached);
        }

        private void paintDigit(Graphics2D painter, int centreX, int centreY, boolean reached) {
            Font font = labelFont(true);
            painter.setFont(font.deriveFont(font.getSize2D() - UIScale.scale(DIGIT_SHRINK)));
            FontMetrics metrics = painter.getFontMetrics();
            String digit = String.valueOf(page);
            painter.setColor(reached ? ThemeColors.ui("Button.default.foreground", Color.WHITE)
                    : TipPicture.mutedColour());
            painter.drawString(digit, centreX - metrics.stringWidth(digit) / 2,
                    centreY - metrics.getHeight() / 2 + metrics.getAscent());
        }

        private void paintName(Graphics2D painter, int centreX) {
            painter.setFont(nameFont(page == current));
            FontMetrics metrics = painter.getFontMetrics();
            painter.setColor(page <= current ? ThemeColors.ui("Label.foreground", Color.BLACK)
                    : TipPicture.mutedColour());
            int baseline = circleCell() + UIScale.scale(LABEL_GAP) + metrics.getAscent();
            for (String line : lines(name, metrics, getWidth())) {
                painter.drawString(line, centreX - metrics.stringWidth(line) / 2, baseline);
                baseline += metrics.getHeight();
            }
        }
    }
}
