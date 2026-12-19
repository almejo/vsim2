package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What the user is told when «Espejar» leaves a part alone. Which parts those are is core's
 * ({@link StandardComponentTypes#isMirrorable}): the ones whose body is something to read (a screen, a table, a
 * keyboard, a time diagram, a display) and the game pad, whose right arrow would point left. Every other
 * part, memories included (their frame and pins move, the table stays upright), can be mirrored.
 */
public final class MirrorRules {

    /** The bundle key of the reason each part that cannot be mirrored gives, by its type id (core's list, in words). */
    private static final Map<String, String> REASONS = Map.of(
            StandardComponentTypes.GAME_PAD, "reason.noMirror.gamePad",
            StandardComponentTypes.TERMINAL, "reason.noMirror.terminal",
            StandardComponentTypes.KEYBOARD, "reason.noMirror.keyboard",
            StandardComponentTypes.UART_16550, "reason.noMirror.uart",
            StandardComponentTypes.TIME_DIAGRAM, "reason.noMirror.timeDiagram",
            StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY, "reason.noMirror.sevenSegments",
            StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY_DOUBLE, "reason.noMirror.sevenSegments",
            StandardComponentTypes.LED_MATRIX, "reason.noMirror.ledMatrix",
            StandardComponentTypes.PIXEL_SCREEN, "reason.noMirror.pixelScreen",
            StandardComponentTypes.GAME_BOY_CORE, "reason.noMirror.gameBoyCore");

    /** The reason of a part that cannot be mirrored but has no words of its own (a type added to core's list). */
    private static final String GENERIC_REASON = "reason.noMirror.generic";

    private MirrorRules() {
    }

    /** The types that have a reason of their own; a test ties them to core's list. */
    static Set<String> typesWithAReason() {
        return REASONS.keySet();
    }

    /** Whether none of {@code components} is a part that cannot be mirrored. */
    public static boolean mirrorable(Collection<Component> components) {
        return components.stream().allMatch(component -> StandardComponentTypes.isMirrorable(component.typeId()));
    }

    /** Why {@code components} cannot be mirrored, naming the first part that refuses; empty when they can. */
    public static Optional<String> reason(Collection<Component> components) {
        return components.stream()
                .map(Component::typeId)
                .filter(typeId -> !StandardComponentTypes.isMirrorable(typeId))
                .findFirst()
                .map(typeId -> Messages.text(REASONS.getOrDefault(typeId, GENERIC_REASON)));
    }
}
