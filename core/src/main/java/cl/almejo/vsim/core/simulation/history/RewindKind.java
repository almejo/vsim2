package cl.almejo.vsim.core.simulation.history;

/** How far one «retroceder» goes: mirrors of F7, Mayús+F7 and Ctrl+F7. */
public enum RewindKind {
    /** To the end of the previous time with events. */
    EVENT,
    /** To the end of the time of the previous clock edge (rising or falling). */
    CLOCK_EDGE,
    /** To the end of the time of the previous falling clock edge (one cycle). */
    CLOCK_CYCLE
}
