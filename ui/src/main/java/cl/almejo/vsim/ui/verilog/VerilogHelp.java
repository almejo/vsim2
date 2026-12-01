package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.core.io.verilog.YosysScripts;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.List;

/** The commands that make the JSON this import reads. */
public final class VerilogHelp {

    /** The program that runs Yosys when it was installed with {@code pipx install yowasp-yosys}. */
    private static final String PROGRAM = "yowasp-yosys";

    /** One command line: what it makes ({@code label}) and the line to paste in a terminal. */
    public record Command(String label, String text) {
    }

    private VerilogHelp() {
    }

    /** The four command lines: «Bloques» and «Compuertas básicas», each for {@code .v} and for {@code .sv}. */
    public static List<Command> commands() {
        String module = Messages.text(VerilogImportTexts.EXAMPLE_MODULE);
        String plain = Messages.text(VerilogImportTexts.EXAMPLE_FILE_V);
        String systemVerilog = Messages.text(VerilogImportTexts.EXAMPLE_FILE_SV);
        return List.of(
                command(VerilogImportTexts.HELP_BLOCKS_V, VerilogLevel.BLOCKS, plain, module),
                command(VerilogImportTexts.HELP_BLOCKS_SV, VerilogLevel.BLOCKS, systemVerilog, module),
                command(VerilogImportTexts.HELP_GATES_V, VerilogLevel.BASIC_GATES, plain, module),
                command(VerilogImportTexts.HELP_GATES_SV, VerilogLevel.BASIC_GATES, systemVerilog, module));
    }

    /**
     * The script goes between single quotes: it has double quotes of its own around the file names, and a shell
     * (bash, zsh, PowerShell) takes single-quoted text as it is.
     */
    private static Command command(String labelKey, VerilogLevel level, String fileName, String module) {
        String script = YosysScripts.circuit(level, List.of(fileName), module);
        return new Command(Messages.text(labelKey), PROGRAM + " -p '" + script + "'");
    }
}
