package cl.almejo.vsim.core.machine.infer;

import java.util.List;
import java.util.Objects;

/** What {@link MachineInference#infer} gives: the machine the selection is, or why it is none. */
public sealed interface InferenceResult permits InferenceResult.Inferred, InferenceResult.Refused {

    /** The selection read as a machine. */
    record Inferred(InferredMachine machine) implements InferenceResult {

        public Inferred {
            Objects.requireNonNull(machine, "machine");
        }
    }

    /** Why the selection is no machine: the precheck's obstacles, or the first one walking the states found. */
    record Refused(List<InferenceObstacle> obstacles) implements InferenceResult {

        public Refused {
            obstacles = List.copyOf(obstacles);
            if (obstacles.isEmpty()) {
                throw new IllegalArgumentException("a refusal says why");
            }
        }
    }
}
