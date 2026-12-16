package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.io.placement.GridOccupancy;
import cl.almejo.vsim.core.tunnel.Tunnels;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The layout's numbers for every fixture at both levels, to compare a change of the layout (not a check):
 * {@code VSIM_VERILOG_NUMBERS=/some/file.md ./gradlew :core:test --tests '*VerilogLayoutNumbersTest'} writes a
 * Markdown table there: tunnel names and tunnel parts, wire crossings (a horizontal and a vertical wire passing
 * over the same point with no end there), the drawing's box in grid units², its ratio to the parts' own area, and
 * the best of three import times, and the wires' total length. {@code VSIM_VERILOG_NUMBERS_FROM=/other/folder} measures
 * the {@code <name>.<level>.json} files there instead (with {@code <name>.v} or {@code .sv} beside them), for a design
 * that is not a fixture.
 */
class VerilogLayoutNumbersTest {

    private static final int TIMED_RUNS = 3;

    @Test
    @EnabledIfEnvironmentVariable(named = "VSIM_VERILOG_NUMBERS", matches = ".+")
    void writeTheNumbers() throws Exception {
        StringBuilder table = new StringBuilder(
                "| fixture | level | parts | tunnel names | tunnel parts | crossings | area | ratio | ms | wire length "
                + "|\n"
                        + "|---|---|---|---|---|---|---|---|---|---|\n");
        String only = System.getenv().getOrDefault("VSIM_VERILOG_NUMBERS_ONLY", "");
        Optional<Path> from = Optional.ofNullable(System.getenv("VSIM_VERILOG_NUMBERS_FROM")).map(Path::of);
        for (String name : from.map(VerilogLayoutNumbersTest::designsIn).orElse(VerilogTestImports.EVERY_FIXTURE)
                .stream().filter(fixture -> only.isEmpty() || List.of(only.split(",")).contains(fixture)).toList()) {
            for (VerilogLevel level : VerilogLevel.values()) {
                if (from.isPresent() && !Files.exists(jsonIn(from.get(), name, level))) {
                    continue;
                }
                long best = Long.MAX_VALUE;
                Imported imported = null;
                for (int run = 0; run < TIMED_RUNS; run++) {
                    long start = System.nanoTime();
                    imported = from.isPresent() ? importedFrom(from.get(), name, level)
                            : VerilogTestImports.imported(name, level);
                    best = Math.min(best, System.nanoTime() - start);
                }
                CircuitDocument document = imported.result().document();
                long tunnelParts = document.components().stream()
                        .filter(component -> Tunnels.isTunnel(component.typeId())).count();
                Bounds drawing = drawingOf(document);
                table.append(String.format("| %s | %s | %d | %d | %d | %d | %d×%d = %d | %.1f | %d | %d |%n", name,
                        level, document.components().size() - tunnelParts, imported.statistics().tunnels(),
                        tunnelParts, crossings(document), drawing.width(), drawing.height(),
                        (long) drawing.width() * drawing.height(), imported.statistics().areaRatio(),
                        best / 1_000_000, wireLength(document)));
            }
        }
        Path file = Path.of(System.getenv("VSIM_VERILOG_NUMBERS"));
        Files.writeString(file, table);
        assertThat(file).exists();
    }

    /** The designs with a {@code <name>.<level>.json} in {@code folder}. */
    private static List<String> designsIn(Path folder) {
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(path -> path.getFileName().toString()).filter(name -> name.endsWith(".json"))
                    .map(name -> name.substring(0, name.indexOf('.'))).distinct().sorted().toList();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** Design {@code name} of {@code folder} imported at {@code level}, its source beside it. */
    private static Imported importedFrom(Path folder, String name, VerilogLevel level) {
        try {
            Path source = folder.resolve(name + ".v");
            String text = Files.readString(Files.exists(source) ? source : folder.resolve(name + ".sv"));
            YosysNetlist netlist = VerilogTestImports.netlistOf(Files.readString(jsonIn(folder, name, level)));
            return VerilogTestImports.imported(netlist, List.of(text), VerilogLayout.TunnelRule.DEFAULT);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static Path jsonIn(Path folder, String name, VerilogLevel level) {
        return folder.resolve(name + "." + VerilogFixturesTest.suffix(level) + ".json");
    }

    /** The wires' total length in grid units. */
    static long wireLength(CircuitDocument document) {
        return document.wires().stream().mapToLong(wire -> Math.abs(wire.end().x() - wire.start().x())
                + Math.abs(wire.end().y() - wire.start().y())).sum();
    }

    /** The box around every part and wire. */
    static Bounds drawingOf(CircuitDocument document) {
        ComponentTypeRegistry registry = VerilogTestImports.registryFor(document);
        List<Bounds> boxes = new ArrayList<>();
        for (Component component : document.components()) {
            boxes.add(registry.typeOf(component).bounds(component));
        }
        for (Wire wire : document.wires()) {
            boxes.add(Bounds.of(wire.start(), wire.end()));
        }
        return boxes.stream().reduce(Bounds::union).orElse(new Bounds(0, 0, 0, 0));
    }

    /** The points where a horizontal wire and a vertical one pass over each other with neither ending there. */
    static int crossings(CircuitDocument document) {
        Set<GridPoint> ends = new HashSet<>();
        Map<GridPoint, Integer> ways = new HashMap<>();
        for (Wire wire : document.wires()) {
            ends.add(wire.start());
            ends.add(wire.end());
            int way = wire.start().y() == wire.end().y() ? 1 : 2;
            for (GridPoint point : GridOccupancy.pointsOf(wire.start(), wire.end())) {
                ways.merge(point, way, (first, second) -> first | second);
            }
        }
        int crossings = 0;
        for (Map.Entry<GridPoint, Integer> entry : ways.entrySet()) {
            if (entry.getValue() == 3 && !ends.contains(entry.getKey())) {
                crossings++;
            }
        }
        return crossings;
    }
}
