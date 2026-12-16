package cl.almejo.vsim.core.machine;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The ids of a machine's new parts: short and numbered, the first one free. */
final class MachineIds {

    private static final String STATE_PREFIX = "s";
    private static final String TRANSITION_PREFIX = "t";

    private MachineIds() {
    }

    /** The first of {@code s0}, {@code s1}… not in {@code taken}. */
    static String freeStateId(Set<String> taken) {
        return free(STATE_PREFIX, 0, taken);
    }

    /** The first of {@code t0}, {@code t1}… not in {@code taken}. */
    static String freeTransitionId(Set<String> taken) {
        return free(TRANSITION_PREFIX, 0, taken);
    }

    /** {@code prefix} followed by the smallest number from {@code first} on not taken: {@code s3}, {@code t7}. */
    static String free(String prefix, int first, Set<String> taken) {
        int number = first;
        while (taken.contains(prefix + number)) {
            number++;
        }
        return prefix + number;
    }

    static Set<String> transitionIds(List<MachineTransition> transitions) {
        Set<String> ids = new HashSet<>();
        transitions.forEach(transition -> ids.add(transition.id()));
        return ids;
    }
}
