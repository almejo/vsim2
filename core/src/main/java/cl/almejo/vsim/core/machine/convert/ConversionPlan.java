package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.logic.ExpressionLine;
import cl.almejo.vsim.core.logic.Minimization;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Everything steps 2–4 of «Convertir a circuito» show for one choice of options, and what step 5 builds: the codes,
 * the transition table and either the minimization of the table (binary and Gray: one Karnaugh map or equation per
 * column) or the equations read from the arrows (one flip-flop per state).
 *
 * @param minimization      binary and Gray: the table minimized in the options' form; empty for one flip-flop per state
 *                          and when unavailable
 * @param equations         one flip-flop per state: one equation per excitation and output column; empty otherwise
 * @param mapFits           whether Karnaugh maps of the columns fit (state bits + input bits from
 *                          {@code KarnaughLayout.MINIMUM_INPUTS} to {@code KarnaughLayout.MAXIMUM_SPLIT_INPUTS}, the
 *                          most as two maps); above, the step shows the equations without maps
 * @param unavailableReason the message key of why these options cannot be built (binary or Gray of a machine too big
 *                          for a truth table); empty when they can
 */
public record ConversionPlan(ConversionOptions options, StateCodes codes, TransitionTable table,
                             Optional<Minimization> minimization, List<ReadEquation> equations, boolean mapFits,
                             Optional<String> unavailableReason) {

    public ConversionPlan {
        Objects.requireNonNull(options, "options");
        Objects.requireNonNull(codes, "codes");
        Objects.requireNonNull(table, "table");
        Objects.requireNonNull(minimization, "minimization");
        equations = List.copyOf(equations);
        Objects.requireNonNull(unavailableReason, "unavailableReason");
    }

    /** Whether step 5 can build these options. */
    public boolean available() {
        return unavailableReason.isEmpty();
    }

    /** The equations as «Circuito desde expresiones» lines (one flip-flop per state; empty otherwise). */
    public List<ExpressionLine> lines() {
        return equations.stream().map(ReadEquation::line).toList();
    }
}
