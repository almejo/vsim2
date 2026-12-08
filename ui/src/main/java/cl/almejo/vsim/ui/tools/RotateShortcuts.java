package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.command.MirrorElementsCommand;
import cl.almejo.vsim.core.geometry.Orientation;

import javax.swing.KeyStroke;
import java.util.Optional;

/** Reads the user's «Girar» and «Espejar» shortcuts for the tools that turn or mirror a part before it is placed. */
public final class RotateShortcuts {

    private RotateShortcuts() {
    }

    /** True for the user's current «Girar» stroke, false for «Girar al revés», empty for any other stroke. */
    public static Optional<Boolean> clockwise(ToolContext context, KeyStroke stroke) {
        if (context.shortcut("edit.rotateClockwise").filter(stroke::equals).isPresent()) {
            return Optional.of(true);
        }
        if (context.shortcut("edit.rotateCounterClockwise").filter(stroke::equals).isPresent()) {
            return Optional.of(false);
        }
        return Optional.empty();
    }

    /** The direction of the user's current «Espejar» stroke, empty for any other stroke. */
    public static Optional<MirrorElementsCommand.Direction> mirror(ToolContext context, KeyStroke stroke) {
        if (context.shortcut("edit.mirrorHorizontal").filter(stroke::equals).isPresent()) {
            return Optional.of(MirrorElementsCommand.Direction.HORIZONTAL);
        }
        if (context.shortcut("edit.mirrorVertical").filter(stroke::equals).isPresent()) {
            return Optional.of(MirrorElementsCommand.Direction.VERTICAL);
        }
        return Optional.empty();
    }

    /** {@code orientation} turned as {@code stroke} asks («Girar», «Girar al revés»), empty for any other stroke. */
    public static Optional<Orientation> turned(ToolContext context, KeyStroke stroke, Orientation orientation) {
        return clockwise(context, stroke)
                .map(clockwise -> clockwise ? orientation.clockwise() : orientation.counterClockwise());
    }

    /** {@code orientation} mirrored as {@code stroke} asks («Espejar»), empty for any other stroke. */
    public static Optional<Orientation> mirrored(ToolContext context, KeyStroke stroke, Orientation orientation) {
        return mirror(context, stroke).map(direction -> direction == MirrorElementsCommand.Direction.HORIZONTAL
                ? orientation.screenMirrorHorizontal() : orientation.screenMirrorVertical());
    }

    /** {@code orientation} turned or mirrored as {@code stroke} asks, empty when it is neither stroke. */
    public static Optional<Orientation> reoriented(ToolContext context, KeyStroke stroke, Orientation orientation) {
        return turned(context, stroke, orientation).or(() -> mirrored(context, stroke, orientation));
    }
}
