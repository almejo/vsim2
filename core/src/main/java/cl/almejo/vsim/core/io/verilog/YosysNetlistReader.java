package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.CircuitFormatException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads the JSON of Yosys's {@code write_json} into {@link YosysNetlist} records. */
public final class YosysNetlistReader {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    /** Yosys writes an integer parameter or attribute as this many binary digits. */
    private static final int INTEGER_BITS = 32;
    private static final long INTEGER_MASK = (1L << INTEGER_BITS) - 1;

    private YosysNetlistReader() {
    }

    /** Reads a netlist; anything that is not Yosys JSON is a {@link CircuitFormatException}. */
    public static YosysNetlist read(InputStream json) throws CircuitFormatException {
        JsonNode root;
        try {
            root = MAPPER.readTree(json);
        } catch (JsonProcessingException exception) {
            throw new CircuitFormatException(CircuitFormatException.Reason.INVALID_JSON,
                    exception.getOriginalMessage());
        } catch (IOException exception) {
            throw new CircuitFormatException(CircuitFormatException.Reason.READ_ERROR, exception.getMessage());
        }
        if (root == null || !root.path("modules").isObject()) {
            throw new CircuitFormatException(CircuitFormatException.Reason.INVALID_JSON,
                    "no \"modules\" object: not a Yosys netlist");
        }
        Map<String, YosysModule> modules = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : root.get("modules").properties()) {
            modules.put(entry.getKey(), module(entry.getKey(), entry.getValue()));
        }
        return new YosysNetlist(modules);
    }

    private static YosysModule module(String name, JsonNode node) throws CircuitFormatException {
        Map<String, YosysPort> ports = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : node.path("ports").properties()) {
            ports.put(entry.getKey(), new YosysPort(entry.getKey(), direction(entry.getValue().path("direction")),
                    bits(entry.getValue().path("bits"))));
        }
        Map<String, YosysCell> cells = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : node.path("cells").properties()) {
            cells.put(entry.getKey(), cell(entry.getKey(), entry.getValue()));
        }
        Map<String, YosysNet> netNames = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : node.path("netnames").properties()) {
            netNames.put(entry.getKey(), new YosysNet(entry.getKey(), bits(entry.getValue().path("bits")),
                    entry.getValue().path("hide_name").asInt(0) != 0, texts(entry.getValue().path("attributes"))));
        }
        return new YosysModule(name, ports, cells, netNames, texts(node.path("attributes")));
    }

    private static YosysCell cell(String name, JsonNode node) throws CircuitFormatException {
        Map<String, PortDirection> directions = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : node.path("port_directions").properties()) {
            directions.put(entry.getKey(), direction(entry.getValue()));
        }
        Map<String, List<YosysBit>> connections = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : node.path("connections").properties()) {
            connections.put(entry.getKey(), bits(entry.getValue()));
        }
        return new YosysCell(name, node.path("type").asText(), texts(node.path("parameters")), directions,
                connections, texts(node.path("attributes")));
    }

    /** Values are strings (bit strings or text) or integers; an integer becomes its 32 binary digits. */
    private static Map<String, String> texts(JsonNode node) {
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : node.properties()) {
            JsonNode value = entry.getValue();
            result.put(entry.getKey(), value.isIntegralNumber() ? integerText(value.asLong()) : value.asText());
        }
        return result;
    }

    private static String integerText(long value) {
        return String.format("%" + INTEGER_BITS + "s", Long.toBinaryString(value & INTEGER_MASK)).replace(' ', '0');
    }

    private static PortDirection direction(JsonNode node) throws CircuitFormatException {
        return switch (node.asText()) {
            case "input" -> PortDirection.INPUT;
            case "output" -> PortDirection.OUTPUT;
            case "inout" -> PortDirection.INOUT;
            default -> throw new CircuitFormatException(CircuitFormatException.Reason.INVALID_JSON,
                    "unknown port direction: " + node.asText());
        };
    }

    private static List<YosysBit> bits(JsonNode node) throws CircuitFormatException {
        List<YosysBit> result = new ArrayList<>();
        for (JsonNode bit : node) {
            if (bit.isIntegralNumber()) {
                result.add(new YosysBit.Net(bit.asInt()));
            } else if (bit.isTextual() && bit.asText().length() == 1 && "01xz".contains(bit.asText())) {
                result.add(new YosysBit.Constant(bit.asText().charAt(0)));
            } else {
                throw new CircuitFormatException(CircuitFormatException.Reason.INVALID_JSON,
                        "unknown bit: " + bit);
            }
        }
        return result;
    }
}
