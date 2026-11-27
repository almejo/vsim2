package cl.almejo.vsim.core.machine.convert;

/**
 * How the states of a machine are coded in flip-flops (step 2 of «Convertir a circuito»): {@link #BINARY} numbers them
 * in diagram order, {@link #GRAY} gives neighbours in that order codes one bit apart, {@link #ONE_HOT} gives each state
 * its own flip-flop («un flip-flop por estado»).
 */
public enum StateEncoding {
    BINARY,
    GRAY,
    ONE_HOT
}
