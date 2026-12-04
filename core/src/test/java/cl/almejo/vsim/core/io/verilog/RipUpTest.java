package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.GridPoint;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** A wire with no free way takes back the few wires in its way, which are routed again; never more, never others. */
class RipUpTest {

    private static final int ROUTED = 0;
    private static final int OTHER = 1;
    private static final int TUNNELLED = 2;

    private final LayoutDrawing drawing = new LayoutDrawing(StandardComponentTypes.registry());
    private final List<Integer> routedAgain = new ArrayList<>();
    private final RipUp ripUp = new RipUp(drawing, net -> net == TUNNELLED, routedAgain::add);

    @Test
    void aWireAlongAnotherNetsWireTakesItBackAndRoutesItAgain() {
        drawing.addPath(List.of(new GridPoint(2, 0), new GridPoint(8, 0)), OTHER);
        List<GridPoint> corners = List.of(new GridPoint(0, 0), new GridPoint(10, 0));
        List<Integer> drawn = new ArrayList<>();

        boolean took = ripUp.drawTakingBack(corners, ROUTED, Set.of(), () -> drawn.add(ROUTED));

        assertThat(took).isTrue();
        assertThat(drawn).containsExactly(ROUTED);
        assertThat(routedAgain).containsExactly(OTHER);
        assertThat(drawing.wiresOf(OTHER)).isEmpty();
    }

    @Test
    void moreThanThreeNetsInTheWayAreNotTakenBack() {
        for (int net = 1; net <= 4; net++) {
            drawing.addPath(List.of(new GridPoint(2 * net, 0), new GridPoint(2 * net + 1, 0)), net + TUNNELLED);
        }
        List<Integer> drawn = new ArrayList<>();

        boolean took = ripUp.drawTakingBack(List.of(new GridPoint(0, 0), new GridPoint(20, 0)), ROUTED, Set.of(),
                () -> drawn.add(ROUTED));

        assertThat(took).isFalse();
        assertThat(drawn).isEmpty();
        assertThat(routedAgain).isEmpty();
        assertThat(drawing.wiresOf(TUNNELLED + 1)).hasSize(1);
    }

    @Test
    void aNetBeingRoutedTunnelledOrWithoutWiresIsNeverTakenBack() {
        drawing.addPath(List.of(new GridPoint(0, 0), new GridPoint(4, 0)), OTHER);
        drawing.addPath(List.of(new GridPoint(0, 2), new GridPoint(4, 2)), TUNNELLED);

        assertThat(ripUp.mayRip(OTHER)).isTrue();
        assertThat(ripUp.mayRip(TUNNELLED)).isFalse();
        assertThat(ripUp.mayRip(ROUTED)).isFalse();
        assertThat(ripUp.mayRip(drawing.newBodyNet())).isFalse();
        ripUp.startRouting(OTHER);
        assertThat(ripUp.mayRip(OTHER)).isFalse();
    }
}
