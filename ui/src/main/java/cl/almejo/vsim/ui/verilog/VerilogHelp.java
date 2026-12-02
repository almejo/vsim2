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

    /** The two command lines of {@code level}: one for {@code .v} files and one for {@code .sv}. */
    public static List<Command> commands(VerilogLevel level) {
        String module = Messages.text(VerilogImportTexts.EXAMPLE_MODULE);
        return List.of(
                command(VerilogImportTexts.HELP_FILE_V, level, Messages.text(VerilogImportTexts.EXAMPLE_FILE_V),
                        module),
                command(VerilogImportTexts.HELP_FILE_SV, level, Messages.text(VerilogImportTexts.EXAMPLE_FILE_SV),
                        module));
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
