package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.bundled.BundledExamples;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.awt.Rectangle;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Painting a piece of the canvas leaves in it the very pixels of a whole paint, wherever its edges fall: a part skipped
 * because it is outside the clip never had anything to draw inside it. Repainting only what changed rests on this.
 */
class ClippedPaintTest {

    private static final int PIECES = 40;
    private static final int STEPS = 3;
    private static final double[] ZOOMS = {1, 1.37, 2.6};

    static Stream<String> examples() {
        return BundledExamples.ids().stream();
    }

    static Stream<String> types() {
        return StandardComponentTypes.registry().all().stream().map(ComponentType::id);
    }

    @ParameterizedTest
    @MethodSource("examples")
    void aPieceOfAnExampleIsAsInTheWhole(String id) throws Exception {
        try (SteppedCircuit circuit = SteppedCircuit.example(id)) {
            assertEveryPieceIsAsInTheWhole(circuit);
        }
    }

    @ParameterizedTest
    @MethodSource("types")
    void aPieceOfEachKindOfPartIsAsInTheWhole(String typeId) {
        try (SteppedCircuit circuit = SteppedCircuit.partsOf(typeId, Map.of(), Orientation.rotations())) {
            assertEveryPieceIsAsInTheWhole(circuit);
        }
    }

    private static void assertEveryPieceIsAsInTheWhole(SteppedCircuit circuit) {
        Random random = new Random(7);
        for (double zoom : ZOOMS) {
            PaintedCanvas whole = new PaintedCanvas(circuit.openDocument());
            PaintedCanvas pieces = new PaintedCanvas(circuit.openDocument());
            SimulationSnapshot snapshot = circuit.now();
            for (int step = 0; step < STEPS; step++) {
                snapshot = circuit.next();
            }
            for (PaintedCanvas painted : List.of(whole, pieces)) {
                painted.canvas.display(snapshot);
                painted.show(zoom, 3.3);
                painted.paintWhole();
            }
            for (int piece = 0; piece < PIECES; piece++) {
                Rectangle area = new Rectangle(random.nextInt(PaintedCanvas.WIDTH),
                        random.nextInt(PaintedCanvas.HEIGHT), 1 + random.nextInt(60), 1 + random.nextInt(60));
                pieces.paintArea(area);
                assertThat(pieces.differenceWith(whole)).as("painting %s at zoom %s", area, zoom).isEmpty();
            }
            whole.close();
            pieces.close();
        }
    }
}
