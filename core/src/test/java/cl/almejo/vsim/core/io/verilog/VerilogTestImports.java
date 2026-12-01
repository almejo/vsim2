package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.io.CircuitFormatException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.function.UnaryOperator;

/** The Verilog fixtures read and imported, for the importer's tests. */
final class VerilogTestImports {

    /** Every fixture with JSON (all but the one with an error). */
    static final List<String> FIXTURES = List.of("mux2", "sumador-restador", "contador", "semaforo", "detector-101",
            "detector-101-sv", "buses", "maquina-rara", "paquete-sv");

    private VerilogTestImports() {
    }

    static YosysNetlist netlist(String name, VerilogLevel level) {
        try (InputStream stream = Files.newInputStream(VerilogFixturesTest.FIXTURES
                .resolve(name + "." + VerilogFixturesTest.suffix(level) + ".json"))) {
            return YosysNetlistReader.read(stream);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (CircuitFormatException exception) {
            throw new IllegalStateException(exception);
        }
    }

    static YosysNetlist netlistOf(String json) {
        try {
            return YosysNetlistReader.read(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
        } catch (CircuitFormatException exception) {
            throw new IllegalStateException(exception);
        }
    }

    static Imported imported(String name, VerilogLevel level) {
        return imported(netlist(name, level), VerilogLayout.TunnelRule.DEFAULT);
    }

    static Imported imported(YosysNetlist netlist, VerilogLayout.TunnelRule rule) {
        return VerilogImporter.imported(netlist, netlist.topModule().orElseThrow(),
                StandardComponentTypes.registry(), UnaryOperator.identity(), rule);
    }
}
