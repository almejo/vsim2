package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.importing.ImportNote;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The initial values a module declares ({@code reg [3:0] r = 4'd13}: Yosys's {@code init} attribute on the wire).
 * VSim's registers start at 0, so a wire that starts at something else is noted, once per wire: never silent.
 */
final class VerilogInitialValues {

    /** Bits of a text that fit a decimal number: the longest binary text {@code Long.parseLong} reads as positive. */
    private static final int LONGEST_NUMBER_TEXT = 63;
    private static final char ONE = '1';

    private VerilogInitialValues() {
    }

    /** One note for each named wire of {@code module} that starts at a value other than 0. */
    static List<ImportNote> notes(YosysModule module) {
        List<ImportNote> notes = new ArrayList<>();
        for (YosysNet net : module.netNames().values()) {
            Optional<String> initial = net.initialValue().filter(VerilogInitialValues::isNotZero);
            if (!net.hideName() && initial.isPresent()) {
                notes.add(VerilogNotes.note(ImportNote.Kind.DIFFERENT, module.name(), net.source(),
                        VerilogNotes.INITIAL_VALUE, net.name(), valueText(initial.get())));
            }
        }
        return notes;
    }

    /** Whether some bit is 1 (an undefined bit starts as anything: nothing to say about it). */
    private static boolean isNotZero(String bits) {
        return bits.indexOf(ONE) >= 0;
    }

    /** The bits (most significant first) as a decimal number, undefined bits as 0; as the bits when too long. */
    private static String valueText(String bits) {
        String zeroed = bits.replaceAll("[^01]", "0");
        return zeroed.length() > LONGEST_NUMBER_TEXT ? zeroed : String.valueOf(Long.parseLong(zeroed, 2));
    }
}
