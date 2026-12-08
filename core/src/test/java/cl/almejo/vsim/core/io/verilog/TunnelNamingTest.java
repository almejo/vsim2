package cl.almejo.vsim.core.io.verilog;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** A tunnel's signal with no Verilog name is named after the nearest one that has one, forward first. */
class TunnelNamingTest {

    /** Part 0 feeds part 1 (signal {@code inner}), part 1 drives {@code y}; {@code a} feeds part 0. */
    private static final BusGlue.Signal A = signal(9, 0, 101);
    private static final BusGlue.Signal INNER = signal(0, 1, 102);
    private static final BusGlue.Signal Y = signal(1, 2, 103);
    private static final BusGlue.Signal LAST = signal(2, 3, 104);
    private static final Map<Integer, String> NAMES = Map.of(101, "a", 103, "y");

    private final TunnelNaming naming = new TunnelNaming(List.of(A, INNER, Y, LAST),
            bits -> NAMES.getOrDefault(((YosysBit.Net) bits.getFirst()).number(), ""));

    @Test
    void theNearestNameForwardWins() {
        assertThat(naming.nearestPublicName(INNER)).contains("y");
    }

    @Test
    void withNothingNamedForwardTheNearestNameBackwardIsUsed() {
        assertThat(naming.nearestPublicName(LAST)).contains("y");
    }

    @Test
    void aSignalWithNoNamedOneNearHasNoName() {
        assertThat(naming.nearestPublicName(signal(7, 8, 106))).isEmpty();
    }

    private static BusGlue.Signal signal(int driver, int consumer, int net) {
        return new BusGlue.Signal(new BusGlue.Endpoint(driver, "out"), List.of(new BusGlue.Endpoint(consumer, "in")),
                List.of(new YosysBit.Net(net)));
    }
}
