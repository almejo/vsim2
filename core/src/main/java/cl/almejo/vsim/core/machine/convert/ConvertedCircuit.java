package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.machine.StateMachine;

/** Builds the user component of a converted machine. */
final class ConvertedCircuit {

    private ConvertedCircuit() {
    }

    /** Whether the clock goes through an inverter: every flip-flop reacts to the falling edge, the machine rises. */
    static boolean needsClockInverter(StateMachine machine) {
        return StateMachine.EDGE_RISING.equals(machine.edge());
    }
}
