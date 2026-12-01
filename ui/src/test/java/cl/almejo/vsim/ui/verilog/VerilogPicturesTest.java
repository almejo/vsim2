package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.io.verilog.VerilogImporter;
import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.core.io.verilog.YosysNetlist;
import cl.almejo.vsim.core.io.verilog.YosysNetlistReader;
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

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pictures of every Verilog fixture imported at both levels, to look at the layout (not a check):
 * {@code VSIM_VERILOG_PICTURES=/some/folder ./gradlew :ui:test --tests '*VerilogPicturesTest'} writes
 * {@code <fixture>.<level>.png} there.
 */
class VerilogPicturesTest {

    private static final Path FIXTURES = Path.of("../core/src/test/resources/fixtures/verilog");
    private static final int SCALE = 2;
    /** Events run before the picture, so the wires show settled values (a clocked circuit has none to run). */
    private static final int SETTLING_STEPS = 10_000;

    @Test
    @EnabledIfEnvironmentVariable(named = "VSIM_VERILOG_PICTURES", matches = ".+")
    void drawEveryFixture() throws Exception {
        Path folder = Path.of(System.getenv("VSIM_VERILOG_PICTURES"));
        Files.createDirectories(folder);
        List<Path> netlists;
        try (var files = Files.list(FIXTURES)) {
            netlists = files.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        }
        for (Path json : netlists) {
            YosysNetlist netlist;
            try (InputStream stream = Files.newInputStream(json)) {
                netlist = YosysNetlistReader.read(stream);
            }
            String top = netlist.topModule().orElseThrow();
            ComponentTypeRegistry registry = StandardComponentTypes.registry();
            CircuitDocument document = VerilogImporter.importModule(netlist, top, registry, List.of(),
                    type -> "No se pudo traducir: " + type).document();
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
        assertThat(netlists).hasSizeGreaterThan(VerilogLevel.values().length);
    }
}
