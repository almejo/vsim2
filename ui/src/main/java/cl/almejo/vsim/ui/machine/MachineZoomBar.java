package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.icons.Icons;
import cl.almejo.vsim.ui.panels.ZoomScale;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;

/**
 * The small «− NN % + ⤢» bar in a corner of a read-only machine diagram ({@link MachineDiagramViewer}): the zoom is
 * shown and changed without knowing the gestures, and «Ver todo» brings the whole diagram back. The buttons never take
 * the keyboard (the diagram keeps it for «+», «−» and «0»); the colours are the theme's, read at paint time, so the
 * bar reads the same over a light or a dark diagram.
 */
final class MachineZoomBar extends JPanel {

    private static final long serialVersionUID = 1L;
    /** The widest percentage it shows: its room is kept for it, so the bar does not jump as the zoom changes. */
    private static final int WIDEST_PERCENT = 400;
    private static final int ARC = 8;
    private static final Insets BUTTON_MARGIN = new Insets(1, 2, 1, 2);
    /** Unscaled room around the percentage, at 100 %. */
    private static final int PERCENT_PADDING = 4;

    /** What the buttons do to the diagram. */
    interface Target {
        void zoomOut();

        void zoomIn();

        void fitAll();
    }

    private final JButton zoomOutButton;
    private final JButton zoomInButton;
    private final JButton fitButton;
    private final JLabel percent = new PercentLabel();

    MachineZoomBar(Target target) {
        super(new MigLayout("insets 1lp 3lp 1lp 3lp, gap 0, novisualpadding", "", "[center]"));
        setOpaque(false);
        zoomOutButton = button("zoom-out", "machine.viewer.zoomOut", target::zoomOut);
        zoomInButton = button("zoom-in", "machine.viewer.zoomIn", target::zoomIn);
        fitButton = button("zoom-fit", "machine.viewer.fitAll", target::fitAll);
        percent.setHorizontalAlignment(SwingConstants.CENTER);
        add(zoomOutButton);
        add(percent);
        add(zoomInButton);
        add(fitButton, "gapleft 2lp");
        showZoom(1.0);
    }

    private static JButton button(String icon, String tooltipKey, Runnable action) {
        JButton button = new JButton(Icons.get(icon, Icons.MENU_SIZE));
        button.putClientProperty("JButton.buttonType", "toolBarButton");
        button.setFocusable(false);
        button.setMargin(BUTTON_MARGIN);
        String tooltip = Messages.text(tooltipKey);
        button.setToolTipText(tooltip);
        button.getAccessibleContext().setAccessibleName(tooltip);
        button.addActionListener(event -> action.run());
        return button;
    }

    /** Shows {@code zoom} as a percentage («65 %»). */
    void showZoom(double zoom) {
        percent.setText(Messages.format("zoom.percent", ZoomScale.percent(zoom)));
    }

    JButton zoomOutButton() {
        return zoomOutButton;
    }

    JButton zoomInButton() {
        return zoomInButton;
    }

    JButton fitButton() {
        return fitButton;
    }

    /** The percentage shown now. */
    String percentText() {
        return percent.getText();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D canvas = (Graphics2D) graphics.create();
        try {
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int arc = UIScale.scale(ARC);
            canvas.setColor(themeColour("Panel.background", Color.WHITE));
            canvas.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
            canvas.setColor(themeColour("Component.borderColor", Color.GRAY));
            canvas.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
        } finally {
            canvas.dispose();
        }
    }

    private static Color themeColour(String key, Color fallback) {
        Color colour = UIManager.getColor(key);
        return colour != null ? colour : fallback;
    }

    /** The percentage, as wide as {@value #WIDEST_PERCENT} % always. */
    private static final class PercentLabel extends JLabel {

        private static final long serialVersionUID = 1L;

        @Override
        public Dimension getPreferredSize() {
            Dimension size = super.getPreferredSize();
            int widest = getFontMetrics(getFont()).stringWidth(Messages.format("zoom.percent", WIDEST_PERCENT));
            Insets insets = getInsets();
            return new Dimension(Math.max(size.width, widest + insets.left + insets.right + UIScale.scale(PERCENT_PADDING)),
                    size.height);
        }
    }
}
