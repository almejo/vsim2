package cl.almejo.vsim.core.machine;

/**
 * How far from its centre a state's drawing reaches, in diagram units: its circle, which a long name or its outputs
 * make bigger, and its outputs line when it goes below the circle. The editor measures it with its fonts; core, which
 * has none, assumes the largest circle ({@link #LARGEST}). «⇄ Pasar a Moore» uses it to put a split's new state where
 * it covers nothing.
 */
@FunctionalInterface
public interface StateReach {

    /** The largest circle a state is drawn with (1.5 times the usual radius of 40), for any state. */
    StateReach LARGEST = state -> 60;

    /** How far {@code state}'s drawing reaches from its centre. */
    double of(MachineState state);
}
