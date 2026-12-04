package cl.almejo.vsim.ui.machine;

import com.formdev.flatlaf.util.UIScale;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;

/**
 * The size of the Moore ⇄ Mealy preview dialog (hand test round 4: it outgrew a 1366 × 768 screen and left empty
 * bands): at most {@link #SCREEN_SHARE} of the usable screen, the before and after side by side, half the width each,
 * shaped like their diagrams (both together, as they {@linkplain MachineDiagramViewer#moveTogether move together}) and
 * never larger than their diagrams at 100 %, the text and the buttons always whole. When the screen is short the
 * miniatures give up the height, and then the width that would only be empty.
 */
final class MachineKindChangeSizing {

    /** The share of the usable screen the dialog may take at most, so the window behind still shows around it. */
    static final double SCREEN_SHARE = 0.85;
    /** A preview size far larger than any text's, to read how much width is not the previews'. */
    private static final int PROBE = 2000;
    /** A height no dialog reaches, to lay the texts out at a width and read how tall they wrap. */
    private static final int UNBOUNDED_HEIGHT = 100_000;
    /** The text wraps again when the previews narrow: a few rounds settle it. */
    private static final int ROUNDS = 3;

    private MachineKindChangeSizing() {
    }

    /** The room for the dialog's content: {@link #SCREEN_SHARE} of {@code usable}, less the window's {@code frame}. */
    static Dimension room(Rectangle usable, Insets frame) {
        return new Dimension((int) (usable.width * SCREEN_SHARE) - frame.left - frame.right,
                (int) (usable.height * SCREEN_SHARE) - frame.top - frame.bottom);
    }

    /**
     * Gives both miniatures of {@code parts} their size for {@code room} and answers the size of {@code whole} (the
     * dialog's content: the panel of {@code parts} over the buttons) with them, never larger than {@code room}.
     */
    static Dimension fit(Container whole, MachineKindChangePanel.Parts parts, Dimension room) {
        Rectangle2D diagrams = diagrams(parts);
        Shape shape = new Shape(diagrams.getHeight() / diagrams.getWidth() * MachineDiagramViewer.FIT_SHARE,
                2 * parts.before().zoomBarStrip());
        int chromeWidth = chromeWidth(whole, parts);
        int atFullSize = (int) Math.ceil(diagrams.getWidth() / MachineDiagramViewer.FIT_SHARE);
        int width = Math.min(Math.max(atFullSize, UIScale.scale(MachineMiniature.MINIMUM_WIDTH)),
                (room.width - chromeWidth) / 2);
        int height = shape.heightFor(width);
        int chromeHeight = 0;
        for (int round = 0; round < ROUNDS; round++) {
            chromeHeight = chromeHeight(whole, parts, width, height, chromeWidth);
            if (chromeHeight + height <= room.height) {
                break;
            }
            height = Math.max(1, room.height - chromeHeight);
            width = Math.min(width, Math.max(UIScale.scale(MachineMiniature.MINIMUM_WIDTH), shape.widthFor(height)));
        }
        preview(parts, width, height);
        return new Dimension(Math.min(room.width, 2 * width + chromeWidth),
                Math.min(room.height, chromeHeight + height));
    }

    /**
     * The shape of a miniature that shows the diagrams whole with no empty band: {@code heightPerWidth} of the
     * diagrams' height on screen per pixel of width at the fitting zoom, plus the {@code strips} kept clear of the
     * zoom bar above and below.
     */
    private record Shape(double heightPerWidth, int strips) {

        int heightFor(int width) {
            return Math.max(UIScale.scale(MachineMiniature.MINIMUM_HEIGHT),
                    (int) Math.round(width * heightPerWidth) + strips);
        }

        int widthFor(int height) {
            return (int) Math.ceil(Math.max(1, height - strips) / heightPerWidth);
        }
    }

    /** Where both diagrams are, together (a unit square when there is nothing to draw). */
    private static Rectangle2D diagrams(MachineKindChangePanel.Parts parts) {
        return parts.before().sharedBounds().filter(bounds -> bounds.getWidth() > 0 && bounds.getHeight() > 0)
                .orElseGet(() -> new Rectangle2D.Double(0, 0, 1, 1));
    }

    /** The width of {@code whole} that is not the two previews': insets and gaps. */
    private static int chromeWidth(Container whole, MachineKindChangePanel.Parts parts) {
        preview(parts, PROBE, PROBE);
        invalidateAll(whole);
        return Math.max(0, whole.getPreferredSize().width - 2 * PROBE);
    }

    /** The height of {@code whole} that is not the previews', with the texts wrapped at the width they get. */
    private static int chromeHeight(Container whole, MachineKindChangePanel.Parts parts, int width, int height,
                                    int chromeWidth) {
        preview(parts, width, height);
        whole.setSize(2 * width + chromeWidth, UNBOUNDED_HEIGHT);
        layOut(whole);
        invalidateAll(whole);
        return Math.max(0, whole.getPreferredSize().height - height);
    }

    private static void preview(MachineKindChangePanel.Parts parts, int width, int height) {
        Dimension size = new Dimension(width, height);
        parts.before().setPreferredSize(size);
        parts.after().setPreferredSize(size);
    }

    private static void layOut(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container inner) {
                layOut(inner);
            }
        }
    }

    /** Drops every cached layout under {@code container}, so its preferred size is measured again. */
    private static void invalidateAll(Container container) {
        container.invalidate();
        for (Component child : container.getComponents()) {
            if (child instanceof Container inner) {
                invalidateAll(inner);
            }
        }
    }
}
