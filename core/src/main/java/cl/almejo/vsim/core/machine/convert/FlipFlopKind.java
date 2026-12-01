package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.component.standard.FlipFlopType;

import java.util.List;

/**
 * The flip-flops a converted machine is built with (decision 2 of hitos 5–7: D, JK and T; D by default), a choice among
 * the {@link FlipFlopType}s. Each kind says the letters of the excitation columns one state bit needs ({@code D1};
 * {@code J1}, {@code K1}; {@code T1}); its part and the input pins they go to, in the same order, are its
 * {@link FlipFlopType}'s.
 */
public enum FlipFlopKind {
    D(FlipFlopType.DATA, List.of("D")),
    JK(FlipFlopType.JK, List.of("J", "K")),
    T(FlipFlopType.TOGGLE, List.of("T"));

    private final FlipFlopType type;
    private final List<String> excitationPrefixes;

    FlipFlopKind(FlipFlopType type, List<String> excitationPrefixes) {
        this.type = type;
        this.excitationPrefixes = excitationPrefixes;
    }

    /** The component type of the flip-flop. */
    public String typeId() {
        return type.typeId();
    }

    /** The letters of the excitation columns of one bit, in pin order: {@code D}; {@code J, K}; {@code T}. */
    public List<String> excitationPrefixes() {
        return excitationPrefixes;
    }

    /** The names of the flip-flop's input pins the excitation columns drive, in the same order. */
    List<String> inputPins() {
        return type.dataPins();
    }
}
