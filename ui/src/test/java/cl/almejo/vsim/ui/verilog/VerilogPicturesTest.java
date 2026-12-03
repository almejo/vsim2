package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.io.verilog.VerilogImporter;
import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.core.io.verilog.YosysNetlist;
import cl.almejo.vsim.core.io.verilog.YosysNetlistReader;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.netlist.Netlist;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.simulation.CircuitFlattener;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.ui.export.CircuitImage;
import cl.almejo.vsim.ui.export.ImageExport;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pictures of every Verilog fixture imported at both levels, to look at the layout (not a check):
 * {@code VSIM_VERILOG_PICTURES=/some/folder ./gradlew :ui:test --tests '*VerilogPicturesTest'} writes
 * {@code <fixture>.<level>.png} there ({@code VSIM_VERILOG_PICTURES_ONLY=alu-8,semaforo} draws only those;
 * {@code VSIM_VERILOG_PICTURES_FROM=/other/folder} reads the JSON and sources from there instead, for a design that
 * is not a fixture).
 */
class VerilogPicturesTest {

    private static final Path FIXTURES = Path.of(System.getenv()
            .getOrDefault("VSIM_VERILOG_PICTURES_FROM", "../core/src/test/resources/verilog"));
    private static final int SCALE = 2;
    /** Events run before the picture, so the wires show settled values (a clocked circuit has none to run). */
    private static final int SETTLING_STEPS = 10_000;

    /** The Verilog source of fixture JSON {@code json} ({@code name.level.json}): {@code name.v} or {@code name.sv}. */
    private static String sourceOf(Path json) throws IOException {
        String name = json.getFileName().toString();
        String base = name.substring(0, name.indexOf('.'));
        Path source = FIXTURES.resolve(base + ".v");
        return Files.readString(Files.exists(source) ? source : FIXTURES.resolve(base + ".sv"));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "VSIM_VERILOG_PICTURES", matches = ".+")
    void drawEveryFixture() throws Exception {
        Path folder = Path.of(System.getenv("VSIM_VERILOG_PICTURES"));
        Files.createDirectories(folder);
        List<String> only = List.of(System.getenv().getOrDefault("VSIM_VERILOG_PICTURES_ONLY", "").split(","));
        List<Path> netlists;
        try (Stream<Path> files = Files.list(FIXTURES)) {
            netlists = files.filter(path -> path.toString().endsWith(".json")
                    && !path.toString().contains("read-verilog")).filter(path -> only.getFirst().isEmpty()
                    || only.contains(fixtureOf(path))).sorted().toList();
        }
        for (Path json : netlists) {
            YosysNetlist netlist;
            try (InputStream stream = Files.newInputStream(json)) {
                netlist = YosysNetlistReader.read(stream);
            }
            String top = netlist.topModule().orElseThrow();
            CircuitDocument document = VerilogImporter.importModule(netlist, top, StandardComponentTypes.registry(),
                    List.of(sourceOf(json)), type -> "No se pudo traducir: " + type).document();
            ComponentTypeRegistry registry = StandardComponentTypes.registry()
                    .extendedWith(SubcircuitTypes.resolverFor(document));
            Netlist compiled = new NetlistCompiler(registry).compile(document);
            SimulationEngine engine = new SimulationEngine();
            engine.update(new CircuitFlattener(registry).flatten(document, compiled));
            for (int step = 0; step < SETTLING_STEPS && engine.nextEventTime().isPresent(); step++) {
                engine.runUntil(engine.nextEventTime().getAsLong());
            }
            CircuitImage image = CircuitImage.of(document, compiled, document.structureRevision(),
                    engine.snapshot(), registry, PainterRegistry.standard(), ColorScheme.LIGHT, Optional.empty())
                    .orElseThrow();
            String name = json.getFileName().toString().replace(".json", ".png");
            ImageExport.writePng(folder.resolve(name), image, SCALE);
            assertThat(folder.resolve(name)).exists();
        }
        assertThat(netlists).hasSizeGreaterThanOrEqualTo(VerilogLevel.values().length);
    }

    /** The fixture a JSON file is of: {@code alu-8} for {@code alu-8.compuertas.json}. */
    private static String fixtureOf(Path json) {
        String name = json.getFileName().toString();
        return name.substring(0, name.indexOf('.'));
    }
}
