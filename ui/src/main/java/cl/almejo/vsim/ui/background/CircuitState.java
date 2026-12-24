package cl.almejo.vsim.ui.background;

/** What the simulation of an open circuit does now, as its tab tells it. */
public enum CircuitState {
    RUNNING,
    /** The user, the AI or the circuit itself paused it: it stays so when it is seen again. */
    PAUSED,
    /** It would run, but nothing asks for it: it goes on by itself when it is seen again. */
    HELD
}
