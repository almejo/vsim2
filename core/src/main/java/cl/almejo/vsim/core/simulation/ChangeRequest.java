package cl.almejo.vsim.core.simulation;

/**
 * What a search looks for: the next, or with {@code backward} the previous, change of a watched value. The value is a
 * net's ({@link NetChangeRequest}) or how many instructions a CPU part has begun ({@link InstructionRequest}).
 */
public sealed interface ChangeRequest permits NetChangeRequest, InstructionRequest {

    /** The name the user knows the watched thing by, kept so the answer can say it after an edit. */
    String label();

    boolean backward();
}
