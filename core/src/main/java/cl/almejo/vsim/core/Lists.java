package cl.almejo.vsim.core;

import java.util.List;

/** Small helpers over lists that the JDK does not have. */
public final class Lists {

    private Lists() {
    }

    /** Whether the two lists hold the very same objects (identity, not {@code equals}), in the same order. */
    public static boolean sameElements(List<?> these, List<?> those) {
        if (these.size() != those.size()) {
            return false;
        }
        for (int index = 0; index < these.size(); index++) {
            if (these.get(index) != those.get(index)) {
                return false;
            }
        }
        return true;
    }
}
