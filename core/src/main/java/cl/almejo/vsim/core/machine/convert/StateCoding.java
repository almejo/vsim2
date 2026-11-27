package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gives a machine's states their codes ({@link StateCodes}). The states are taken in diagram order starting from the
 * initial one (the initial state, then the others as the model lists them), so the initial state is all zeros, which is
 * also what every flip-flop holds when the circuit is switched on (with one flip-flop per state because the initial
 * state's flip-flop keeps its complement).
 */
final class StateCoding {

    /** The letter of every state bit: {@code Q1}, {@code QS0}. */
    static final String BIT_PREFIX = "Q";

    private StateCoding() {
    }

    static StateCodes codes(StateMachine machine, StateEncoding encoding) {
        List<MachineState> ordered = ordered(machine);
        Set<String> taken = ConversionColumns.takenNames(machine);
        return encoding == StateEncoding.ONE_HOT ? oneHot(ordered, taken) : numbered(ordered, encoding, taken);
    }

    /** The initial state first, then the others in model order; the model's order when there is no initial state. */
    static List<MachineState> ordered(StateMachine machine) {
        List<MachineState> ordered = new ArrayList<>();
        machine.initialStateId().flatMap(machine::state).ifPresent(ordered::add);
        machine.states().stream().filter(state -> !ordered.contains(state)).forEach(ordered::add);
        return ordered;
    }

    /** The bits binary and Gray need for {@code stateCount} states: at least one. */
    static int bitCount(int stateCount) {
        return Math.max(1, Integer.SIZE - Integer.numberOfLeadingZeros(Math.max(0, stateCount - 1)));
    }

    private static StateCodes numbered(List<MachineState> ordered, StateEncoding encoding, Set<String> taken) {
        int bits = bitCount(ordered.size());
        List<String> wanted = new ArrayList<>();
        for (int bit = bits - 1; bit >= 0; bit--) {
            wanted.add(BIT_PREFIX + bit);
        }
        Map<String, String> codes = new LinkedHashMap<>();
        List<Integer> usedValues = new ArrayList<>();
        for (int index = 0; index < ordered.size(); index++) {
            int value = encoding == StateEncoding.GRAY ? index ^ index >> 1 : index;
            usedValues.add(value);
            codes.put(ordered.get(index).id(), binary(value, bits));
        }
        List<String> unused = new ArrayList<>();
        for (int value = 0; value < 1 << bits; value++) {
            if (!usedValues.contains(value)) {
                unused.add(binary(value, bits));
            }
        }
        return new StateCodes(ConversionColumns.unique(wanted, taken), codes, unused, encoding);
    }

    /**
     * One flip-flop per state, the initial state's keeping its complement ({@link StateCodes#storesComplement}): the
     * initial state is all zeros, like every flip-flop at power-on, and any other state has its own bit and the
     * initial state's at 1.
     */
    private static StateCodes oneHot(List<MachineState> ordered, Set<String> taken) {
        List<String> wanted = new ArrayList<>();
        Map<String, String> codes = new LinkedHashMap<>();
        for (int index = 0; index < ordered.size(); index++) {
            wanted.add(BIT_PREFIX + ordered.get(index).name());
            StringBuilder code = new StringBuilder("0".repeat(ordered.size()));
            if (index > 0) {
                code.setCharAt(0, '1');
                code.setCharAt(index, '1');
            }
            codes.put(ordered.get(index).id(), code.toString());
        }
        return new StateCodes(ConversionColumns.unique(wanted, taken), codes, List.of(), StateEncoding.ONE_HOT);
    }

    /** {@code value} in {@code bits} binary digits, the most significant first. */
    static String binary(long value, int bits) {
        StringBuilder text = new StringBuilder();
        for (int bit = bits - 1; bit >= 0; bit--) {
            text.append((value >> bit & 1) == 1 ? '1' : '0');
        }
        return text.toString();
    }
}
