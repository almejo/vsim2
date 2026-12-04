package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.core.logic.Minimization;
import cl.almejo.vsim.core.logic.Minimizer;
import cl.almejo.vsim.core.logic.Term;
import cl.almejo.vsim.core.logic.TruthTableSpec;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * The condition of an arrow made from the cubes of its {@code TRANS_TABLE} rows (spec §3.3, §7b 4), written in the
 * notation of {@link cl.almejo.vsim.core.machine.MachineConditions}: {@code x}, {@code x'}, products joined by
 * {@code ·} (so names never run together), sums by {@code +}; the shortest products first, then by their first
 * pin. Up to {@link TruthTableSpec#MAXIMUM_INPUTS} pins the OR of the cubes is minimised by {@link Minimizer} (the
 * rows of no cube are 0, not «don't care»: the arrows of a state then never hold at once); above it the condition is
 * the plain OR of the cubes, still exact. A condition that always holds is empty («otherwise»): only the one arrow of
 * its state can be so, since a state's rows never overlap.
 */
final class FsmConditions {

    private static final String PRODUCT_SEPARATOR = "·";
    private static final String SUM_SEPARATOR = " + ";
    private static final String NEGATION = "'";

    private FsmConditions() {
    }

    /** Whether conditions over {@code pinCount} pins are minimised. */
    static boolean minimises(int pinCount) {
        return pinCount <= TruthTableSpec.MAXIMUM_INPUTS;
    }

    /** The condition of the OR of {@code cubes} (in the convention of {@link Term}) over the pins {@code pinNames}. */
    static String text(List<Term> cubes, List<String> pinNames) {
        int pinCount = pinNames.size();
        List<Term> terms = pinCount == 0 ? List.of(new Term(0, 0))
                : minimises(pinCount) ? minimised(cubes, pinNames) : List.copyOf(new LinkedHashSet<>(cubes));
        if (terms.stream().anyMatch(term -> term.mask() == 0)) {
            return "";
        }
        List<Term> ordered = new ArrayList<>(terms);
        ordered.sort(Comparator.comparingInt(Term::literalCount)
                .thenComparing(Comparator.comparingLong(Term::mask).reversed())
                .thenComparing(Comparator.comparingLong(Term::value).reversed()));
        List<String> products = ordered.stream().map(term -> product(term, pinNames)).toList();
        return String.join(SUM_SEPARATOR, products);
    }

    private static List<Term> minimised(List<Term> cubes, List<String> pinNames) {
        int rowCount = 1 << pinNames.size();
        List<LogicValue> column = new ArrayList<>(rowCount);
        for (int row = 0; row < rowCount; row++) {
            int current = row;
            column.add(cubes.stream().anyMatch(cube -> cube.covers(current)) ? LogicValue.ONE : LogicValue.ZERO);
        }
        // The table's names only need to be distinct ignoring case, as TruthTableSpec asks; the text uses pinNames.
        List<String> placeholders = new ArrayList<>();
        for (int pin = 0; pin < pinNames.size(); pin++) {
            placeholders.add("p" + pin);
        }
        TruthTableSpec spec = new TruthTableSpec("", placeholders, List.of("f"), List.of(column));
        return Minimizer.minimize(spec, Minimization.Form.SUM_OF_PRODUCTS).outputs().getFirst().terms();
    }

    private static String product(Term term, List<String> pinNames) {
        List<String> literals = new ArrayList<>();
        for (int pin = 0; pin < pinNames.size(); pin++) {
            if (term.uses(pin, pinNames.size())) {
                String name = pinNames.get(pin);
                literals.add(term.valueOf(pin, pinNames.size()) ? name : name + NEGATION);
            }
        }
        return String.join(PRODUCT_SEPARATOR, literals);
    }
}
