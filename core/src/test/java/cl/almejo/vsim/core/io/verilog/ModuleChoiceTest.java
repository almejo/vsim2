package cl.almejo.vsim.core.io.verilog;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class ModuleChoiceTest {

    private static YosysModule module(String name, String... usedModules) {
        Map<String, YosysCell> cells = new LinkedHashMap<>();
        for (String used : usedModules) {
            cells.put("u_" + used, new YosysCell("u_" + used, used, Map.of(), Map.of(), Map.of(), Map.of()));
        }
        return new YosysModule(name, Map.of(), cells, Map.of(), Map.of());
    }

    private static YosysNetlist netlist(YosysModule... modules) {
        Map<String, YosysModule> byName = new LinkedHashMap<>();
        for (YosysModule module : modules) {
            byName.put(module.name(), module);
        }
        return new YosysNetlist(byName);
    }

    @Test
    void aModuleAnotherOneUsesIsNotACandidate() {
        ModuleChoice choice = ModuleChoice.of(netlist(module("hoja"), module("cruce", "hoja")),
                Optional.of("cruce"));

        assertThat(choice.modules()).containsExactly("cruce");
        assertThat(choice.top()).contains("cruce");
        assertThat(choice.needsQuestion()).isFalse();
    }

    @Test
    void twoModulesNobodyUsesAreAQuestionWithYosysGuessPreselected() {
        ModuleChoice choice = ModuleChoice.of(netlist(module("cruce"), module("otro")), Optional.of("otro"));

        assertThat(choice.modules()).containsExactly("cruce", "otro");
        assertThat(choice.top()).contains("otro");
        assertThat(choice.needsQuestion()).isTrue();
    }

    @Test
    void aGuessThatIsNotACandidateIsDropped() {
        ModuleChoice choice = ModuleChoice.of(netlist(module("a"), module("b")), Optional.of("zzz"));

        assertThat(choice.top()).isEmpty();
    }

    @Test
    void whenEveryModuleIsUsedByAnotherAllAreCandidates() {
        ModuleChoice choice = ModuleChoice.of(netlist(module("a", "b"), module("b", "a")), Optional.empty());

        assertThat(choice.modules()).containsExactly("a", "b");
    }

    @Test
    void aModuleUsingItselfIsStillACandidate() {
        assertThat(ModuleChoice.of(netlist(module("a", "a")), Optional.empty()).modules()).containsExactly("a");
    }

    @Test
    void anEmptyNetlistHasNothingToChoose() {
        ModuleChoice choice = ModuleChoice.of(netlist(), Optional.empty());

        assertThat(choice.modules()).isEqualTo(List.of());
        assertThat(choice.needsQuestion()).isFalse();
    }
}
