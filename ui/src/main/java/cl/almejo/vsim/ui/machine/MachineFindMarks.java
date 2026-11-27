package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.paint.ColorScheme;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Optional;
import java.util.Set;

/**
 * The soft highlight of the find bar's matches on a machine's diagram, as the circuit's: a translucent patch of the
 * selection colour over each match and a stronger one with an outline over the current one. It keeps what the matches
 * are (ids, not shapes) and looks each one up in the machine it paints, so a thing deleted meanwhile is not painted.
 *
 * @param matches every match
 * @param current the match the bar is on
 */
record MachineFindMarks(Set<Target> matches, Optional<Target> current) {

    private static final double PADDING = 3;
    private static final double ARC = 8;
    private static final int MATCH_ALPHA = 56;
    private static final int CURRENT_ALPHA = 104;
    private static final BasicStroke OUTLINE = new BasicStroke(1.5f);

    /** What a find can land on in a diagram. */
    enum Kind { STATE, TRANSITION, NOTE, TEXT }

    /** One thing of the diagram: a state, an arrow, a note or a free text, by its id. */
    record Target(Kind kind, String id) {

        /** The bounds this thing covers in {@code machine}; empty when it is gone. */
        Optional<Rectangle2D> bounds(StateMachine machine) {
            return switch (kind) {
                case STATE -> MachineElementBounds.of(machine, Set.of(id), Set.of(), Set.of(), Set.of());
                case TRANSITION -> MachineElementBounds.of(machine, Set.of(), Set.of(id), Set.of(), Set.of());
                case NOTE -> MachineElementBounds.of(machine, Set.of(), Set.of(), Set.of(id), Set.of());
                case TEXT -> MachineElementBounds.of(machine, Set.of(), Set.of(), Set.of(), Set.of(id));
            };
        }
    }

    MachineFindMarks {
        matches = Set.copyOf(matches);
    }

    /** Paints the marks over the diagram, in diagram units (the graphics already carries the view's transform). */
    void paint(Graphics2D graphics, StateMachine machine, ColorScheme scheme) {
        Color selection = MachineColors.selection(scheme);
        for (Target target : matches) {
            target.bounds(machine).ifPresent(bounds -> paintOne(graphics, bounds, selection,
                    current.filter(target::equals).isPresent()));
        }
    }

    private static void paintOne(Graphics2D graphics, Rectangle2D bounds, Color selection, boolean isCurrent) {
        RoundRectangle2D patch = new RoundRectangle2D.Double(bounds.getX() - PADDING, bounds.getY() - PADDING,
                bounds.getWidth() + 2 * PADDING, bounds.getHeight() + 2 * PADDING, ARC, ARC);
        graphics.setColor(new Color(selection.getRed(), selection.getGreen(), selection.getBlue(),
                isCurrent ? CURRENT_ALPHA : MATCH_ALPHA));
        graphics.fill(patch);
        if (isCurrent) {
            graphics.setColor(selection);
            graphics.setStroke(OUTLINE);
            graphics.draw(patch);
        }
    }
}
