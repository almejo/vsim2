package cl.almejo.vsim.ui.panels;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.KeyStroke;
import javax.swing.RootPaneContainer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GraphicsConfiguration;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.Optional;

/**
 * What every dialog of VSim shares (I5, I6, I7, V2): the action button on the left and «Cancelar» (or «Cerrar») on
 * the right, the action as the default button, Escape pressing the cancel button, the standard insets, and a window
 * never larger than the usable screen area, its content scrolling when it is cut.
 */
public final class DialogButtons {

    /** Unscaled gaps of the button row, at 100 %. */
    private static final int GAP = 6;
    private static final int SCROLL_UNIT = 16;

    private DialogButtons() {
    }

    /** The button row: {@code action} first, {@code cancel} last, right-aligned. */
    public static JPanel row(JButton action, JButton cancel) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.RIGHT, UIScale.scale(GAP), UIScale.scale(GAP)));
        row.add(action);
        row.add(cancel);
        return row;
    }

    /** The button row of a dialog that has no action of its own: {@code cancel}, right-aligned. */
    public static JPanel row(JButton cancel) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.RIGHT, UIScale.scale(GAP), UIScale.scale(GAP)));
        row.add(cancel);
        return row;
    }

    /** Makes {@code action} the default button of {@code root} and Escape, anywhere in the window, press {@code cancel}. */
    public static void install(JRootPane root, JButton action, JButton cancel) {
        root.setDefaultButton(action);
        root.registerKeyboardAction(event -> cancel.doClick(0), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    /**
     * Puts {@code content} (scrolling when cut) over the button row in {@code window}, with the default button and
     * Escape, and sizes it with {@code pack()} and {@link #fitToScreen}. The caller places and shows it.
     */
    public static void assemble(RootPaneContainer window, JComponent content, JButton action, JButton cancel) {
        window.getContentPane().setLayout(new BorderLayout());
        window.getContentPane().add(scrolling(content), BorderLayout.CENTER);
        window.getContentPane().add(row(action, cancel), BorderLayout.SOUTH);
        install(window.getRootPane(), action, cancel);
        if (window instanceof Window awtWindow) {
            awtWindow.pack();
            fitToScreen(awtWindow);
        }
    }

    /**
     * {@code content} in a borderless scroll pane. The content follows the viewport (so a window cut to the screen
     * still shows all of it, its own scroll panes and combos shrinking) and scrollbars appear only in the direction
     * where the viewport is smaller than the content's minimum size.
     */
    public static JScrollPane scrolling(JComponent content) {
        JScrollPane scroll = new JScrollPane(new FollowingView(content), JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    /**
     * Makes the window that holds {@code content} fit its content again after something unfolded, and keeps it on the
     * screen. A window that was disposed (its dialog was closed) is left alone: {@code pack()} would make it
     * displayable again, with a native peer nobody disposes; an answer that arrives late (a Yosys check that ends
     * after the user closed the dialog) must not revive it.
     */
    public static void repack(JComponent content) {
        content.revalidate();
        Window window = SwingUtilities.getWindowAncestor(content);
        if (window != null && window.isDisplayable()) {
            window.pack();
            fitToScreen(window);
        }
    }

    /** After {@code pack()}: shrinks {@code window} to the usable area of the screen it is on, and keeps it inside. */
    public static void fitToScreen(Window window) {
        usableArea(window).ifPresent(usable -> {
            window.setSize(fitted(window.getSize(), usable));
            window.setBounds(placed(window.getBounds(), usable)); // it was centred for its size before the cut
        });
    }

    /**
     * The usable area of the screen {@code component} is on: the screen less the desktop's bars. Empty when it is on
     * no screen yet (no graphics configuration).
     */
    public static Optional<Rectangle> usableArea(Component component) {
        GraphicsConfiguration configuration = component.getGraphicsConfiguration();
        if (configuration == null) {
            return Optional.empty();
        }
        Insets screenInsets = Toolkit.getDefaultToolkit().getScreenInsets(configuration);
        return Optional.of(usable(configuration.getBounds(), screenInsets));
    }

    /** {@code bounds} moved, not resized, to lie inside {@code usable} (as far as it fits there). */
    static Rectangle placed(Rectangle bounds, Rectangle usable) {
        int x = Math.max(usable.x, Math.min(bounds.x, usable.x + usable.width - bounds.width));
        int y = Math.max(usable.y, Math.min(bounds.y, usable.y + usable.height - bounds.height));
        return new Rectangle(x, y, bounds.width, bounds.height);
    }

    /** The screen {@code bounds} minus the desktop's bars ({@code screenInsets}). */
    static Rectangle usable(Rectangle bounds, Insets screenInsets) {
        return new Rectangle(bounds.x + screenInsets.left, bounds.y + screenInsets.top,
                bounds.width - screenInsets.left - screenInsets.right,
                bounds.height - screenInsets.top - screenInsets.bottom);
    }

    /** {@code size} cut to fit inside {@code usable}. */
    static Dimension fitted(Dimension size, Rectangle usable) {
        return new Dimension(Math.min(size.width, usable.width), Math.min(size.height, usable.height));
    }

    /**
     * The scrolled view: it takes the viewport's width (and height) as long as the content can shrink to it, and only
     * when the viewport is smaller than the content's minimum size does it keep the content's preferred size and scroll.
     */
    private static final class FollowingView extends JPanel implements Scrollable {

        private final JComponent content;

        FollowingView(JComponent content) {
            super(new BorderLayout());
            this.content = content;
            add(content, BorderLayout.CENTER);
        }

        @Override
        public Dimension getPreferredSize() {
            return content.getPreferredSize();
        }

        @Override
        public Dimension getMinimumSize() {
            return content.getMinimumSize();
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
            return SCROLL_UNIT;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return Math.max(SCROLL_UNIT, (orientation == SwingConstants.VERTICAL ? visible.height : visible.width)
                    - SCROLL_UNIT);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return getParent() instanceof JViewport viewport && viewport.getWidth() >= content.getMinimumSize().width;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof JViewport viewport
                    && viewport.getHeight() >= content.getMinimumSize().height;
        }
    }
}
