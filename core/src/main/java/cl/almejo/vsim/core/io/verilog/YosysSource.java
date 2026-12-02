package cl.almejo.vsim.core.io.verilog;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Yosys's {@code src} attribute: where in the Verilog a cell or a wire comes from, such as
 * {@code detector-101.v:12.15-12.20}. Yosys joins several places with {@code |} when a cell merges code from many
 * lines. This is the one place that knows the format.
 */
final class YosysSource {

    /** The name of the attribute on modules, cells and wires. */
    static final String ATTRIBUTE = "src";

    private static final String PLACE_SEPARATOR = "\\|";
    private static final char FILE_END = ':';
    private static final char LINE_END = '.';

    private YosysSource() {
    }

    /** The {@code src} of {@code attributes}, when there is a non-blank one. */
    static Optional<String> of(Map<String, String> attributes) {
        return Optional.ofNullable(attributes.get(ATTRIBUTE)).filter(source -> !source.isBlank());
    }

    /** The first place of {@code source} as {@code file:line}: {@code a.v:10.19-10.30} is {@code a.v:10}. */
    static String line(String source) {
        String first = source.split(PLACE_SEPARATOR, 2)[0];
        int colon = first.lastIndexOf(FILE_END);
        if (colon < 0) {
            return first;
        }
        String position = first.substring(colon + 1);
        int dot = position.indexOf(LINE_END);
        return first.substring(0, colon + 1) + (dot < 0 ? position : position.substring(0, dot));
    }

    /** The file names {@code source} names, one per place (a name may repeat); blank names are left out. */
    static List<String> files(String source) {
        List<String> names = new ArrayList<>();
        for (String place : source.split(PLACE_SEPARATOR)) {
            int colon = place.lastIndexOf(FILE_END);
            String name = colon < 0 ? place : place.substring(0, colon);
            if (!name.isBlank()) {
                names.add(name);
            }
        }
        return names;
    }
}
