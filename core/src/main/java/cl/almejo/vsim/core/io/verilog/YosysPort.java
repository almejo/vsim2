package cl.almejo.vsim.core.io.verilog;

import java.util.List;

/** A port of a module: its name, direction and bits (least significant first). */
public record YosysPort(String name, PortDirection direction, List<YosysBit> bits) {
}
