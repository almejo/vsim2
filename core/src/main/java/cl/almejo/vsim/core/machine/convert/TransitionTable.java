package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.logic.TruthTableSpec;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The transition table of a coded machine (step 3 of «Convertir a circuito»).
 * <p>
 * Its columns: the state bits ({@link StateCodes#bitNames()}), the input bits ({@code inputBitNames}: the inputs the
 * conditions read, in pin order; a bus input's bits are {@code in0}, {@code in1}, … after the bus pin), the excitation
 * columns of the flip-flops ({@code D1, D0}; {@code J1, K1, J0, K0}; {@code T1, T0}, in bit order) and the output bits
 * ({@code outputBitNames}: every output pin in pin order, a bus output's bits {@code out0}, {@code out1}, …).
 * <p>
 * {@code rows} lists every code (binary and Gray: the unused ones too, in numeric order; one flip-flop per state: the
 * states' codes, in state order) with every input combination, unless there are more than
 * {@link #MAXIMUM_LISTED_ROWS} ({@code rowCount} says how many there would be; the assistant then shows the equations
 * only). {@code spec} is the same table as a truth table, inputs = state bits + input bits and outputs = excitation +
 * outputs, unused codes «no importa» (X); empty when it is wider than a {@link TruthTableSpec} allows. A Moore output
 * does not change with the inputs; it is in the same table all the same.
 */
public record TransitionTable(FlipFlopKind flipFlops, StateCodes codes, List<String> inputBitNames,
                              List<String> excitationNames, List<String> outputBitNames, long rowCount,
                              List<TransitionRow> rows, Optional<TruthTableSpec> spec) {

    /** The largest table listed row by row: the size of the largest truth table ({@value} rows, 10 inputs). */
    public static final int MAXIMUM_LISTED_ROWS = 1 << TruthTableSpec.MAXIMUM_INPUTS;

    public TransitionTable {
        Objects.requireNonNull(flipFlops, "flipFlops");
        Objects.requireNonNull(codes, "codes");
        inputBitNames = List.copyOf(inputBitNames);
        excitationNames = List.copyOf(excitationNames);
        outputBitNames = List.copyOf(outputBitNames);
        rows = List.copyOf(rows);
        Objects.requireNonNull(spec, "spec");
    }

    /** Whether {@link #rows()} lists the whole table. */
    public boolean listed() {
        return rows.size() == rowCount;
    }

    /** State bits plus input bits: the variables of every excitation and output column. */
    public int variableCount() {
        return codes.bitCount() + inputBitNames.size();
    }
}
