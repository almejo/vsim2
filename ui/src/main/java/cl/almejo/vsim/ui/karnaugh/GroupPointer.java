package cl.almejo.vsim.ui.karnaugh;

import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.ToIntFunction;

/**
 * The mouse of a term or a line that stands for a group of a {@link HoverState}: pointing at it (coming in or moving
 * over it) explains the group, a click pins it. {@code groupAt} gives the group under an event, or a negative number
 * when the mouse is over nothing of any group.
 */
public final class GroupPointer extends MouseAdapter {

    private final HoverState hover;
    private final ToIntFunction<MouseEvent> groupAt;

    public GroupPointer(HoverState hover, ToIntFunction<MouseEvent> groupAt) {
        this.hover = hover;
        this.groupAt = groupAt;
    }

    @Override
    public void mouseEntered(MouseEvent event) {
        point(event);
    }

    @Override
    public void mouseMoved(MouseEvent event) {
        point(event);
    }

    @Override
    public void mousePressed(MouseEvent event) {
        int group = groupAt.applyAsInt(event);
        if (group >= 0) {
            hover.togglePin(group);
        }
    }

    private void point(MouseEvent event) {
        int group = groupAt.applyAsInt(event);
        if (group >= 0) {
            hover.setGroup(group);
        }
    }
}
