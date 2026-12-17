package cl.almejo.vsim.automation.simulate;

/**
 * How far one {@code step} goes; its {@code amount} is simulation time for {@link #DURATION} and a count for every
 * other kind.
 */
public enum StepKind {
    /** {@code amount} times «Avanzar»: every event of the next pending time. */
    NEXT_EVENT,
    /** {@code amount} times «Avanzar al próximo flanco de reloj»: to right after a clock's next edge, either kind. */
    NEXT_CLOCK_EDGE,
    /** {@code amount} times «Avanzar un ciclo de reloj»: to right after a clock's next falling edge. */
    NEXT_CLOCK_CYCLE,
    /** «Avanzar N t»: {@code amount} units of simulation time. */
    DURATION,
    /** {@code amount} times «Retroceder al evento anterior» (needs the history on). */
    PREVIOUS_EVENT,
    /** {@code amount} times «Retroceder al flanco anterior»: to right after the previous clock edge, either kind. */
    PREVIOUS_CLOCK_EDGE,
    /** {@code amount} times «Retroceder un ciclo de reloj»: to right after the previous falling clock edge. */
    PREVIOUS_CLOCK_CYCLE,
    /** {@code amount} times «Avanzar hasta que cambie» the wire joined to a pin (the request's {@code pin}). */
    NEXT_WIRE_CHANGE,
    /** {@code amount} times «Retroceder hasta que cambie» that wire (needs the history on). */
    PREVIOUS_WIRE_CHANGE;

    /** Whether this kind goes back in the history instead of forward. */
    public boolean backward() {
        return this == PREVIOUS_EVENT || this == PREVIOUS_CLOCK_EDGE || this == PREVIOUS_CLOCK_CYCLE
                || this == PREVIOUS_WIRE_CHANGE;
    }

    /** Whether this kind watches the wire joined to a pin, which the request must then name. */
    public boolean watchesWire() {
        return this == NEXT_WIRE_CHANGE || this == PREVIOUS_WIRE_CHANGE;
    }
}
