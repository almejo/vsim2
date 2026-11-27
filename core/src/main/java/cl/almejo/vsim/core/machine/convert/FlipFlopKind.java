package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.component.standard.SequentialTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;

import java.util.List;

/**
 * The flip-flops a converted machine is built with (decision 2 of hitos 5–7: D, JK and T; D by default). Each kind says
 * its part, the letters of the excitation columns one state bit needs ({@code D1}; {@code J1}, {@code K1};
 * {@code T1}) and the input pins they go to, in the same order.
 */
public enum FlipFlopKind {
    D(StandardComponentTypes.FLIP_FLOP_DATA, List.of("D"), List.of("d")),
    JK(SequentialTypes.FLIP_FLOP_JK, List.of("J", "K"), List.of("j", "k")),
    T(SequentialTypes.FLIP_FLOP_T, List.of("T"), List.of("t"));

    private final String typeId;
    private final List<String> excitationPrefixes;
    private final List<String> inputPins;

    FlipFlopKind(String typeId, List<String> excitationPrefixes, List<String> inputPins) {
        this.typeId = typeId;
        this.excitationPrefixes = excitationPrefixes;
        this.inputPins = inputPins;
    }

    /** The component type of the flip-flop. */
    public String typeId() {
        return typeId;
    }

    /** The letters of the excitation columns of one bit, in pin order: {@code D}; {@code J, K}; {@code T}. */
    public List<String> excitationPrefixes() {
        return excitationPrefixes;
    }

    /** The names of the flip-flop's input pins the excitation columns drive, in the same order. */
    List<String> inputPins() {
        return inputPins;
    }
}
