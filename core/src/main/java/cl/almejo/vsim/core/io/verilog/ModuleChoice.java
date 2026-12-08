package cl.almejo.vsim.core.io.verilog;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** The modules the user may import as the main one, and the one Yosys guesses. */
public record ModuleChoice(List<String> modules, Optional<String> top) {

    public ModuleChoice {
        modules = List.copyOf(modules);
    }

    /**
     * The candidates of {@code netlist} (every module no other module uses), and Yosys's {@code guessedTop} when it is
     * one of them. When every module is used by another (a loop) all of them are candidates.
     */
    public static ModuleChoice of(YosysNetlist netlist, Optional<String> guessedTop) {
        Set<String> used = netlist.modules().values().stream()
                .flatMap(module -> module.cells().values().stream().filter(cell -> !cell.type().equals(module.name()))
                        .map(YosysCell::type))
                .collect(Collectors.toSet());
        List<String> unused = netlist.modules().keySet().stream().filter(name -> !used.contains(name)).toList();
        List<String> candidates = unused.isEmpty() ? List.copyOf(netlist.modules().keySet()) : unused;
        return new ModuleChoice(candidates, guessedTop.filter(candidates::contains));
    }

    /** Whether the user must pick: there is more than one candidate. */
    public boolean needsQuestion() {
        return modules.size() > 1;
    }
}
