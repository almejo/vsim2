package cl.almejo.vsim.core.io.verilog;

import java.util.Map;

/** One module of a Yosys netlist. The maps keep the order of the JSON. */
public record YosysModule(String name, Map<String, YosysPort> ports, Map<String, YosysCell> cells,
                          Map<String, YosysNet> netNames, Map<String, String> attributes) {
}
