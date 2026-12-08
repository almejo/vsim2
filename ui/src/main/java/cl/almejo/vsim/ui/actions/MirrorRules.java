package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * What the user is told when «Espejar» leaves a part alone. Which parts those are is core's
 * ({@link StandardComponentTypes#isMirrorable}): the ones whose body is something to read (a screen, a table, a
 * keyboard, a time diagram, a display). Every other part, memories included (their frame and pins move, the table
 * stays upright), can be mirrored.
 */
public final class MirrorRules {

    /** The bundle key of the reason each part that cannot be mirrored gives, by its type id (core's list, in words). */
    private static final Map<String, String> REASONS = Map.of(
            StandardComponentTypes.TERMINAL, "reason.noMirror.terminal",
            StandardComponentTypes.KEYBOARD, "reason.noMirror.keyboard",
            StandardComponentTypes.UART_16550, "reason.noMirror.uart",
            StandardComponentTypes.TIME_DIAGRAM, "reason.noMirror.timeDiagram",
            StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY, "reason.noMirror.sevenSegments",
            StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY_DOUBLE, "reason.noMirror.sevenSegments",
            StandardComponentTypes.LED_MATRIX, "reason.noMirror.ledMatrix");

    private MirrorRules() {
    }

    /** Whether a part of type {@code typeId} can be mirrored. */
    public static boolean mirrorable(String typeId) {
        return StandardComponentTypes.isMirrorable(typeId);
    }

    /** Whether none of {@code components} is a part that cannot be mirrored. */
    public static boolean mirrorable(Collection<Component> components) {
        return components.stream().allMatch(component -> mirrorable(component.typeId()));
    }

    /** Why {@code components} cannot be mirrored, naming the first part that refuses; empty when they can. */
    public static Optional<String> reason(Collection<Component> components) {
        return components.stream()
                .map(component -> REASONS.get(component.typeId()))
                .filter(java.util.Objects::nonNull)
                .findFirst()
                .map(Messages::text);
    }
}
