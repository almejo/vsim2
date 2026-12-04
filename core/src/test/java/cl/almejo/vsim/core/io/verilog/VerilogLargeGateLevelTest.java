package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.tunnel.Tunnels;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * A 32-bit design in gates, the size of a class's real one ({@link GateLevelMultiplier}, about 550 cells): the import
 * always ends, in seconds, and what it draws is still right. A 32-bit design with a serial multiplier of this size
 * routed for over twenty minutes, its long wires each searching a quarter of a million places.
 *
 * <p>Measured on the development machine (2026-12-02, 22 cores busy with other builds): see the report of the fix;
 * the bound is generous so a slow machine does not fail it, and the import is cancelled when it is reached, so a
 * regression fails here instead of hanging the build.
 */
class VerilogLargeGateLevelTest {

    private static final Duration MOST_TIME = Duration.ofSeconds(60);
    private static final int WIDTH = 32;
    /** Clock edges for the multiplier to finish: one per bit of the multiplier, and one more. */
    private static final int CYCLES = WIDTH + 1;
    /** See {@link #fewTunnelsLieOverSomethingElse()}. */
    private static final int MOST_TUNNELS_OVER_SOMETHING = 40;

    private static Imported imported;
    private static Duration time;

    private static synchronized Imported multiplier() {
        if (time != null && imported == null) {
            fail("the 32-bit multiplier in gates took more than " + MOST_TIME + " to import");
        }
        if (imported == null) {
            YosysNetlist netlist = GateLevelMultiplier.of(WIDTH);
            long start = System.nanoTime();
            long deadline = start + MOST_TIME.toNanos();
            try {
                imported = VerilogImporter.imported(netlist, "multiplier", StandardComponentTypes.registry(),
                        List.of(), UnaryOperator.identity(), VerilogLayout.TunnelRule.DEFAULT,
                        () -> System.nanoTime() > deadline);
            } catch (CancellationException exception) {
                time = MOST_TIME;
                fail("the 32-bit multiplier in gates took more than " + MOST_TIME + " to import", exception);
            }
            time = Duration.ofNanos(System.nanoTime() - start);
        }
        return imported;
    }

    @Test
    void theImportEndsWellWithinTheBound() {
        multiplier();
        assertThat(time).isLessThan(MOST_TIME);
    }

    @Test
    void everyNetJoinsExactlyItsPins() {
        VerilogLayoutTest.assertJoinsExactly(multiplier());
    }

    @Test
    void noPartAndNoWireIsDrawnOverAnotherPart() {
        CircuitDocument document = multiplier().result().document();
        VerilogLayoutTest.assertNoPartsOverlap(document, part -> !Tunnels.isTunnel(part.typeId()));
        VerilogLayoutTest.assertNoWireCrossesABody(document, part -> !Tunnels.isTunnel(part.typeId()));
    }

    /**
     * Few tunnels lie over something else: the ones at the pins of the product's joiners, one row apart and each fed
     * from a register far away, find no room for a tag two units thick each (measured 2026-12-03: 37 of 123 tunnels,
     * all but two of them {@code p[…]}). Known and noted as technical debt; the bound catches it getting worse.
     */
    @Test
    void fewTunnelsLieOverSomethingElse() {
        assertThat(VerilogTunnelPlacesTest.tunnelsOverSomething(multiplier().result().document()))
                .hasSizeLessThanOrEqualTo(MOST_TUNNELS_OVER_SOMETHING);
    }

    @Test
    void itMultiplies() {
        ExampleSimulation simulation = VerilogImporterTest.simulation(multiplier());
        VerilogImporterTest.set(simulation, Map.of("clk", Value.ZERO, "start", Value.ONE,
                "a", Value.of(WIDTH, 51_234), "b", Value.of(WIDTH, 40_009)));
        VerilogImporterTest.set(simulation, Map.of("clk", Value.ONE));
        VerilogImporterTest.set(simulation, Map.of("clk", Value.ZERO, "start", Value.ZERO));
        for (int cycle = 0; cycle < CYCLES; cycle++) {
            VerilogImporterTest.set(simulation, Map.of("clk", Value.ONE));
            VerilogImporterTest.set(simulation, Map.of("clk", Value.ZERO));
        }
        assertThat(VerilogImporterTest.output(simulation, "ready")).isOne();
        assertThat(VerilogImporterTest.output(simulation, "p")).isEqualTo(51_234L * 40_009L & 0xFFFF_FFFFL);
    }
}
