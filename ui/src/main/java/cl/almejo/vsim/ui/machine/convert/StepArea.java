package cl.almejo.vsim.ui.machine.convert;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;

/**
 * The room a step has between the step bar and the buttons: it takes whatever the window leaves and never asks for
 * more (its minimum size is nothing), so the step bar and the buttons stay in view and no scrollbar covers a step. The
 * step lays itself out inside, wrapping its texts and shrinking its views; a list by nature (the transition grid, the
 * equation cards) scrolls in its own area.
 */
final class StepArea extends JPanel {

    private static final int LAYOUT_PASSES = 3;

    StepArea(JComponent step) {
        super(new BorderLayout());
        add(step, BorderLayout.CENTER);
    }

    @Override
    public Dimension getMinimumSize() {
        return new Dimension(0, 0);
    }

    /**
     * Lays the step out a few times: a wrapping text only knows how tall it is once it has its width, and the layout
     * that gave it that width had asked for its height at another one. Each pass gives the rows a better height.
     */
    @Override
    public void doLayout() {
        for (int pass = 0; pass < LAYOUT_PASSES; pass++) {
            super.doLayout();
            layOutInside(this);
        }
    }

    /** Lays out the containers under {@code container} again; a scroll pane's list has its own room. */
    private static void layOutInside(Container container) {
        for (Component child : container.getComponents()) {
            if (child instanceof Container inner && !(child instanceof JScrollPane)) {
                inner.invalidate();
                inner.doLayout();
                layOutInside(inner);
            }
        }
    }
}
