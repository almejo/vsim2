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
    private static final Map<String, String> REASONS = Map.ofEntries(
            Map.entry(StandardComponentTypes.GAME_PAD, "reason.noMirror.gamePad"),
            Map.entry(StandardComponentTypes.TERMINAL, "reason.noMirror.terminal"),
            Map.entry(StandardComponentTypes.KEYBOARD, "reason.noMirror.keyboard"),
            Map.entry(StandardComponentTypes.UART_16550, "reason.noMirror.uart"),
            Map.entry(StandardComponentTypes.TIME_DIAGRAM, "reason.noMirror.timeDiagram"),
            Map.entry(StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY, "reason.noMirror.sevenSegments"),
            Map.entry(StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY_DOUBLE, "reason.noMirror.sevenSegments"),
            Map.entry(StandardComponentTypes.LED_MATRIX, "reason.noMirror.ledMatrix"),
            Map.entry(StandardComponentTypes.PIXEL_SCREEN, "reason.noMirror.pixelScreen"),
            Map.entry(StandardComponentTypes.GAME_BOY_CORE, "reason.noMirror.gameBoyCore"),
            Map.entry(StandardComponentTypes.GAME_BOY_VIDEO, "reason.noMirror.gameBoyVideo"),
            Map.entry(StandardComponentTypes.GAME_BOY_SYSTEM, "reason.noMirror.gameBoySystem"),
            Map.entry(StandardComponentTypes.GAME_BOY_CARTRIDGE, "reason.noMirror.gameBoyCartridge"),
            Map.entry(StandardComponentTypes.GAME_BOY_SOUND, "reason.noMirror.gameBoySound"),
            Map.entry(StandardComponentTypes.DMG_CPU, "reason.noMirror.dmgCpu"),
            Map.entry(StandardComponentTypes.CPU_6502, "reason.noMirror.cpu6502"),
            Map.entry(StandardComponentTypes.RISCV_CORE, "reason.noMirror.riscvCore"));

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
