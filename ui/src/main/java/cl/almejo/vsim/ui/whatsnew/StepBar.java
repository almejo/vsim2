package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.CardLook;
import cl.almejo.vsim.ui.panels.MouseClicks;
import cl.almejo.vsim.ui.theme.ThemeColors;
import com.formdev.flatlaf.util.UIScale;

import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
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
 * The step bar under the tutorial's picture: one numbered circle per page joined by a line, the page's short name
 * under each circle and «Paso n de N» under the bar. The steps done and the current one are filled with the theme's
 * accent (the current one bigger, with a ring and a bold name), the steps to come are outlined in the muted colour.
 * Colours and fonts are read at paint time and every size scales with the interface; a click on a circle or on its
 * name calls {@code chosen} with its page, and each step is named for a screen reader «Paso n de N: nombre».
 */
final class StepBar extends JPanel {

    private static final int CIRCLE = 22;
    private static final int RING_GAP = 3;
    private static final float RING_WIDTH = 2f;
    private static final float LINE_WIDTH = 2f;
    private static final int LABEL_GAP = 4;
    private static final int MINIMUM_CELL = 56;
    private static final int CELL_PADDING = 12;
    private static final float DIGIT_SHRINK = 1f;

    private final List<Step> steps = new ArrayList<>();
    private final IntConsumer chosen;
    private final JLabel caption = new JLabel("", SwingConstants.CENTER);
    private final int count;
    private int current = 1;

    /** A bar of {@code count} steps (page numbers from 1), on the first; a click on one calls {@code chosen}. */
    StepBar(int count, IntConsumer chosen) {
        super(new BorderLayout());
        this.count = count;
        this.chosen = Objects.requireNonNull(chosen, "chosen");
        setOpaque(false);
        JPanel row = new JPanel(new GridLayout(1, count));
        row.setOpaque(false);
        for (int page = 1; page <= count; page++) {
            Step step = new Step(page);
            steps.add(step);
            row.add(step);
        }
        add(row, BorderLayout.CENTER);
        add(caption, BorderLayout.SOUTH);
        showCaption();
    }

    int current() {
        return current;
    }

    /** Marks {@code page} as the current step: the ones before it are done, the ones after still to come. */
    void setCurrent(int page) {
        current = page;
        showCaption();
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

    /** «Paso n de N». */
    String caption() {
        return caption.getText();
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

    private void showCaption() {
        caption.setText(Messages.format("tutorial.stepCaption", current, count));
    }

    private static Font labelFont(boolean bold) {
        Font font = CardLook.textFont();
        return bold ? font.deriveFont(Font.BOLD) : font;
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
            addMouseListener(MouseClicks.onLeftClick(() -> click(page)));
        }

        @Override
        public AccessibleContext getAccessibleContext() {
            if (accessibleContext == null) {
                accessibleContext = new AccessibleJComponent() {
                    @Override
                    public AccessibleRole getAccessibleRole() {
                        return AccessibleRole.PUSH_BUTTON;
                    }
                };
            }
            return accessibleContext;
        }

        @Override
        public Dimension getPreferredSize() {
            FontMetrics metrics = getFontMetrics(labelFont(true));
            int width = Math.max(UIScale.scale(MINIMUM_CELL), metrics.stringWidth(name) + UIScale.scale(CELL_PADDING));
            return new Dimension(width, circleCell() + UIScale.scale(LABEL_GAP) + metrics.getHeight());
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
            Font font = labelFont(page == current);
            painter.setFont(font);
            FontMetrics metrics = painter.getFontMetrics();
            painter.setColor(page <= current ? ThemeColors.ui("Label.foreground", Color.BLACK)
                    : TipPicture.mutedColour());
            painter.drawString(name, centreX - metrics.stringWidth(name) / 2,
                    circleCell() + UIScale.scale(LABEL_GAP) + metrics.getAscent());
        }
    }
}
