package cl.almejo.vsim.core.io.verilog;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class YosysNetlistTest {

    private static YosysNetlist netlistOf(String modules) {
        return VerilogTestImports.netlistOf("{\"modules\": {" + modules + "}}");
    }

    @Test
    void theMarkedModuleIsTheDefaultOneEvenWithOthers() {
        YosysNetlist netlist = netlistOf("\"a\": {}, \"b\": {\"attributes\": {\"top\": \"1\"}}, \"c\": {}");

        assertThat(netlist.defaultModule()).contains("b");
    }

    @Test
    void theOnlyModuleIsTheDefaultOneWithoutAMark() {
        assertThat(netlistOf("\"solo\": {}").defaultModule()).contains("solo");
    }

    @Test
    void severalUnmarkedModulesHaveNoDefaultAndNoneAtAll() {
        assertThat(netlistOf("\"a\": {}, \"b\": {}").defaultModule()).isEmpty();
        assertThat(netlistOf("").defaultModule()).isEmpty();
    }

    @Test
    void aTopAttributeOfZeroIsNotAMark() {
        assertThat(netlistOf("\"a\": {\"attributes\": {\"top\": \"0\"}}, \"b\": {}").defaultModule()).isEmpty();
    }
}
