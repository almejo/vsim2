package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.value.Value;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Whether a circuit does what its machine does («✓ El circuito hace lo mismo que la máquina: VSim probó los 3 estados
 * con cada entrada y RST»), from {@link MachineConversion#verify}.
 *
 * @param evaluated     false when the circuit could not be simulated with the machine's pins (a bug, never the user's
 *                      doing)
 * @param statesChecked the reachable states it was compared in
 * @param combinations  the state × input combinations it was compared on
 * @param exhaustive    whether those were every reachable state with every input combination (a machine with many
 *                      inputs is checked on a sample: see {@link MachineConversion#verify})
 * @param mismatch      the first difference found; empty when none
 */
public record ConversionCheck(boolean evaluated, int statesChecked, long combinations, boolean exhaustive,
                              Optional<Mismatch> mismatch) {

    public ConversionCheck {
        Objects.requireNonNull(mismatch, "mismatch");
    }

    /** The circuit gave every output the machine gives, on every combination tried and after RST. */
    public boolean passed() {
        return evaluated && mismatch.isEmpty();
    }

    /**
     * Where the circuit differs: in state {@code stateId} with {@code inputs} (by input name, in pin order), output
     * {@code output} should be {@code expected} and is {@code actual}. {@code afterReset} when it was found with
     * {@code RST} on or just after it.
     */
    public record Mismatch(String stateId, Map<String, Boolean> inputs, String output, boolean expected, Value actual,
                           boolean afterReset) {

        public Mismatch {
            Objects.requireNonNull(stateId, "stateId");
            inputs = Collections.unmodifiableMap(new LinkedHashMap<>(inputs));
            Objects.requireNonNull(output, "output");
            Objects.requireNonNull(actual, "actual");
        }
    }
}
