package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.tunnel.Tunnels;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Modules the size of a class exercise (an 8-bit ALU, a counter with comparators): they import in seconds, not
 * minutes, still join exactly their pins, still compute like the source, and a cancelled import stops.
 *
 * <p>Measured on the development machine (2026-12-02, 22 cores, busy with other builds): the ALU in gates 2.0 to
 * 2.8 s (it took 2 min 46 s before the routes were searched in a box; 1.6 s once a big module's first try stops at
 * its first tunnel and the second has a row more between its parts), in blocks 30 to 60 ms; the counter with
 * comparators in gates 0.3 s (3.5 min before). The bounds are three times the targets (5 s and 1 s), so a slower
 * machine or a busy one does not fail them.
 */
class VerilogBigModulesTest {

    /** The ALU at «Compuertas básicas» (256 parts, 1 250 wires). */
    private static final Duration MOST_GATE_LEVEL_TIME = Duration.ofSeconds(15);
    /** The ALU at «Bloques» (36 parts). */
    private static final Duration MOST_BLOCK_LEVEL_TIME = Duration.ofSeconds(3);

    static final List<String> BIG_FIXTURES = List.of("alu-8", "contador-comparador");

    /**
     * The other busy fixtures: they fall back to a track per signal and use the rip-up, the tunnels and the squeezed
     * rows, the layout paths with the most room for a wire that joins the wrong pins.
     */
    static final List<String> OTHER_BUSY_FIXTURES = List.of("desplazamientos", "indice-variable", "dos-maquinas");

    private static final Map<String, Imported> IMPORTS = new ConcurrentHashMap<>();

    static Stream<Arguments> everyBigFixture() {
        return BIG_FIXTURES.stream()
                .flatMap(name -> Stream.of(VerilogLevel.values()).map(level -> Arguments.of(name, level)));
    }

    @Test
    void theAluAtGateLevelImportsInAFewSeconds() {
        assertThat(timeToImport("alu-8", VerilogLevel.BASIC_GATES, MOST_GATE_LEVEL_TIME))
                .isLessThan(MOST_GATE_LEVEL_TIME);
    }

