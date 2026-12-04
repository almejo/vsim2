package cl.almejo.vsim.core.io.verilog;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The order of a part's pins and parameters is the order they were written in, in every Java run. */
class VerilogPartTest {

    @Test
    void inOrderKeepsTheOrderTheEntriesAreGivenIn() {
        Map<String, Integer> pins = VerilogPart.inOrder(Map.entry("D0", 0), Map.entry("D1", 1), Map.entry("S", 2),
                Map.entry("Y", 3), Map.entry("A", 4), Map.entry("B", 5));

        assertThat(pins.keySet()).containsExactly("D0", "D1", "S", "Y", "A", "B");
    }

    @Test
    void aPartKeepsTheOrderOfItsPinsAndOfItsParameters() {
        VerilogPart part = new VerilogPart("mux",
                VerilogPart.inOrder(Map.entry("width", 8), Map.entry("inputs", "2"), Map.entry("negate", false)),
                VerilogPart.inOrder(Map.entry("D0", List.<YosysBit>of()), Map.entry("D1", List.<YosysBit>of()),
                        Map.entry("S", List.<YosysBit>of()), Map.entry("Y", List.<YosysBit>of())), "");

        assertThat(part.parameters().keySet()).containsExactly("width", "inputs", "negate");
        assertThat(part.pinBits().keySet()).containsExactly("D0", "D1", "S", "Y");
    }
}
