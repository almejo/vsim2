package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.logic.Bit;
import cl.almejo.vsim.core.logic.Term;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What a minimized term of a coded machine says in state words (step 4 without a map): the states whose code matches
 * the term's state-bit literals, those literals as «Q1 = 0», and the input literals as «N = 1». Codes no state has
 * (don't cares) are never named.
 *
 * @param stateNames    the states the state-bit literals select, in code order; empty when {@code anyState} or when
 *                      the literals select only unused codes
 * @param anyState      whether the term has no state-bit literal, so it holds in every state
 * @param bitLiterals   the state-bit literals of the term, most significant bit first
 * @param inputLiterals the input literals of the term, in input order
 */
public record TermStates(List<String> stateNames, boolean anyState, List<String> bitLiterals,
                         List<String> inputLiterals) {

    public TermStates {
        stateNames = List.copyOf(stateNames);
        bitLiterals = List.copyOf(bitLiterals);
        inputLiterals = List.copyOf(inputLiterals);
    }

    /**
     * Reads {@code term} over the variables {@code variableNames} (the state bits of {@code codes} first, then the
     * inputs) in the machine's states.
     */
    public static TermStates of(Term term, List<String> variableNames, StateCodes codes, StateMachine machine) {
        int variableCount = variableNames.size();
        int bitCount = codes.bitCount();
        List<String> bitLiterals = new ArrayList<>();
        List<String> inputLiterals = new ArrayList<>();
        for (int variable = 0; variable < variableCount; variable++) {
            if (term.uses(variable, variableCount)) {
                String literal = variableNames.get(variable) + " = "
                        + Bit.number(term.valueOf(variable, variableCount));
                (variable < bitCount ? bitLiterals : inputLiterals).add(literal);
            }
        }
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, String> entry : codes.codeByStateId().entrySet()) {
            if (matches(term, entry.getValue(), variableCount)) {
                names.add(machine.state(entry.getKey()).map(MachineState::name).orElse(entry.getKey()));
            }
        }
        boolean anyState = bitLiterals.isEmpty();
        return new TermStates(anyState ? List.of() : names, anyState, bitLiterals, inputLiterals);
    }

    private static boolean matches(Term term, String code, int variableCount) {
        for (int bit = 0; bit < code.length(); bit++) {
            if (term.uses(bit, variableCount) && term.valueOf(bit, variableCount) != (code.charAt(bit) == '1')) {
                return false;
            }
        }
        return true;
    }
}
