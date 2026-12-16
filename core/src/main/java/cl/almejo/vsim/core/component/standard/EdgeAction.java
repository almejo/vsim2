package cl.almejo.vsim.core.component.standard;

/** What a flip-flop does to Q at a falling edge, from its data bits (the one table is {@link FlipFlopType#actionFor}). */
enum EdgeAction {
    /** Q stays; a flip-flop that holds drives nothing and schedules no event. */
    HOLD,
    /** Q becomes 0. */
    RESET,
    /** Q becomes 1 (and is driven again even when it already was). */
    SET,
    /** Q becomes its complement. */
    TOGGLE,
    /** An SR flip-flop with S = R = 1: no code, both outputs 0. */
    FORBIDDEN
}
