package cl.almejo.vsim.ui.karnaugh;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * A rounded box with a soft background and a thin edge, in the theme's colours read at paint time: the assistants'
 * blocks that stand apart from the text around them (the import's «Esta tabla cabe en el asistente…», what
 * «Convertir a circuito» will create, its check as a green or red banner).
 */
public final class SoftPanel extends JPanel {

    private static final int CORNER = 8;

    /** What the box says, which picks its colours. */
    public enum Tone {
        /** A summary: a touch darker than the dialog, like the notation legend's side panel. */
        PLAIN(WizardColors::sidePanel, WizardColors::sidePanelEdge),
        /** A suggestion or something under way: the theme's accent. */
        HINT(WizardColors::hint, WizardColors::hintEdge),
        /** Good news: green. */
        SUCCESS(WizardColors::successTint, WizardColors::successEdge),
        /** A problem that must be seen: red. */
        FAILURE(WizardColors::failureTint, WizardColors::failureEdge),
        /** Something to read that blocks nothing: amber. */
        WARNING(WizardColors::warningTint, WizardColors::warningEdge);

        private final Supplier<Color> fill;
        private final Supplier<Color> edge;

        Tone(Supplier<Color> fill, Supplier<Color> edge) {
            this.fill = fill;
            this.edge = edge;
        }
    }

    private Tone tone;

    public SoftPanel(LayoutManager layout, Tone tone) {
        super(layout);
        this.tone = Objects.requireNonNull(tone, "tone");
        setOpaque(false);
    }

    public Tone tone() {
        return tone;
    }

    public void setTone(Tone newTone) {
        if (newTone != tone) {
            tone = Objects.requireNonNull(newTone, "newTone");
            repaint();
        }
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D graphics2D = (Graphics2D) graphics.create();
        try {
            graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics2D.setColor(tone.fill.get());
            graphics2D.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, CORNER, CORNER);
            graphics2D.setColor(tone.edge.get());
            graphics2D.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, CORNER, CORNER);
        } finally {
            graphics2D.dispose();
        }
        super.paintComponent(graphics);
    }
}
