package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.importing.ImportNote;

import java.util.List;
import java.util.Optional;

/**
 * What a Yosys run gave: the netlist (empty when Yosys refused the Verilog), the errors and warnings of its output,
 * that output whole and the Verilog files the netlist names, read from where they were run (so the machines' state
 * names can be read from them).
 */
public record YosysOutcome(Optional<YosysNetlist> netlist, List<YosysMessage> errors, List<YosysMessage> warnings,
                           String log, VerilogSources.Read sources) {

    public YosysOutcome {
        errors = List.copyOf(errors);
        warnings = List.copyOf(warnings);
    }

    /** One note of {@code module} per Yosys warning, at its file and line when it names them. */
    public List<ImportNote> warningNotes(String module) {
        return warnings.stream().map(warning -> warning.file().map(file -> ImportNote.at(
                ImportNote.Kind.APPROXIMATED, module,
                file + warning.line().stream().mapToObj(line -> ":" + line).findFirst().orElse(""),
                VerilogNotes.YOSYS_WARNING, warning.text())).orElseGet(() -> ImportNote.about(
                ImportNote.Kind.APPROXIMATED, module, VerilogNotes.YOSYS_WARNING, warning.text()))).toList();
    }
}
