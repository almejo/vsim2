package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.ui.panels.Keycaps;
import com.formdev.flatlaf.util.UIScale;

import javax.accessibility.AccessibleContext;
import javax.swing.JComponent;
import javax.swing.UIManager;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;

/**
 * Short names drawn as small rounded chips in a row («CLK» «RST» «x» «Z»): the keycaps of the shortcut sheet, in the
 * theme's accent with the text's ink, read at paint time. For the pins of what «Convertir a circuito» creates.
 */
public final class NameChips extends JComponent {

    private final List<String> names;

    public NameChips(List<String> names) {
        this.names = List.copyOf(names);
    }

    /** A screen reader reads the names, «CLK, RST, x, Z». */
    @Override
    public AccessibleContext getAccessibleContext() {
        if (accessibleContext == null) {
            accessibleContext = new AccessibleJComponent() {
            };
            accessibleContext.setAccessibleName(String.join(", ", names));
        }
        return accessibleContext;
    }

    public List<String> names() {
        return names;
    }

    private static float scale() {
        return UIScale.scale(1f);
    }

    /** The parent's font, or the labels' one before the chips are added anywhere. */
    private Font textFont() {
        Font font = getFont();
        return font != null ? font : UIManager.getFont("Label.font");
    }

    @Override
    public Dimension getPreferredSize() {
        if (isPreferredSizeSet()) {
            return super.getPreferredSize();
        }
        return new Dimension(Keycaps.width(this, textFont(), scale(), names, false),
                Keycaps.height(this, textFont(), scale()));
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D graphics2D = (Graphics2D) graphics.create();
        try {
            graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics2D.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            Keycaps.paintOutlined(graphics2D, textFont(), scale(), names, false, 0, 0,
                    new Keycaps.Ink(WizardColors.highlight(), WizardColors.foreground()));
        } finally {
            graphics2D.dispose();
        }
    }
}
