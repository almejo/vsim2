package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.CircuitFormatException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class YosysNetlistReaderTest {

    private static YosysNetlist fixture(String name, VerilogLevel level) throws IOException, CircuitFormatException {
        try (InputStream stream = Files.newInputStream(VerilogFixturesTest.FIXTURES
                .resolve(name + "." + VerilogFixturesTest.suffix(level) + ".json"))) {
            return YosysNetlistReader.read(stream);
        }
    }

    private static YosysModule only(YosysNetlist netlist) {
        assertThat(netlist.modules()).hasSize(1);
        return netlist.modules().values().iterator().next();
    }

    private static Set<String> types(YosysModule module) {
        return module.cells().values().stream().map(YosysCell::type).collect(Collectors.toSet());
    }

    @Test
    void readsTheAdderSubtractorCells() throws Exception {
        YosysNetlist netlist = fixture("sumador-restador", VerilogLevel.BLOCKS);
        assertThat(netlist.topModule()).contains("sumador_restador");
        YosysModule module = only(netlist);
        assertThat(types(module)).containsExactlyInAnyOrder("$add", "$sub", "$mux");
        YosysCell add = module.cells().values().stream().filter(cell -> cell.type().equals("$add")).findFirst()
                .orElseThrow();
        assertThat(add.parameterNumber("A_WIDTH")).isEqualTo(4);
        assertThat(add.parameterNumber("Y_WIDTH")).isEqualTo(4);
        assertThat(add.portDirections()).containsEntry("A", PortDirection.INPUT).containsEntry("Y",
                PortDirection.OUTPUT);
        YosysCell mux = module.cells().values().stream().filter(cell -> cell.type().equals("$mux")).findFirst()
                .orElseThrow();
        assertThat(mux.parameterNumber("WIDTH")).isEqualTo(4);
        assertThat(mux.connections().get("Y")).isEqualTo(module.ports().get("y").bits());
        assertThat(module.ports().get("y").direction()).isEqualTo(PortDirection.OUTPUT);
        assertThat(module.ports().get("a").bits()).hasSize(4).allMatch(bit -> bit instanceof YosysBit.Net);
    }

    @Test
    void readsConstantsAsConstantBits() throws Exception {
        YosysModule module = only(fixture("buses", VerilogLevel.BLOCKS));
        List<YosysBit> bits = module.ports().get("y").bits();
        assertThat(bits).hasSize(4);
        boolean hasConstant = module.cells().values().stream()
                .flatMap(cell -> cell.connections().values().stream()).flatMap(List::stream)
                .anyMatch(bit -> bit instanceof YosysBit.Constant);
        boolean constantsKnown = module.cells().values().stream()
                .flatMap(cell -> cell.connections().values().stream()).flatMap(List::stream)
                .filter(bit -> bit instanceof YosysBit.Constant)
                .allMatch(bit -> "01xz".indexOf(((YosysBit.Constant) bit).value()) >= 0);
        assertThat(hasConstant || bits.stream().anyMatch(bit -> bit instanceof YosysBit.Constant)).isTrue();
        assertThat(constantsKnown).isTrue();
    }

    @Test
    void readsTheFsmTables() throws Exception {
        YosysModule module = only(fixture("detector-101", VerilogLevel.BLOCKS));
        List<YosysCell> machines = module.cells().values().stream().filter(cell -> cell.type().equals("$fsm"))
                .toList();
        assertThat(machines).hasSize(1);
        assertThat(types(module)).containsExactly("$fsm");
        YosysCell machine = machines.get(0);
        assertThat(machine.parameterBits("STATE_TABLE")).isEqualTo("011000");
        assertThat(machine.parameterNumber("STATE_NUM")).isEqualTo(3);
        assertThat(machine.parameterBits("TRANS_TABLE")).isNotEmpty().matches("[01xz-]+");
        assertThat(machine.connections()).containsKeys("CLK", "CTRL_IN", "CTRL_OUT");
    }

    @Test
    void readsTheEnumStateNamesOfTheSvDetector() throws Exception {
        // Yosys's own Verilog frontend writes the enum names as cell attributes (slang's JSON does not), so this
        // uses a small JSON in that shape.
        String json = "{\"modules\": {\"m\": {\"attributes\": {\"top\": \"00000000000000000000000000000001\"},"
                + "\"ports\": {}, \"cells\": {\"fsm\": {\"type\": \"$fsm\", \"parameters\": {\"STATE_NUM\": 3},"
                + "\"attributes\": {\"enum_value_00\": \"\\\\S0\", \"enum_value_01\": \"\\\\S1\","
                + "\"enum_value_10\": \"\\\\S2\", \"fsm_encoding\": 7},"
                + "\"port_directions\": {}, \"connections\": {}}}, \"netnames\": {}}}}";
        YosysCell machine = only(YosysNetlistReader.read(stream(json))).cells().get("fsm");
        assertThat(machine.attributes()).containsEntry("enum_value_00", "\\S0")
                .containsEntry("enum_value_01", "\\S1").containsEntry("enum_value_10", "\\S2");
        assertThat(machine.parameterNumber("STATE_NUM")).isEqualTo(3);
    }

    @Test
    void slangReadsTheSystemVerilogMachines() throws Exception {
        assertThat(types(only(fixture("detector-101-sv", VerilogLevel.BLOCKS)))).containsExactly("$fsm");
        assertThat(types(only(fixture("paquete-sv", VerilogLevel.BLOCKS)))).containsExactly("$fsm");
    }

    @Test
    void semaforoIsAMachineAndMaquinaRaraIsNot() throws Exception {
        assertThat(types(only(fixture("semaforo", VerilogLevel.BLOCKS)))).containsExactly("$fsm");
        assertThat(types(only(fixture("maquina-rara", VerilogLevel.BLOCKS)))).doesNotContain("$fsm");
    }

    @ParameterizedTest
    @ValueSource(strings = {"sumador-restador", "contador", "semaforo", "maquina-rara", "paquete-sv"})
    void gateLevelHasOnlyBasicGatesAndTwoFlipFlops(String name) throws Exception {
        YosysModule module = only(fixture(name, VerilogLevel.BASIC_GATES));
        assertThat(types(module)).isNotEmpty().allMatch(type -> Set.of("$_AND_", "$_OR_", "$_XOR_", "$_NOT_",
                "$_DFF_P_", "$_DFF_PP0_").contains(type));
    }

    @Test
    void readsNetNames() throws Exception {
        YosysModule module = only(fixture("mux2", VerilogLevel.BLOCKS));
        assertThat(module.netNames()).containsKey("sel");
        assertThat(module.netNames().get("sel").bits()).hasSize(1);
        assertThat(module.netNames().get("sel").hideName()).isFalse();
    }

    @Test
    void notYosysJsonIsAFormatProblem() {
        assertThatThrownBy(() -> YosysNetlistReader.read(stream("this is not json")))
                .isInstanceOf(CircuitFormatException.class);
        assertThatThrownBy(() -> YosysNetlistReader.read(stream("{\"format\": \"vsim2\"}")))
                .isInstanceOf(CircuitFormatException.class);
        assertThatThrownBy(() -> YosysNetlistReader.read(stream("[1, 2]")))
                .isInstanceOf(CircuitFormatException.class);
    }

    private static InputStream stream(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }
}
