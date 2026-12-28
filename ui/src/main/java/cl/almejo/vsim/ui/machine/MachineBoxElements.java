package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.canvas.MarchingAnts;
import cl.almejo.vsim.ui.paint.ColorScheme;

import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** What the things of a machine's diagram that are a box share (notes and texts): their selection and their hits. */
final class MachineBoxElements {

    private MachineBoxElements() {
    }

    /** How the selection outline of a kind of box looks: how far outside it, and how thick. */
    record SelectionLook(double gap, float width) {
    }

    /** The marching ants around {@code box}, a little outside it, in the diagram's selection colour. */
    static void paintSelection(Graphics2D graphics, Rectangle2D box, SelectionLook look, ColorScheme scheme,
                               double antsPhase) {
        MarchingAnts.draw(graphics, new Rectangle2D.Double(box.getX() - look.gap(), box.getY() - look.gap(),
                        box.getWidth() + 2 * look.gap(), box.getHeight() + 2 * look.gap()),
                MachineColors.selection(scheme), look.width(), antsPhase);
    }

    /**
     * The topmost of {@code elements}, given in painting order, whose box holds {@code point} (the last painted
     * wins); empty over none.
     */
    static <T> Optional<T> topmost(List<T> elements, Function<T, Rectangle2D> boxOf, Point2D point) {
        for (int index = elements.size() - 1; index >= 0; index--) {
            if (boxOf.apply(elements.get(index)).contains(point)) {
                return Optional.of(elements.get(index));
            }
        }
        return Optional.empty();
    }
}
