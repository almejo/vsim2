package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.netlist.PinRef;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the layout draws for every fixture at both levels and for the multiplier in gates at three widths, written
 * whole, to check that a change meant to keep the drawings keeps them (not a check by itself):
 * {@code VSIM_VERILOG_SNAPSHOT=/some/folder ./gradlew :core:test --tests '*VerilogLayoutSnapshotTest'} writes one
 * file per design there (every part, wire, tunnel and text, the numbers, the notes and the nets); {@code diff -r}
 * against the folder written before the change shows any drawing that moved.
 */
class VerilogLayoutSnapshotTest {

    /** The widths of the multiplier in gates drawn: the 32-bit one takes the rip-up and tunnel paths most. */
    private static final List<Integer> MULTIPLIER_WIDTHS = List.of(8, 16, 32);

    @Test
    @EnabledIfEnvironmentVariable(named = "VSIM_VERILOG_SNAPSHOT", matches = ".+")
    void writeTheSnapshots() throws Exception {
        Path folder = Files.createDirectories(Path.of(System.getenv("VSIM_VERILOG_SNAPSHOT")));
        for (String name : VerilogTestImports.EVERY_FIXTURE) {
            for (VerilogLevel level : VerilogLevel.values()) {
                Files.writeString(folder.resolve(name + "." + level + ".txt"),
                        snapshot(VerilogTestImports.imported(name, level)));
            }
        }
        for (int width : MULTIPLIER_WIDTHS) {
            Imported multiplier = VerilogImporter.imported(GateLevelMultiplier.of(width), "multiplier",
                    StandardComponentTypes.registry(), List.of(), UnaryOperator.identity(),
                    VerilogLayout.TunnelRule.DEFAULT);
            Files.writeString(folder.resolve("multiplier-" + width + ".txt"), snapshot(multiplier));
        }
        assertThat(folder).isNotEmptyDirectory();
    }

    /**
     * The drawing in an order of its own: parts, wires and texts sorted by what they are and where (not by id or by
     * when they were drawn), then the numbers, the notes and each net's pins. The order a module's signals are
     * routed in still changes from one run of Java to the next at the «Bloques» level (a part's pins come from a
     * {@code Map.of}, whose order does), which changes the order and the ids of the same wires.
     */
    private static String snapshot(Imported imported) {
        CircuitDocument document = imported.result().document();
        List<String> lines = new ArrayList<>();
        document.components().stream().map(component -> "part " + component.typeId() + " at "
                + component.position() + " " + component.rotation() + " '" + component.label() + "' "
                + new TreeMap<>(component.parameters())).sorted().forEach(lines::add);
        document.wires().stream().map(wire -> "wire " + ends(wire)).sorted().forEach(lines::add);
        document.labels().stream().map(label -> "text '" + label.text() + "' at " + label.position()).sorted()
                .forEach(lines::add);
        lines.add(imported.statistics().toString());
        imported.result().notes().stream().map(ImportNote::toString).sorted().forEach(lines::add);
        imported.intendedNets().stream().map(net -> net.stream().map(PinRef::toString).sorted().toList().toString())
                .sorted().forEach(lines::add);
        return String.join("\n", lines) + "\n";
    }

    /** A wire's two ends, the smaller first, so a wire drawn either way reads the same. */
    private static String ends(Wire wire) {
        String start = wire.start().x() + "," + wire.start().y();
        String end = wire.end().x() + "," + wire.end().y();
        return start.compareTo(end) <= 0 ? start + " " + end : end + " " + start;
    }
}
