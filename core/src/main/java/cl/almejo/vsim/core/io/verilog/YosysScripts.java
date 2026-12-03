package cl.almejo.vsim.core.io.verilog;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * The Yosys scripts (the {@code -p} argument) that read the sources and write {@link #OUTPUT_FILE} in the working
 * directory. File names are relative and quoted, so spaces and accents work; a name with a double quote is not
 * supported.
 *
 * <p>Frontend: {@code .v} files go through {@code read_verilog -sv}; {@code .sv} files through
 * {@code read_slang --threads 1} (full SystemVerilog: packages, imports; WebAssembly builds of Yosys have no
 * threads), which cannot take a name with spaces, quotes or semicolons: see {@link #safeName}. A mix reads each kind
 * with its own command, so a {@code .v} module cannot use a {@code .sv} one's packages and slang does not see the
 * {@code .v} modules.
 *
 * <p>{@link Reader#CLASSIC} reads every file, {@code .sv} too, with {@code read_verilog -sv}: slang is stricter and
 * refuses code the classic reader takes (a net read in an {@code initial} block, for one), so {@link YosysRun} runs
 * the script again with it when slang refuses.
 */
public final class YosysScripts {

    /** The file every script writes, in the working directory; the help the UI shows names it too. */
    public static final String OUTPUT_FILE = "out.json";
    /** What {@link #modules} writes after {@code hierarchy -auto-top}: the design with only Yosys's guessed top. */
    public static final String TOP_FILE = "top.json";
    private static final int REPLACEMENT = '_';
    private static final String WRITE_OUTPUT = "write_json " + OUTPUT_FILE;

    /** Which Yosys frontend reads the {@code .sv} files. */
    public enum Reader {
        /** {@code read_slang}: full SystemVerilog, strict. The first choice. */
        SLANG,
        /** {@code read_verilog -sv}: what the {@code .v} files always use; lenient, no packages. */
        CLASSIC
    }

    private YosysScripts() {
    }

    /**
     * A quick pass that finds the modules ({@link #OUTPUT_FILE}, everything read) and guesses the top one
     * ({@code hierarchy -auto-top} drops the other candidates, so it writes its own {@link #TOP_FILE}).
     */
    public static String modules(List<String> fileNames) {
        return modules(fileNames, Reader.SLANG);
    }

    /** {@link #modules(List)} with {@code reader} for the {@code .sv} files. */
    public static String modules(List<String> fileNames, Reader reader) {
        return read(fileNames, reader) + "; proc; " + WRITE_OUTPUT + "; hierarchy -auto-top; write_json " + TOP_FILE;
    }

    /** The pass that gives the circuit of {@code top} at the chosen level. */
    public static String circuit(VerilogLevel level, List<String> fileNames, String top) {
        return circuit(level, fileNames, top, Reader.SLANG);
    }

    /** {@link #circuit(VerilogLevel, List, String)} with {@code reader} for the {@code .sv} files. */
    public static String circuit(VerilogLevel level, List<String> fileNames, String top, Reader reader) {
        String common = read(fileNames, reader) + "; hierarchy -check -top " + top + "; proc; flatten; ";
        return switch (level) {
            // The first opt prepares the design for fsm_detect (its documentation asks for it; without it slang's
            // output has no machine found).
            case BLOCKS -> common + "opt -nosdff -nodffe; fsm -expand -norecode -nomap; opt -nosdff -nodffe; "
                    + "pmuxtree; wreduce; opt_clean; " + WRITE_OUTPUT;
            // dfflegalize leaves only plain D flip-flops, ones with an asynchronous reset to 0 (VSim's register
            // CLR) and positive D latches (an inferred latch is a classic mistake; a negative one gets a NOT):
            // enables and synchronous resets become gates, a reset to 1 an inverted flip-flop; abc runs again to map
            // the gates it added.
            case BASIC_GATES -> common + "synth -flatten -top " + top + "; abc -g AND,OR,XOR; "
                    + "dfflegalize -cell $_DFF_P_ 01 -cell $_DFF_PP0_ 01 -cell $_DLATCH_P_ 01; abc -g AND,OR,XOR; "
                    + "opt_clean; " + WRITE_OUTPUT;
        };
    }

    /** Whether a script over {@code fileNames} reads something with slang, so {@link Reader#CLASSIC} would differ. */
    public static boolean hasSystemVerilog(List<String> fileNames) {
        return fileNames.stream().anyMatch(YosysScripts::isSystemVerilog);
    }

    private static String read(List<String> fileNames, Reader reader) {
        if (reader == Reader.CLASSIC) {
            return "read_verilog -sv " + quoted(fileNames);
        }
        List<String> systemVerilog = fileNames.stream().filter(YosysScripts::isSystemVerilog).toList();
        List<String> plain = fileNames.stream().filter(name -> !isSystemVerilog(name)).toList();
        StringBuilder script = new StringBuilder();
        if (!plain.isEmpty()) {
            script.append("read_verilog -sv ").append(quoted(plain));
        }
        if (!systemVerilog.isEmpty()) {
            script.append(script.isEmpty() ? "" : "; ").append("read_slang --threads 1 ")
                    .append(slangNames(systemVerilog));
        }
        return script.toString();
    }

    private static boolean isSystemVerilog(String fileName) {
        return fileName.toLowerCase(Locale.ROOT).endsWith(".sv");
    }

    /**
     * {@code original} as a name the scripts accept: a {@code .sv} name loses what {@code read_slang} cannot take
     * (white space, quotes, semicolons) and any other loses the double quote that would end its quoting; each becomes
     * an underscore. Names that were fine come back unchanged.
     */
    public static String safeName(String original) {
        return original.codePoints().map(character -> isSystemVerilog(original) ? slangSafe(character)
                : quoteSafe(character)).collect(StringBuilder::new, StringBuilder::appendCodePoint,
                StringBuilder::append).toString();
    }

    private static int slangSafe(int character) {
        boolean unsafe = Character.isWhitespace(character) || character == '"' || character == '\''
                || character == ';';
        return unsafe ? REPLACEMENT : character;
    }

    private static int quoteSafe(int character) {
        return character == '"' ? REPLACEMENT : character;
    }

    /** {@code read_slang} takes quotes literally and has no way to write a space in a name: plain names only. */
    private static String slangNames(List<String> fileNames) {
        for (String name : fileNames) {
            if (!slangSafe(name)) {
                throw new IllegalArgumentException("read_slang cannot read a file named '" + name
                        + "': copy it under a name without spaces, quotes or semicolons");
            }
        }
        return String.join(" ", fileNames);
    }

    private static boolean slangSafe(String name) {
        return name.codePoints().allMatch(character -> slangSafe(character) == character);
    }

    private static String quoted(List<String> fileNames) {
        return fileNames.stream().map(name -> "\"" + name + "\"").collect(Collectors.joining(" "));
    }
}
