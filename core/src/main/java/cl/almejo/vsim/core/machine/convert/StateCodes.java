package cl.almejo.vsim.core.machine.convert;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The code of every state (step 2 of «Convertir a circuito»): the flip-flops' names ({@code Q1, Q0}, most significant
 * first, for binary and Gray; {@code Q<state name>} for one flip-flop per state), each state's code as a string of
 * {@code 0}/{@code 1} in the order of {@code bitNames}, and the codes of binary and Gray no state has (in numeric
 * order; they are «no importa» in the table). One flip-flop per state lists no unused codes: every code but the states'
 * is unused (the initial state is all zeros, see {@link #storesComplement}). {@code encoding} says which of the three
 * it is.
 */
public record StateCodes(List<String> bitNames, Map<String, String> codeByStateId, List<String> unusedCodes,
                         StateEncoding encoding) {

    public StateCodes {
        Objects.requireNonNull(encoding, "encoding");
        bitNames = List.copyOf(bitNames);
        codeByStateId = Collections.unmodifiableMap(new LinkedHashMap<>(codeByStateId));
        unusedCodes = List.copyOf(unusedCodes);
        for (String code : codeByStateId.values()) {
            if (code.length() != bitNames.size()) {
                throw new IllegalArgumentException("code " + code + " is not " + bitNames.size() + " bits");
            }
        }
    }

    public int bitCount() {
        return bitNames.size();
    }

    /**
     * Whether flip-flop {@code bit} keeps the complement of its state: with one flip-flop per state, the initial
     * state's (the first), so that the circuit starts in the initial state when switched on with every flip-flop at 0
     * («el flip-flop de S0 guarda el negado»). Its 0 means «in the initial state», and the equations use its
     * complement for that state.
     */
    public boolean storesComplement(int bit) {
        return encoding == StateEncoding.ONE_HOT && bit == 0;
    }

    /** The code of {@code stateId}. */
    public String codeOf(String stateId) {
        return Objects.requireNonNull(codeByStateId.get(stateId), () -> "no code for state " + stateId);
    }
}
