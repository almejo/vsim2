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
    /**
     * A signal with an initial value other than 0 ({@code reg r = 9}), where VSim's registers start at 0: its name and
     * the value.
     */
    public static final String INITIAL_VALUE = "verilogImport.note.initialValue";
    /** A shift whose amount may reach bits VSim's shifter does not read, or is signed: the shift's result. */
    public static final String SHIFT_AMOUNT = "verilogImport.note.shiftAmount";
    /**
     * Undefined bits ({@code x}) taken as 0. The note is about the part that reads them; its argument is the name that
     * part has (the port's, the register's, or the signal it drives), so two places are two notes.
     */
    public static final String UNDEFINED_BITS = "verilogImport.note.undefinedBits";
    /** Bits nothing drives (left unconnected): the undriven bits' name ({@code y[1]}), or the reading part's. */
    public static final String UNDRIVEN = "verilogImport.note.undriven";
    /** A bit driven by two cells: the second one is left unconnected; the signal (or the second part's name). */
    public static final String TWO_DRIVERS = "verilogImport.note.twoDrivers";
    /** An {@code inout} port, imported as an input: its name. */
    public static final String INOUT_PORT = "verilogImport.note.inoutPort";
    /**
     * A signal joined by tunnels instead of a wire (a wire would have been very long, or had no way): its name. Only
     * the layout's way to tell the importer which tunnels it drew; the importer turns all of a module's into one
     * {@link #TUNNELS} note, so this key has no text of its own.
     */
    static final String TUNNEL = "verilogImport.note.tunnel";
    /**
     * Informational ({@link ImportNote.Kind#INFORMATION}): how many connections go by tunnel and the first names, at
     * most {@value #MOST_TUNNEL_NAMES}, ending in {@code …} when there are more: the count, then the names as text.
     */
    public static final String TUNNELS = "verilogImport.note.tunnels";
    /** The most tunnel names the {@link #TUNNELS} note lists. */
    static final int MOST_TUNNEL_NAMES = 6;

    /** A Verilog file the netlist names was not found (or not readable) next to the JSON: the file's name. */
    public static final String SOURCE_MISSING = "verilogImport.note.sourceMissing";
    /** A Verilog file the netlist names is over 5 MiB and was not read: the file's name. */
    public static final String SOURCE_TOO_BIG = "verilogImport.note.sourceTooBig";
    /** A Verilog file the netlist names is outside the JSON's folder and was not read: the file's name. */
    public static final String SOURCE_OUTSIDE = "verilogImport.note.sourceOutside";

    /** A warning Yosys printed while reading the Verilog, as it wrote it: its text (the place is the note's own). */
    public static final String YOSYS_WARNING = "verilogImport.note.yosysWarning";

    /** The canvas text where a cell could not be translated: the cell's type. Not a note: the UI writes it. */
    public static final String UNTRANSLATED_TEXT = "verilogImport.canvas.untranslated";

    /** Every key above, for the bundle check. */
    public static final List<String> MESSAGE_KEYS = List.of(UNSUPPORTED_CELL, TOO_WIDE, INITIAL_VALUE, SHIFT_AMOUNT,
            UNDEFINED_BITS, UNDRIVEN, TWO_DRIVERS, INOUT_PORT, TUNNELS, SOURCE_MISSING, SOURCE_TOO_BIG, SOURCE_OUTSIDE,
            YOSYS_WARNING, UNTRANSLATED_TEXT);

    private VerilogNotes() {
    }

    /**
     * A note of {@code module} about the source place {@code source} (Yosys's {@code src} attribute, see {@link YosysSource}, shown
     * as {@code buses.v:10}); about the module as a whole when there is none.
     */
    static ImportNote note(ImportNote.Kind kind, String module, Optional<String> source, String messageKey,
                           String... arguments) {
        return source.map(YosysSource::line)
                .map(where -> ImportNote.at(kind, module, where, messageKey, arguments))
                .orElseGet(() -> ImportNote.about(kind, module, messageKey, arguments));
    }
}
