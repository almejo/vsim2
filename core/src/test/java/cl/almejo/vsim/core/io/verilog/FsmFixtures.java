package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.CircuitFormatException;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The {@code $fsm} cells of the Verilog fixtures, their sources, and hand-made cells for the shapes Yosys does not
 * easily give (constant or repeated {@code CTRL_IN} bits, many inputs, machines over the limits).
 */
final class FsmFixtures {

    /** The module that holds the state machine of the hand-made cells. */
    static final String MODULE_NAME = "hecha";

    private FsmFixtures() {
    }

    /** The only module of the JSON fixture {@code fileName} (in {@link VerilogFixturesTest#FIXTURES}). */
    static YosysModule module(String fileName) {
        try (InputStream stream = Files.newInputStream(VerilogFixturesTest.FIXTURES.resolve(fileName))) {
            YosysNetlist netlist = YosysNetlistReader.read(stream);
            return netlist.modules().values().iterator().next();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (CircuitFormatException exception) {
            throw new IllegalStateException(fileName, exception);
        }
    }

    /** The {@code $fsm} cell of {@code module}. */
    static YosysCell fsm(YosysModule module) {
        return module.cells().values().stream().filter(cell -> cell.type().equals("$fsm")).findFirst()
                .orElseThrow();
    }

    /** The text of the fixture source {@code fileName}. */
    static String source(String fileName) {
        try {
            return Files.readString(VerilogFixturesTest.FIXTURES.resolve(fileName));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** One row of a hand-made table: state indices and the bits as Yosys writes them, most significant first. */
    record Row(int fromIndex, String inputs, int toIndex, String outputs) {
    }

    static Row row(int fromIndex, String inputs, int toIndex, String outputs) {
        return new Row(fromIndex, inputs, toIndex, outputs);
    }

    /**
     * A hand-made {@code $fsm} cell: rising clock, asynchronous reset (net 3, active high) to state index 0, states
     * coded 0, 1, 2… on {@code stateBits} bits, {@code inputs} as its {@code CTRL_IN} bits (least significant first)
     * and the outputs on nets 100, 101….
     */
    static YosysCell cell(int stateCount, int stateBits, List<YosysBit> inputs, int outputCount, List<Row> rows) {
        int indexBits = Math.max(1, 32 - Integer.numberOfLeadingZeros(stateCount - 1));
        StringBuilder stateTable = new StringBuilder();
        for (int index = stateCount - 1; index >= 0; index--) {
            stateTable.append(binary(index, stateBits));
        }
        StringBuilder transitionTable = new StringBuilder();
        for (Row row : rows.reversed()) {
            transitionTable.append(binary(row.fromIndex(), indexBits)).append(row.inputs())
                    .append(binary(row.toIndex(), indexBits)).append(row.outputs());
        }
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("ARST_POLARITY", "1");
        parameters.put("CLK_POLARITY", "1");
        parameters.put("CTRL_IN_WIDTH", binary(inputs.size(), 32));
        parameters.put("CTRL_OUT_WIDTH", binary(outputCount, 32));
        parameters.put("NAME", "\\state");
        parameters.put("STATE_BITS", binary(stateBits, 32));
        parameters.put("STATE_NUM", binary(stateCount, 32));
        parameters.put("STATE_NUM_LOG2", binary(indexBits, 32));
        parameters.put("STATE_RST", binary(0, 32));
        parameters.put("STATE_TABLE", stateTable.toString());
        parameters.put("TRANS_NUM", binary(rows.size(), 32));
        parameters.put("TRANS_TABLE", transitionTable.toString());
        Map<String, List<YosysBit>> connections = new LinkedHashMap<>();
        connections.put("ARST", List.of(new YosysBit.Net(3)));
        connections.put("CLK", List.of(new YosysBit.Net(2)));
        connections.put("CTRL_IN", inputs);
        connections.put("CTRL_OUT", outputNets(outputCount));
        Map<String, PortDirection> directions = new LinkedHashMap<>();
        directions.put("ARST", PortDirection.INPUT);
        directions.put("CLK", PortDirection.INPUT);
        directions.put("CTRL_IN", PortDirection.INPUT);
        directions.put("CTRL_OUT", PortDirection.OUTPUT);
        return new YosysCell("$fsm$\\state$1", "$fsm", parameters, directions, connections,
                Map.of("src", "hecha.v:7.5-7.10"));
    }

    /**
     * The module of a hand-made cell: {@code clk} (net 2), {@code reset} (net 3), the input bus {@code a} on
     * {@code inputNets} (least significant first) and the output bus {@code y} on nets 100….
     */
    static YosysModule module(YosysCell fsm, List<YosysBit> inputNets, int outputCount) {
        Map<String, YosysNet> nets = new LinkedHashMap<>();
        nets.put("clk", new YosysNet("clk", List.of(new YosysBit.Net(2)), false));
        nets.put("reset", new YosysNet("reset", List.of(new YosysBit.Net(3)), false));
        nets.put("a", new YosysNet("a", inputNets, false));
        nets.put("y", new YosysNet("y", outputNets(outputCount), false));
        return new YosysModule(MODULE_NAME, Map.of(), Map.of(fsm.name(), fsm), nets, Map.of());
    }

    /** Nets 4, 5, 6… : the bits of an input bus. */
    static List<YosysBit> inputNets(int count) {
        List<YosysBit> nets = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            nets.add(new YosysBit.Net(4 + index));
        }
        return nets;
    }

    private static List<YosysBit> outputNets(int count) {
        List<YosysBit> nets = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            nets.add(new YosysBit.Net(100 + index));
        }
        return nets;
    }

    private static String binary(long value, int width) {
        StringBuilder bits = new StringBuilder(Long.toBinaryString(value));
        while (bits.length() < width) {
            bits.insert(0, '0');
        }
        return bits.toString();
    }
}
