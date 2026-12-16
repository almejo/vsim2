package cl.almejo.vsim.core.component.standard;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The flip-flops as the tools that read or build them see them («¿Qué máquina es?», «Convertir a circuito»): each one's
 * type, its data pins by name in the order {@link #next} reads them, and its next Q. The simulated JK, SR and T follow
 * the same table ({@link #actionFor}); D has its own rule, since it also stores an undefined value. The clock is
 * {@link SequentialTypes#CLOCK_PIN}, Q {@link SequentialTypes#OUTPUT_PIN}; the asynchronous pins are
 * {@link SequentialTypes#CLEAR_PIN} and {@link SequentialTypes#PRESET_PIN}.
 */
public enum FlipFlopType {

    DATA(StandardComponentTypes.FLIP_FLOP_DATA, "d"),
    JK(SequentialTypes.FLIP_FLOP_JK, "j", "k"),
    TOGGLE(SequentialTypes.FLIP_FLOP_T, "t"),
    SET_RESET(SequentialTypes.FLIP_FLOP_SR, "s", "r");

    private final String typeId;
    private final List<String> dataPins;

    FlipFlopType(String typeId, String... dataPins) {
        this.typeId = typeId;
        this.dataPins = List.of(dataPins);
    }

    /** The flip-flop of component type {@code typeId}; empty for any other type. */
    public static Optional<FlipFlopType> of(String typeId) {
        return Arrays.stream(values()).filter(type -> type.typeId.equals(typeId)).findFirst();
    }

    /** The component type. */
    public String typeId() {
        return typeId;
    }

    /** The pins read at the edge: {@code d}; {@code j}, {@code k}; {@code t}; {@code s}, {@code r}. */
    public List<String> dataPins() {
        return dataPins;
    }

    /**
     * What the flip-flop does at the edge, from the data pins' bits in {@link #dataPins()} order: the one table
     * {@link ClockedFlipFlopBehavior}'s kinds and {@link #next} follow. D sets or resets Q to the bit it latches.
     */
    EdgeAction actionFor(List<Boolean> data) {
        return switch (this) {
            case DATA -> data.getFirst() ? EdgeAction.SET : EdgeAction.RESET;
            case TOGGLE -> data.getFirst() ? EdgeAction.TOGGLE : EdgeAction.HOLD;
            case JK -> data.get(0) && data.get(1) ? EdgeAction.TOGGLE : setOrResetOrHold(data.get(0), data.get(1));
            case SET_RESET -> data.get(0) && data.get(1) ? EdgeAction.FORBIDDEN
                    : setOrResetOrHold(data.get(0), data.get(1));
        };
    }

    private static EdgeAction setOrResetOrHold(boolean set, boolean reset) {
        if (set) {
            return EdgeAction.SET;
        }
        return reset ? EdgeAction.RESET : EdgeAction.HOLD;
    }

    /**
     * Q after the edge, from Q before it and the data pins' bits in {@link #dataPins()} order; empty for an SR
     * flip-flop with S = R = 1, whose outputs are then no code (both 0).
     */
    public Optional<Boolean> next(boolean output, List<Boolean> data) {
        return switch (actionFor(data)) {
            case HOLD -> Optional.of(output);
            case RESET -> Optional.of(false);
            case SET -> Optional.of(true);
            case TOGGLE -> Optional.of(!output);
            case FORBIDDEN -> Optional.empty();
        };
    }
}
