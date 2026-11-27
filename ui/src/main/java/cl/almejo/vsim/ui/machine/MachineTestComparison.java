package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.ComponentComparison;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What «Comparar con» says now for the chosen test: the circuit's components with the machine's pins the test may
 * compare with, the one it does ({@code chosenId}, even when it is gone), how that stands and, once its small run
 * finished, what the component gave ({@code reading}; empty while it runs, and when there is nothing to compare).
 */
record MachineTestComparison(List<Choice> choices, Optional<String> chosenId, State state,
                             Optional<ComponentComparison.Reading> reading) {

    /** A component the test may compare with: its definition id and the name shown. */
    record Choice(String definitionId, String name) {
    }

    /** How the chosen component stands. */
    enum State {
        /** The test compares with nothing. */
        NOTHING,
        /** The component is there with the machine's pins. */
        READY,
        /** The component is no longer in the circuit. */
        MISSING,
        /** The component is there, but the machine's pins changed and it no longer has them. */
        OTHER_PINS
    }

    /** No components to offer and nothing chosen: what a session with no circuit around it says. */
    static final MachineTestComparison NONE = new MachineTestComparison(List.of(), Optional.empty(), State.NOTHING,
            Optional.empty());

    MachineTestComparison {
        choices = List.copyOf(choices);
        Objects.requireNonNull(chosenId, "chosenId");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(reading, "reading");
    }

    /** This comparison without its reading: what the bar's combo shows depends on the rest only. */
    MachineTestComparison withoutReading() {
        return new MachineTestComparison(choices, chosenId, state, Optional.empty());
    }
}
