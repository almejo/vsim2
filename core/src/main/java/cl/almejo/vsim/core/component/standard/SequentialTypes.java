package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentShape;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.geometry.GridSize;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/**
 * The «Secuenciales» flip-flops beyond the D flip-flop: JK, T and SR. They share the D flip-flop's 4 x 4 box, clock in
 * the middle of the bottom edge (2, 4) and Q̅ ({@value #NOT_OUTPUT_PIN}) on the right edge under Q. T keeps D's rows
 * (T at (0, 2), Q at (4, 2), Q̅ at (4, 3)) so it can take a D flip-flop's place; JK and SR have their two inputs and
 * their two outputs at y = 1 and y = 3. Pins: inputs first, then the clock, Q and Q̅. See
 * {@link ClockedFlipFlopBehavior} for what they share (falling edge, start at Q = 0, optional CLR and PRE).
 */
public final class SequentialTypes {

    /** «Flip-flop JK». */
    public static final String FLIP_FLOP_JK = "flip-flop-jk";
    /** «Flip-flop T». */
    public static final String FLIP_FLOP_T = "flip-flop-t";
    /** «Flip-flop SR». */
    public static final String FLIP_FLOP_SR = "flip-flop-sr";
    /** Every flip-flop type, the D flip-flop first. */
    public static final List<String> FLIP_FLOPS = List.of(StandardComponentTypes.FLIP_FLOP_DATA, FLIP_FLOP_JK,
            FLIP_FLOP_T, FLIP_FLOP_SR);
    /** The name of every flip-flop's clock pin. */
    public static final String CLOCK_PIN = "clock";
    /** The name of every flip-flop's Q pin. */
    public static final String OUTPUT_PIN = "q";
    /** The name of every flip-flop's Q̅ pin. */
    public static final String NOT_OUTPUT_PIN = "nQ";
    /** The name of the asynchronous clear pin of a flip-flop with «CLR y PRE». */
    public static final String CLEAR_PIN = "clr";
    /** The name of the asynchronous preset pin of a flip-flop with «CLR y PRE». */
    public static final String PRESET_PIN = "pre";

    private static final GridSize FLIP_FLOP_SIZE = new GridSize(4, 4);
    private static final PinSpec CLOCK = PinSpec.input(CLOCK_PIN, 2, 4);

    private SequentialTypes() {
    }

    /** Registers the JK, T and SR flip-flops, in that order (the palette lists them after the D flip-flop). */
    static void register(ComponentTypeRegistry registry) {
        registry.register(flipFlop(FLIP_FLOP_JK, twoInputPins("j", "k"),
                FlipFlopJkBehavior::new));
        registry.register(flipFlop(FLIP_FLOP_T, List.of(PinSpec.input("t", 0, 2), CLOCK,
                PinSpec.output(OUTPUT_PIN, 4, 2), PinSpec.output(NOT_OUTPUT_PIN, 4, 3)),
                FlipFlopTBehavior::new));
        registry.register(flipFlop(FLIP_FLOP_SR, twoInputPins("s", "r"),
                FlipFlopSrBehavior::new));
    }

    /**
     * {@code pins} plus «CLR y PRE» when {@code clearAndPreset}: CLR on the bottom edge at (1, 4) left of the clock and
     * PRE on the top edge at (2, 0), after every other pin so no index of an older file moves.
     */
    static List<PinSpec> withClearAndPreset(List<PinSpec> pins, boolean clearAndPreset) {
        if (!clearAndPreset) {
            return pins;
        }
        List<PinSpec> all = new ArrayList<>(pins);
        all.add(PinSpec.input(CLEAR_PIN, 1, 4));
        all.add(PinSpec.input(PRESET_PIN, 2, 0));
        return all;
    }

    private static ComponentType flipFlop(String id, List<PinSpec> pins,
                                          BiFunction<Integer, Boolean, Behavior> behavior) {
        return ComponentType.parameterized(id, ComponentCategory.SEQUENTIAL,
                List.of(StandardComponentTypes.CLEAR_AND_PRESET_SPEC, StandardComponentTypes.DELAY),
                parameters -> new ComponentShape(FLIP_FLOP_SIZE, withClearAndPreset(pins,
                        (Boolean) parameters.get(StandardComponentTypes.CLEAR_AND_PRESET))),
                parameters -> behavior.apply(delay(parameters.get("delay")),
                        (Boolean) parameters.get(StandardComponentTypes.CLEAR_AND_PRESET)));
    }

    private static List<PinSpec> twoInputPins(String first, String second) {
        return List.of(PinSpec.input(first, 0, 1), PinSpec.input(second, 0, 3), CLOCK, PinSpec.output(OUTPUT_PIN, 4, 1),
                PinSpec.output(NOT_OUTPUT_PIN, 4, 3));
    }

    private static int delay(Object value) {
        return (Integer) value;
    }
}
