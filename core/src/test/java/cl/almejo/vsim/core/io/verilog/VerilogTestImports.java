package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.library.SubcircuitTypes;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/** The Verilog fixtures read and imported, for the importer's tests. */
final class VerilogTestImports {

    /** Every fixture with JSON (all but the one with an error). */
    static final List<String> FIXTURES = List.of("mux2", "sumador-restador", "contador", "semaforo", "detector-101",
            "detector-101-sv", "buses", "maquina-rara", "paquete-sv", "maquina-sincrona",
            "maquina-reset-bajo", "cerrojo", "inicial", "reinicio-cinco", "indefinidos");

    /** Every fixture with JSON, the big ones and the ones only other tests read included. */
    static final List<String> EVERY_FIXTURE = Stream.concat(FIXTURES.stream(),
            Stream.of("alu-8", "contador-comparador", "desplazamientos", "indice-variable",
                    "dos-maquinas")).sorted().toList();

    private VerilogTestImports() {
    }

    /** The standard types and the machines (and any user components) {@code document} holds. */
    static ComponentTypeRegistry registryFor(CircuitDocument document) {
        return StandardComponentTypes.registry().extendedWith(SubcircuitTypes.resolverFor(document));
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
        return imported(netlist(name, level), sourceTextsOf(name), VerilogLayout.TunnelRule.DEFAULT);
    }

    static Imported imported(YosysNetlist netlist, VerilogLayout.TunnelRule rule) {
        return imported(netlist, List.of(), rule);
    }

    /** The text of fixture {@code name}'s source ({@code .v}, or {@code .sv} when there is no {@code .v}). */
    static List<String> sourceTextsOf(String name) {
        return List.of(Files.exists(VerilogFixturesTest.FIXTURES.resolve(name + ".v"))
                ? FsmFixtures.source(name + ".v") : FsmFixtures.source(name + ".sv"));
    }

    static Imported imported(YosysNetlist netlist, List<String> sourceTexts, VerilogLayout.TunnelRule rule) {
        return VerilogImporter.imported(netlist, netlist.topModule().orElseThrow(),
                StandardComponentTypes.registry(), sourceTexts, UnaryOperator.identity(), rule);
    }
}
