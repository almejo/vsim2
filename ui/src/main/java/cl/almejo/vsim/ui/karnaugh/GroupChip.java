package cl.almejo.vsim.ui.karnaugh;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.JComponent;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * A small rounded square in the palette colour of a Karnaugh group ({@link GroupPalette}), read at paint time so a
 * theme change recolours it: the key that ties a term of an expression to its explanation.
 */
public final class GroupChip extends JComponent {

    private static final int SIZE = 14;
    private static final int ARC = 5;

    private final int colorIndex;

    public GroupChip(int colorIndex) {
        this.colorIndex = colorIndex;
        setOpaque(false);
    }

    public int colorIndex() {
        return colorIndex;
    }

    @Override
    public Dimension getPreferredSize() {
        int size = UIScale.scale(SIZE);
        return new Dimension(size, size);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D graphics2D = (Graphics2D) graphics.create();
        try {
            graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics2D.setColor(GroupPalette.color(colorIndex, WizardColors.dark()));
            int arc = UIScale.scale(ARC);
            graphics2D.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
        } finally {
            graphics2D.dispose();
        }
    }
}
