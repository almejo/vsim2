package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.importing.ImportNote;

import java.util.List;
import java.util.Optional;

/**
 * The message keys of the Verilog import's {@link ImportNote}s, in the UI bundles under {@code # Importar Verilog}.
 * The arguments of each are listed next to it; a cell's type is Yosys's ({@code $mul}), a signal's name is the
 * Verilog one ({@code suma}, {@code estado[1:0]}).
 */
public final class VerilogNotes {

    /** A cell VSim has no part for: the cell's type. On the canvas a text says so where the cell would be. */
    public static final String UNSUPPORTED_CELL = "verilogImport.note.unsupportedCell";
    /** A cell wider than VSim's parts (32 bits): the cell's type and its width. */
    public static final String TOO_WIDE = "verilogImport.note.tooWide";
    /** A register whose asynchronous reset loads a value other than 0 (VSim's CLR clears): its name and the value. */
    public static final String RESET_VALUE = "verilogImport.note.resetValue";
    /** A shift whose amount may reach bits VSim's shifter does not read, or is signed: the shift's result. */
    public static final String SHIFT_AMOUNT = "verilogImport.note.shiftAmount";
    /** Undefined bits ({@code x}) taken as 0: the signal they are in. */
    public static final String UNDEFINED_BITS = "verilogImport.note.undefinedBits";
    /** Bits nothing drives (left unconnected): the signal they are in. */
    public static final String UNDRIVEN = "verilogImport.note.undriven";
    /** A bit driven by two cells: the second one is left unconnected; the signal. */
    public static final String TWO_DRIVERS = "verilogImport.note.twoDrivers";
    /** An {@code inout} port, imported as an input: its name. */
    public static final String INOUT_PORT = "verilogImport.note.inoutPort";
    /**
     * A signal joined by tunnels instead of a wire (a wire would have been very long, or had no way): its name. Only
     * informational: a tunnel is a normal way to draw a connection.
     */
    public static final String TUNNEL = "verilogImport.note.tunnel";

    /** The canvas text where a cell could not be translated: the cell's type. Not a note: the UI writes it. */
    public static final String UNTRANSLATED_TEXT = "verilogImport.canvas.untranslated";

    /** Every key above, for the bundle check. */
    public static final List<String> MESSAGE_KEYS = List.of(UNSUPPORTED_CELL, TOO_WIDE, RESET_VALUE, SHIFT_AMOUNT,
            UNDEFINED_BITS, UNDRIVEN, TWO_DRIVERS, INOUT_PORT, TUNNEL, UNTRANSLATED_TEXT);

    private VerilogNotes() {
    }

    /**
     * A note of {@code module} about the source place {@code source} (Yosys's {@code src} attribute, such as
     * {@code buses.v:10.19-10.30}, shown as {@code buses.v:10}); about the module as a whole when there is none.
     */
    static ImportNote note(ImportNote.Kind kind, String module, Optional<String> source, String messageKey,
                           String... arguments) {
        return source.map(VerilogNotes::place)
                .map(where -> ImportNote.at(kind, module, where, messageKey, arguments))
                .orElseGet(() -> ImportNote.about(kind, module, messageKey, arguments));
    }

    /** {@code file:line.column-line.column} (Yosys) as {@code file:line}; the first of several {@code |} places. */
    static String place(String source) {
        String first = source.split("\\|", 2)[0];
        int colon = first.lastIndexOf(':');
        if (colon < 0) {
            return first;
        }
        String position = first.substring(colon + 1);
        int dot = position.indexOf('.');
        return first.substring(0, colon + 1) + (dot < 0 ? position : position.substring(0, dot));
    }
}
