package cl.almejo.vsim.core.machine.infer;

import cl.almejo.vsim.core.component.standard.SequentialTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * What each flip-flop does at the clock edge, as {@code ClockedFlipFlopBehavior} and its kinds do it in the
 * simulation: its data pins by name, in the order {@link #next} reads them, and its next Q.
 */
enum FlipFlopKind {

    DATA(StandardComponentTypes.FLIP_FLOP_DATA, "d"),
    JK(SequentialTypes.FLIP_FLOP_JK, "j", "k"),
    TOGGLE(SequentialTypes.FLIP_FLOP_T, "t"),
    SET_RESET(SequentialTypes.FLIP_FLOP_SR, "s", "r");

    /** The pin every flip-flop's clock is on. */
    static final String CLOCK_PIN = "clock";
    /** The pin every flip-flop drives Q on. */
    static final String OUTPUT_PIN = "q";

    private final String typeId;
    private final List<String> dataPins;

    FlipFlopKind(String typeId, String... dataPins) {
        this.typeId = typeId;
        this.dataPins = List.of(dataPins);
    }

    static Optional<FlipFlopKind> of(String typeId) {
        return Arrays.stream(values()).filter(kind -> kind.typeId.equals(typeId)).findFirst();
    }

    /** The pins read at the edge ({@code d}; {@code j}, {@code k}; …); any other input pin is asynchronous. */
    List<String> dataPins() {
        return dataPins;
    }

    /**
     * Q after the edge, from Q before it and the data pins' bits in {@link #dataPins()} order; empty for an SR
     * flip-flop with S = R = 1, whose outputs are then no code (both 0).
     */
    Optional<Boolean> next(boolean output, List<Boolean> data) {
        return switch (this) {
            case DATA -> Optional.of(data.getFirst());
            case TOGGLE -> Optional.of(output ^ data.getFirst());
            case JK -> Optional.of(data.get(0) && data.get(1) ? !output : data.get(0) || output && !data.get(1));
            case SET_RESET -> data.get(0) && data.get(1) ? Optional.empty()
                    : Optional.of(data.get(0) || output && !data.get(1));
        };
    }
}
