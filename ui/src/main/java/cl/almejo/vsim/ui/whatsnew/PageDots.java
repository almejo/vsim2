package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.MouseClicks;
import cl.almejo.vsim.ui.theme.ThemeColors;
import com.formdev.flatlaf.util.UIScale;

import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;

/**
 * The row of dots under the tutorial's picture, one per page (numbered from 1): the current one filled with the
 * theme's accent, the others outlined. Colours are read at paint time; each dot is clickable and named for a screen
 * reader «Página n de N».
 */
final class PageDots extends JPanel {

    private static final int DOT = 8;
    private static final int CELL = 16;

    private final List<Dot> dots = new ArrayList<>();
    private final IntConsumer chosen;
    private int current = 1;

    /** {@code count} dots; a click on one calls {@code chosen} with its page. */
    PageDots(int count, IntConsumer chosen) {
        super(new FlowLayout(FlowLayout.CENTER, 0, 0));
        this.chosen = Objects.requireNonNull(chosen, "chosen");
        setOpaque(false);
        for (int page = 1; page <= count; page++) {
            Dot dot = new Dot(page, count);
            dots.add(dot);
            add(dot);
        }
    }

    int current() {
        return current;
    }

    /** Fills the dot of {@code page}. */
    void setCurrent(int page) {
        current = page;
        repaint();
    }

    /** The dot of {@code page} (from 1). */
    JComponent dot(int page) {
        return dots.get(page - 1);
    }

    /** What a click on the dot of {@code page} does. */
    void click(int page) {
        chosen.accept(page);
    }

    private final class Dot extends JComponent {

        private final int page;

        Dot(int page, int count) {
            this.page = page;
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName(Messages.format("tutorial.dots", page, count));
            setToolTipText(Messages.format("tutorial.dots", page, count));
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
            int cell = UIScale.scale(CELL);
            return new Dimension(cell, cell);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D painter = (Graphics2D) graphics.create();
            try {
                painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int size = UIScale.scale(DOT);
                int left = (getWidth() - size) / 2;
                int top = (getHeight() - size) / 2;
                if (page == current) {
                    painter.setColor(ThemeColors.accent());
                    painter.fillOval(left, top, size, size);
                } else {
                    painter.setColor(TipPicture.mutedColour());
                    painter.setStroke(new BasicStroke(Math.max(1f, UIScale.scale(1f))));
                    painter.drawOval(left, top, size - 1, size - 1);
                }
            } finally {
                painter.dispose();
            }
        }
    }
}
