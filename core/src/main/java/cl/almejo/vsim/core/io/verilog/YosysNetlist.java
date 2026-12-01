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

    private static boolean isTrue(String attribute) {
        return attribute != null && attribute.chars().anyMatch(character -> character == '1');
    }
}