    @Test
    void theAluAtBlockLevelImportsInASecond() {
        assertThat(timeToImport("alu-8", VerilogLevel.BLOCKS, MOST_BLOCK_LEVEL_TIME)).isLessThan(MOST_BLOCK_LEVEL_TIME);
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("everyBigFixture")
    void everyNetJoinsExactlyItsPins(String name, VerilogLevel level) {
        VerilogLayoutTest.assertJoinsExactly(imported(name, level));
    }

    static Stream<Arguments> everyOtherBusyFixture() {
        return OTHER_BUSY_FIXTURES.stream()
                .flatMap(name -> Stream.of(VerilogLevel.values()).map(level -> Arguments.of(name, level)));
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("everyOtherBusyFixture")
    void everyNetOfTheOtherBusyFixturesJoinsExactlyItsPins(String name, VerilogLevel level) {
        VerilogLayoutTest.assertJoinsExactly(imported(name, level));
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("everyBigFixture")
    void noWireCrossesABody(String name, VerilogLevel level) {
        VerilogLayoutTest.assertNoWireCrossesABody(imported(name, level).result().document());
    }

    /**
     * The ALU in gates draws with wires only, or nearly: it had 10 tunnel names (b[4], y[1], y[2], six ANDs and an
     * OR) before wires could take back others' wires and a big module got a second try with a row more between its
     * parts (measured 2026-12-02: none).
     */
    @Test
    void theAluInGatesNeedsAlmostNoTunnels() {
        assertThat(imported("alu-8", VerilogLevel.BASIC_GATES).statistics().tunnels()).isLessThanOrEqualTo(2);
    }

    /** A tunnel, when one is needed, carries the Verilog signal's name (or a made-up one), never a net number. */
    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("everyBigFixture")
    void tunnelsCarryReadableNames(String name, VerilogLevel level) {
        List<Component> tunnels = imported(name, level).result().document().components().stream()
                .filter(component -> Tunnels.isTunnel(component.typeId())).toList();
        assertThat(tunnels).allSatisfy(tunnel -> assertThat(Tunnels.nameOf(tunnel))
                .matches("[A-Za-z_][A-Za-z0-9_]*(\\[[0-9]+(:[0-9]+)?])?(·[0-9]+)?"));
    }

    /**
     * Gate-level tunnels are named after Verilog signals (y[3]·1), never after the gate (and_4). No fixture needs a
     * tunnel with the default rule since the layout round, so a rule that tunnels every long wire forces them.
     */
    @Test
    void theGateLevelTunnelsAreNamedAfterSignalsNotGates() {
        List<String> names = forcedTunnels().result().document().components().stream()
                .filter(component -> Tunnels.isTunnel(component.typeId())).map(Tunnels::nameOf).distinct().toList();
        assertThat(names).isNotEmpty()
                .noneMatch(name -> name.matches("(and|or|xor|not|nand|nor|xnor|mux|buffer)\\w*_\\d+"));
        assertThat(names).allMatch(name -> name.matches("[A-Za-z_][A-Za-z0-9_]*(\\[[0-9]+(:[0-9]+)?])?(·[0-9]+)?"));
    }

    /** The tunnels are one informational line (the count and the first names), not a notice each. */
    @Test
    void theTunnelsAreOneInformationalLine() {
        List<ImportNote> notes = forcedTunnels().result().notes();
        assertThat(notes).filteredOn(note -> note.kind() == ImportNote.Kind.APPROXIMATED
                && note.messageKey().contains("unnel")).isEmpty();
        assertThat(notes).filteredOn(note -> note.messageKey().equals(VerilogNotes.TUNNELS)).singleElement()
                .satisfies(note -> {
                    assertThat(note.kind()).isEqualTo(ImportNote.Kind.INFORMATION);
                    assertThat(note.arguments()).hasSize(2);
                    assertThat(note.arguments().getFirst()).matches("[1-9][0-9]*");
                    assertThat(note.arguments().get(1).split(", ")).hasSizeLessThanOrEqualTo(7);
                });
    }

    @ParameterizedTest
    @EnumSource(VerilogLevel.class)
    void theAluComputesLikeTheSource(VerilogLevel level) {
        ExampleSimulation simulation = VerilogImporterTest.simulation(imported("alu-8", level));
        assertThat(alu(simulation, 100, 27, 0)).isEqualTo(127);
        assertThat(alu(simulation, 200, 100, 0)).isEqualTo(44);
        assertThat(alu(simulation, 27, 100, 1)).isEqualTo(183);
        assertThat(alu(simulation, 0b1100_1010, 0b1010_0110, 2)).isEqualTo(0b1000_0010);
        assertThat(alu(simulation, 0b1100_1010, 0b1010_0110, 3)).isEqualTo(0b1110_1110);
        assertThat(alu(simulation, 0b1100_1010, 0b1010_0110, 4)).isEqualTo(0b0110_1100);
        assertThat(alu(simulation, 0xFF, 1, 5)).as("-1 < 1").isEqualTo(1);
        assertThat(alu(simulation, 1, 0xFF, 5)).as("1 < -1").isZero();
        assertThat(VerilogImporterTest.output(simulation, "cero")).isOne();
        assertThat(alu(simulation, 5, 5, 1)).isZero();
        assertThat(VerilogImporterTest.output(simulation, "cero")).isOne();
        assertThat(alu(simulation, 5, 5, 7)).isZero();
    }

    @ParameterizedTest
    @EnumSource(VerilogLevel.class)
    void theCounterWrapsAtItsLimit(VerilogLevel level) {
        ExampleSimulation simulation = VerilogImporterTest.simulation(imported("contador-comparador", level));
        VerilogImporterTest.set(simulation, Map.of("clk", Value.ZERO, "reset", Value.ONE, "en", Value.ONE,
                "limite", Value.of(4, 2), "umbral", Value.of(4, 1)));
        VerilogImporterTest.set(simulation, Map.of("reset", Value.ZERO));
        assertThat(VerilogImporterTest.output(simulation, "sobre")).isZero();
        List<Long> counts = new java.util.ArrayList<>();
        for (int tick = 0; tick < 4; tick++) {
            VerilogImporterTest.set(simulation, Map.of("clk", Value.ONE));
            VerilogImporterTest.set(simulation, Map.of("clk", Value.ZERO));
            counts.add(VerilogImporterTest.output(simulation, "cuenta"));
        }
        assertThat(counts).containsExactly(1L, 2L, 0L, 1L);
        assertThat(VerilogImporterTest.output(simulation, "sobre")).isOne();
    }

    /** A cancelled import stops at its next check, during the layout, and says so with the standard exception. */
    @Test
    void aCancelledImportStopsAtItsNextCheck() {
        YosysNetlist netlist = VerilogTestImports.netlist("contador-comparador", VerilogLevel.BASIC_GATES);
        AtomicInteger checks = new AtomicInteger();
        int checksBeforeCancelling = 50;
        assertThatThrownBy(() -> VerilogImporter.importModule(netlist, "contador_comparador",
                StandardComponentTypes.registry(), List.of(), UnaryOperator.identity(),
                () -> checks.incrementAndGet() > checksBeforeCancelling))
                .isInstanceOf(CancellationException.class);
        assertThat(checks.get()).isEqualTo(checksBeforeCancelling + 1);
    }

    @Test
    void anImportNeverCancelledFinishes() {
        YosysNetlist netlist = VerilogTestImports.netlist("contador-comparador", VerilogLevel.BLOCKS);
        AtomicInteger checks = new AtomicInteger();
        assertThat(VerilogImporter.importModule(netlist, "contador_comparador", StandardComponentTypes.registry(),
                List.of(), UnaryOperator.identity(), () -> {
                    checks.incrementAndGet();
                    return false;
                }).document().components()).isNotEmpty();
        assertThat(checks.get()).as("the layout checks as it goes").isGreaterThan(1);
    }

    // --- helpers ---

    private static long alu(ExampleSimulation simulation, int first, int second, int operation) {
        VerilogImporterTest.set(simulation, Map.of("a", Value.of(8, first), "b", Value.of(8, second),
                "op", Value.of(3, operation)));
        return VerilogImporterTest.output(simulation, "y");
    }

    /**
     * How long {@code name} takes to import at {@code level}; fails (without waiting for the end) when it takes more
     * than {@code most}.
     */
    private static Duration timeToImport(String name, VerilogLevel level, Duration most) {
        long start = System.nanoTime();
        Imported imported = assertTimeoutPreemptively(most, () -> VerilogTestImports.imported(name, level));
        Duration time = Duration.ofNanos(System.nanoTime() - start);
        IMPORTS.putIfAbsent(name + "." + level, imported);
        return time;
    }

    /** The gate-level sumador-restador with a rule that tunnels every wire it can. */
    private static Imported forcedTunnels() {
        return VerilogTestImports.imported(VerilogTestImports.netlist("sumador-restador", VerilogLevel.BASIC_GATES),
                VerilogTestImports.sourceTextsOf("sumador-restador"), new VerilogLayout.TunnelRule(0, 0));
    }

    private static Imported imported(String name, VerilogLevel level) {
        return IMPORTS.computeIfAbsent(name + "." + level, key -> VerilogTestImports.imported(name, level));
    }
}
