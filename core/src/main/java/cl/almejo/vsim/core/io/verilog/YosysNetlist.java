package cl.almejo.vsim.core.io.verilog;

import java.util.Map;
import java.util.Optional;

/** The modules Yosys wrote with {@code write_json}. */
public record YosysNetlist(Map<String, YosysModule> modules) {

    /** The module Yosys marked with the {@code top} attribute, if any. */
    public Optional<String> topModule() {
        return modules.values().stream()
                .filter(module -> isTrue(module.attributes().get("top")))
                .map(YosysModule::name)
                .findFirst();
    }

    /**
     * The module to import when the user is not asked: the one marked {@code top}, else the only module; empty when
     * there are several and none is marked (the user picks).
     */
    public Optional<String> defaultModule() {
        Optional<String> marked = topModule();
        if (marked.isPresent() || modules.size() != 1) {
            return marked;
        }
        return Optional.of(modules.values().iterator().next().name());
    }

    private static boolean isTrue(String attribute) {
        return attribute != null && attribute.chars().anyMatch(character -> character == '1');
    }
}
