package cl.almejo.vsim.core.machine.infer;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Why a selection cannot be read as a state machine («¿Qué máquina es?», spec §1): a kind, whose {@link Kind#key()}
 * is the bundle key of the friendly sentence, and the sentence's arguments in order. Core says what; the editor words
 * it.
 */
public record InferenceObstacle(Kind kind, List<String> arguments) {

    /**
     * The kinds, in the order {@link MachineInference#precheck} looks for them; the last four come from walking the
     * states. The arguments are named {0}, {1}, … as in the sentence.
     */
    public enum Kind {
        /** Nothing in the selection is a flip-flop: gates alone remember nothing. */
        NO_FLIP_FLOP("machine.infer.noFlipFlop"),
        /** {0} flip-flops, more than the {1} the walk goes through. */
        TOO_MANY_FLIP_FLOPS("machine.infer.tooManyFlipFlops"),
        /**
         * A part that keeps a state of its own and is not a flip-flop (a register, a RAM, a machine): {0} its type id.
         */
        UNSUPPORTED_PART("machine.infer.unsupportedPart"),
        /** The flip-flops' clock pins are connected to nothing that ticks. */
        NO_CLOCK("machine.infer.noClock"),
        /** The flip-flops' clock pins are on more than one net. */
        SEVERAL_CLOCKS("machine.infer.severalClocks"),
        /** The clock reaches the flip-flops through a gate, or a clock also feeds the logic. */
        CLOCK_THROUGH_LOGIC("machine.infer.clockThroughLogic"),
        /** An asynchronous pin (CLR, PRE) of flip-flop {0} is driven by logic instead of an input. */
        ASYNC_PIN_FROM_LOGIC("machine.infer.asyncPinFromLogic"),
        /**
         * Resetting would not take every flip-flop to 0, the machine's first state: flip-flop {0} has its PRE on an
         * input, or its CLR on none while the others' are on one.
         */
        RESET_NOT_TO_FIRST_STATE("machine.infer.resetNotToFirstState"),
        /**
         * The input on the CLR or PRE of flip-flop {0} also enters the gates (or a flip-flop's data pin): it cannot be
         * the machine's RST and one of its inputs at once.
         */
        RESET_ALSO_LOGIC("machine.infer.resetAlsoLogic"),
        /** No LED, output pin or wire leaving the selection: the machine would show nothing. */
        NO_OUTPUTS("machine.infer.noOutputs"),
        /** {0} inputs, more than the {1} a condition is minimized over. */
        TOO_MANY_INPUTS("machine.infer.tooManyInputs"),
        /** {0} outputs, more than the {1} a machine can have. */
        TOO_MANY_OUTPUTS("machine.infer.tooManyOutputs"),
        /** Input or output {0} has {1} bits: a machine's conditions and outputs are single bits. */
        WIDE_PIN("machine.infer.widePin"),
        /** Gates feed back into themselves without passing through a flip-flop. */
        LOOP_WITHOUT_FLIP_FLOP("machine.infer.loopWithoutFlipFlop"),
        /** Input {0} of flip-flop {1} is not a 0 or a 1 in state {2} (nothing drives it, or a conflict). */
        UNDEFINED_FLIP_FLOP_INPUT("machine.infer.undefinedFlipFlopInput"),
        /** Output {0} is not a 0 or a 1 in state {1}. */
        UNDEFINED_OUTPUT("machine.infer.undefinedOutput"),
        /** SR flip-flop {0} gets S = R = 1 in state {1}: what follows is no code. */
        FORBIDDEN_SET_AND_RESET("machine.infer.forbiddenSetAndReset"),
        /** Walking every state with every input took more events than a dialog can wait for. */
        TOO_SLOW("machine.infer.tooSlow");

        private final String key;

        Kind(String key) {
            this.key = key;
        }

        /** The bundle key of the sentence that explains it. */
        public String key() {
            return key;
        }
    }

    /** Every kind's key, for the test that each one has its sentence in both bundles. */
    public static final List<String> MESSAGE_KEYS = Arrays.stream(Kind.values()).map(Kind::key).toList();

    public InferenceObstacle {
        Objects.requireNonNull(kind, "kind");
        arguments = List.copyOf(arguments);
    }

    /** An obstacle of {@code kind} with {@code arguments} as text. */
    static InferenceObstacle of(Kind kind, Object... arguments) {
        return new InferenceObstacle(kind, Arrays.stream(arguments).map(String::valueOf).toList());
    }
}
