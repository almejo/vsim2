package cl.almejo.vsim.ui.i18n;

import java.util.Collection;
import java.util.stream.Collectors;

/**
 * Names the user gave (states, pins, outputs) between quotes, «Falla» or “Falla”, so a sentence shows they are names.
 */
public final class QuotedNames {

    private static final String SEPARATOR = ", ";

    private QuotedNames() {
    }

    /** {@code name} between the quotes of the language. */
    public static String of(String name) {
        return Messages.format("machine.quotedName", name);
    }

    /** Each of {@code names} quoted, separated by commas. */
    public static String list(Collection<String> names) {
        return names.stream().map(QuotedNames::of).collect(Collectors.joining(SEPARATOR));
    }
}
