package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.bundled.BundledExamples;
import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.LedMatrixTypes;
import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.LabelOffset;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.app.OpenDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The canvas paints again only what a new snapshot changed, and the screen is always the one a whole paint would give:
 * each circuit runs step by step on two canvases, one painted by pieces over what it had and the other whole.
 */
class LiveRepaintTest {

    private static final int STEPS = 9;
    /** Between two steps: long enough for a memory's light to go out (200 ms) in three. */
    private static final int STEP_MILLISECONDS = 90;
    private static final List<Orientation> MIRRORED = List.of(new Orientation(Rotation.R0, true),
            new Orientation(Rotation.R90, true), new Orientation(Rotation.R180, true),
            new Orientation(Rotation.R270, true));

    /** How a circuit is seen: from all of it, {@code zoom} times larger, on a screen of {@code deviceScale}. */
    private record View(double zoom, double deviceScale) {
    }

    static Stream<String> examples() {
        return BundledExamples.ids().stream();
    }

    static Stream<String> types() {
        return StandardComponentTypes.registry().all().stream().map(ComponentType::id);
    }

    @ParameterizedTest
    @MethodSource("examples")
    void anExamplePaintedByPiecesLooksAsPaintedWhole(String id) throws Exception {
        for (View view : List.of(new View(1, 1), new View(2.37, 1), new View(0.61, 1.5))) {
            try (SteppedCircuit circuit = SteppedCircuit.example(id)) {
                runOnBoth(circuit, view);
            }
        }
    }

    @ParameterizedTest
    @MethodSource("types")
    void eachKindOfPartPaintedByPiecesLooksAsPaintedWhole(String typeId) {
        try (SteppedCircuit upright = SteppedCircuit.partsOf(typeId, Map.of(), Orientation.rotations());
             SteppedCircuit mirrored = SteppedCircuit.partsOf(typeId, Map.of(), MIRRORED)) {
            runOnBoth(upright, new View(1.13, 1));
            runOnBoth(mirrored, new View(1.9, 1.25));
        }
    }

    @Test
    void aPartThatFadesPaintedByPiecesLooksAsPaintedWhole() {
        try (SteppedCircuit circuit = SteppedCircuit.partsOf(StandardComponentTypes.LED_MATRIX,
                Map.of(LedMatrixTypes.AFTERGLOW, true), Orientation.rotations())) {
            runOnBoth(circuit, new View(1, 1));
        }
    }

    @Test
    void aPixelScreenWithItsCursorPaintedByPiecesLooksAsPaintedWhole() {
        for (String mode : pixelScreenInputs()) {
            Map<String, Object> parameters = new HashMap<>(Map.of(PixelScreenTypes.SHOW_CURSOR, true,
                    PixelScreenTypes.INPUT, mode));
            try (SteppedCircuit circuit = SteppedCircuit.partsOf(StandardComponentTypes.PIXEL_SCREEN, parameters,
                    Orientation.rotations())) {
                for (double zoom : new double[] {0.7, 1, 3.3}) {
                    assertThat(runOnBoth(circuit, new View(zoom, 1))).as("steps by pieces").isGreaterThan(STEPS / 2);
                }
            }
        }
    }

    /** A memory's light goes out with time, also when somebody else repaints only a corner of the memory. */
    @Test
    void aLightThatGoesOutInACornerGoesOutInTheWholeMemory() {
        try (SteppedCircuit circuit = SteppedCircuit.partsOf(StandardComponentTypes.RAM, Map.of(),
                Orientation.rotations())) {
            LiveScreen live = shown(circuit);
            for (int step = 0; step < STEPS && live.painted.renderer.passingLooks().isEmpty(); step++) {
                live.painted.canvas.display(circuit.next());
                live.catchUp();
            }
            CircuitRenderer.PassingLook lit = live.painted.renderer.passingLooks().values().iterator().next();
            live.painted.passTime(1_000);
            SimulationSnapshot lastShown = live.painted.canvas.displayedSnapshot();
            live.painted.canvas.display(new SimulationSnapshot(lastShown.revision(), lastShown.token(),
                    lastShown.time() + 1, true, lastShown.netValues(), lastShown.componentStates(),
                    lastShown.problems(), lastShown.failure()));
            Rectangle box = live.painted.canvas.viewport().documentTransform()
                    .createTransformedShape(lit.documentArea()).getBounds();

            live.repaint(new Rectangle(box.x + box.width / 2, box.y + box.height / 2, 20, 20));

            assertLooksAsPaintedWhole(live);
        }
    }

    /** A switch, on, with a wire at each end of the pane and a part in its middle that stays as it was. */
    private static SteppedCircuit wiresFarApart() {
        return SteppedCircuit.of(List.of(part("c1", StandardComponentTypes.SWITCH, 0, 0),
                new Wire(new ElementId("w1"), new GridPoint(4, 1), new GridPoint(10, 1)),
                part("c2", StandardComponentTypes.SWITCH, 60, 40),
                new Wire(new ElementId("w2"), new GridPoint(64, 41), new GridPoint(70, 41)),
                part("c3", StandardComponentTypes.AND, 30, 20)));
    }

    private static Component part(String id, String typeId, int x, int y) {
        return StandardComponentTypes.registry().require(typeId).newComponent(new ElementId(id), new GridPoint(x, y),
                Rotation.R0, Map.of(), "");
    }

    @Test
    void changesFarApartAreTwoSmallPiecesAndNotTheWholePane() {
        try (SteppedCircuit circuit = wiresFarApart()) {
            LiveScreen live = shown(circuit);

            live.painted.canvas.display(circuit.with(Map.of("c1", false, "c2", false)));

            assertThat(live.pieces).hasSize(2).allSatisfy(piece ->
                    assertThat(piece.width * piece.height).isLessThan(PaintedCanvas.WIDTH * PaintedCanvas.HEIGHT / 20));
            assertThat(live.pending).isNull();
            assertLooksAsPaintedWhole(live);
        }
    }

    @Test
    void aStillCircuitAsksForNothing() {
        try (SteppedCircuit circuit = wiresFarApart()) {
            LiveScreen live = shown(circuit);

            live.painted.canvas.display(circuit.now());

            assertThat(live.pieces).isEmpty();
            assertThat(live.pending).isNull();
        }
    }

    @Test
    void aChangeOutOfSightAsksForNothing() {
        try (SteppedCircuit circuit = wiresFarApart()) {
            LiveScreen live = shown(circuit);
            live.painted.canvas.viewport().zoomAt(0, 0, 4);
            live.painted.paintWhole();

            live.painted.canvas.display(circuit.with(Map.of("c2", false)));

            assertThat(live.pieces).isEmpty();
            assertThat(live.pending).isNull();
        }
    }

    @Test
    void whatSomebodyElseAskedToRepaintIsStillPainted() {
        try (SteppedCircuit circuit = wiresFarApart()) {
            LiveScreen live = shown(circuit);
            Rectangle uncovered = new Rectangle(300, 200, 120, 90);
            live.painted.cover(uncovered);
            live.repaint(uncovered); // a menu closed over the canvas

            live.painted.canvas.display(circuit.with(Map.of("c1", false)));

            assertThat(live.pieces).hasSize(1);
            assertThat(live.pending).isEqualTo(uncovered);
            assertLooksAsPaintedWhole(live);
        }
    }

    @Test
    void nothingIsPaintedTwiceWhenTheWholePaneIsWaiting() {
        try (SteppedCircuit circuit = wiresFarApart()) {
            LiveScreen live = shown(circuit);
            live.repaint(new Rectangle(PaintedCanvas.WIDTH, PaintedCanvas.HEIGHT));

            live.painted.canvas.display(circuit.with(Map.of("c1", false)));

            assertThat(live.pieces).isEmpty();
            assertLooksAsPaintedWhole(live);
        }
    }

    /** The view moved, the selection changed or an overlay follows the values: everything is painted. */
    @Test
    void whateverElseMayHaveChangedAsksForTheWholePane() {
        assertAsksForTheWholePane(canvas -> canvas.viewport().panBy(5, 0));
        assertAsksForTheWholePane(canvas -> canvas.setSize(PaintedCanvas.WIDTH - 1, PaintedCanvas.HEIGHT));
        assertAsksForTheWholePane(canvas -> canvas.selection().set(List.of(new ElementId("c3"))));
        assertAsksForTheWholePane(canvas -> canvas.setPaintBusValues(false));
        assertAsksForTheWholePane(canvas -> canvas.addOverlay((graphics, state) -> { }));
        assertAsksForTheWholePane(canvas -> canvas.addScreenOverlay((screen, pane) -> { }));
        assertAsksForTheWholePane(canvas -> canvas.glow(new Bounds(0, 0, 2, 2)));
        assertAsksForTheWholePane(canvas -> canvas.openDocument().execute(new AddElementsCommand(List.of(
                part("c9", StandardComponentTypes.LED, 10, 30)))));
    }

    private static void assertAsksForTheWholePane(Consumer<CircuitCanvas> change) {
        try (SteppedCircuit circuit = wiresFarApart()) {
            LiveScreen live = shown(circuit);
            change.accept(live.painted.canvas);

            live.painted.canvas.display(circuit.with(Map.of("c1", false)));

            assertThat(live.wholes).isEqualTo(1);
            assertThat(live.pieces).isEmpty();
        }
    }

    @Test
    void anOverlayThatStaysStillDoesNotAskForTheWholePane() {
        try (SteppedCircuit circuit = wiresFarApart()) {
            LiveScreen live = shown(circuit);
            live.painted.canvas.addOverlay(CanvasOverlay.still((graphics, state) -> { }));

            live.painted.canvas.display(circuit.with(Map.of("c1", false)));

            assertThat(live.wholes).isZero();
            assertThat(live.pieces).hasSize(1);
        }
    }

    @Test
    void twoPanesOfACircuitPaintTheirOwnPieces() {
        try (SteppedCircuit circuit = wiresFarApart()) {
            LiveScreen first = shown(circuit);
            LiveScreen second = new LiveScreen(circuit.openDocument(), 1);
            show(second, second.painted, circuit.now(), 3);

            SimulationSnapshot next = circuit.with(Map.of("c1", false));
            first.painted.canvas.display(next);
            second.painted.canvas.display(next);

            assertThat(first.pieces).hasSize(1);
            assertThat(second.pieces).isNotEqualTo(first.pieces);
            assertLooksAsPaintedWhole(first);
            assertLooksAsPaintedWhole(second);
        }
    }

    /** A wire that changes under a label dragged far from its part. */
    @Test
    void aLabelFarFromItsPartStaysWhole() {
        Wire live = new Wire(new ElementId("w1"), new GridPoint(4, 1), new GridPoint(60, 1));
        try (SteppedCircuit circuit = SteppedCircuit.of(List.of(part("c1", StandardComponentTypes.SWITCH, 0, 0), live,
                FarTexts.gate("c2", 10, 50, "lejos", Optional.of(new LabelOffset(40, -48)))))) {
            LiveScreen screen = shown(circuit);

            screen.painted.canvas.display(circuit.with(Map.of("c1", false)));

            assertThat(screen.pieces).isNotEmpty();
            assertLooksAsPaintedWhole(screen);
        }
    }

    /** Two fading parts so close that painting one touches the other: only the animation clock keeps them going. */
    @Test
    void twoMatricesThatFadeOneOnTheOtherDoNotRepaintEachOther() {
        try (SteppedCircuit circuit = matricesCloseTogether()) {
            LiveScreen live = shown(circuit);
            live.painted.letTimePass();
            circuit.with(Map.of("c3", false));
            live.painted.canvas.display(circuit.settled());
            live.catchUp();
            live.painted.passTime(30);

            circuit.with(Map.of("c4", false));
            live.painted.canvas.display(circuit.settled());
            assertThat(live.pieces).isNotEmpty();
            assertThat(live.wholes).isZero();
            live.catchUp();

            assertThat(live.painted.renderer.terminalMotions()).as("both fade").hasSize(2);
            assertThat(live.turns).isLessThanOrEqualTo(1);
            live.painted.passTime(33);
            live.animate();
            live.catchUp();
            assertThat(live.turns).as("one tick, one paint and at most one more").isLessThanOrEqualTo(2);
        }
    }

    /** Two matrices with a narrow gap between them, each with its switch, all on. */
    private static SteppedCircuit matricesCloseTogether() {
        Map<String, Object> parameters = Map.of(LedMatrixTypes.AFTERGLOW, true);
        ComponentType matrix = StandardComponentTypes.registry().require(StandardComponentTypes.LED_MATRIX);
        Component first = matrix.newComponent(new ElementId("c1"), new GridPoint(20, 10), Rotation.R0, parameters, "");
        ComponentType shaped = matrix.forComponent(first);
        Component second = matrix.newComponent(new ElementId("c2"),
                new GridPoint(20, 10 + shaped.size().height() + 1), Rotation.R0, parameters, "");
        return SteppedCircuit.of(List.of(first, second, feeding("c3", shaped.pinLocation(first, 0)),
                feeding("c4", shaped.pinLocation(second, 0))));
    }

    private static Component feeding(String id, GridPoint pin) {
        return StandardComponentTypes.registry().require(StandardComponentTypes.SWITCH)
                .newComponentWithPinOn(new ElementId(id), pin, Orientation.UPRIGHT,
                        Map.of(StandardComponentTypes.WIDTH, 8), "");
    }

    /** Up to eight pieces a frame: none of them may walk the whole circuit. */
    @Test
    void aPieceLooksOnlyAtWhatIsNearIt() {
        List<DocumentElement> elements = new ArrayList<>(List.of(part("c0", StandardComponentTypes.SWITCH, 112, 84)));
        for (int index = 1; index <= 400; index++) {
            int x = index % 20 * 12;
            int y = index / 20 * 8;
            elements.add(part("c" + index, StandardComponentTypes.AND, x, y));
            elements.add(new Wire(new ElementId("w" + index), new GridPoint(x + 8, y), new GridPoint(x + 8, y + 4)));
        }
        try (SteppedCircuit circuit = SteppedCircuit.of(elements)) {
            LiveScreen live = shown(circuit);
            assertThat(live.painted.renderer.elementsLookedAt()).isGreaterThan(150);

            live.painted.canvas.display(circuit.with(Map.of("c0", false)));

            assertThat(live.pieces).hasSize(1);
            assertThat(live.painted.renderer.elementsLookedAt()).isLessThan(80);
        }
    }

    /** A paint that breaks halfway leaves pieces of the old snapshot: all is asked for, and everybody hears. */
    @Test
    void aPaintThatFailsHalfwayLeavesTheWholePaneAskedFor() {
        try (SteppedCircuit circuit = wiresFarApart()) {
            LiveScreen live = shown(circuit);
            CircuitCanvas canvas = live.painted.canvas;
            AtomicReference<SimulationSnapshot> heard = new AtomicReference<>();
            canvas.addSnapshotListener(heard::set);
            live.failing = true;
            SimulationSnapshot next = circuit.with(Map.of("c1", false));

            assertThatThrownBy(() -> canvas.display(next)).isInstanceOf(IllegalStateException.class);

            assertThat(live.wholes).isEqualTo(1);
            assertThat(heard.get()).isSameAs(next);
            live.failing = false;
            assertLooksAsPaintedWhole(live);
        }
    }

    /** Taken out of its window (a split made again, a tab that moves) a pane no longer knows what is on the screen. */
    @Test
    void aPaneTakenOutForgetsWhatItPainted() {
        assertAsksForTheWholePane(CircuitCanvas::removeNotify);
    }

    /** A component's tab with the values of one piece of the circuit («Valores de»). */
    @Test
    void aBodySeenInsidePaintedByPiecesLooksAsPaintedWhole() {
        OpenDocument circuit = OpenDocument.createEmpty(StandardComponentTypes.registry());
        circuit.execute(new PutDefinitionsCommand(List.of(ExampleDefinitions.inverter())));
        circuit.execute(new AddElementsCommand(List.of(part("c1", StandardComponentTypes.SWITCH, 0, 0),
                new Component(new ElementId("c5"), SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER),
                        new GridPoint(4, -1), Rotation.R0, Map.of(), ""))));
        OpenDocument body = circuit.openBody(ExampleDefinitions.INVERTER, Optional.of("c5"));
        UiTestSupport.waitUntil(() -> body.latestSnapshot().token() == body.netlistToken());
        LiveScreen live = new LiveScreen(body, 1);
        show(live, live.painted, body.latestSnapshot(), 0.3);
        for (int click = 0; click < 3; click++) {
            var before = body.latestSnapshot().netValues();
            circuit.interact(new ElementId("c1"));
            UiTestSupport.waitUntil(() -> !body.latestSnapshot().netValues().equals(before));

            live.painted.canvas.refreshSnapshot();

            assertThat(live.pieces).isNotEmpty();
            assertLooksAsPaintedWhole(live);
        }
        live.painted.close();
        body.close();
        circuit.close();
    }

    /** The canvas of {@code circuit}, all of it painted. */
    private static LiveScreen shown(SteppedCircuit circuit) {
        LiveScreen live = new LiveScreen(circuit.openDocument(), 1);
        show(live, live.painted, circuit.now(), 1);
        return live;
    }

    private static void assertLooksAsPaintedWhole(LiveScreen live) {
        live.catchUp();
        PaintedCanvas whole = new PaintedCanvas(live.painted.canvas.openDocument());
        whole.canvas.applyViewState(live.painted.canvas.viewState());
        whole.canvas.display(live.painted.canvas.displayedSnapshot());
        whole.paintWhole();
        assertThat(live.painted.differenceWith(whole)).isEmpty();
        whole.close();
    }

    private static List<String> pixelScreenInputs() {
        return StandardComponentTypes.registry().require(StandardComponentTypes.PIXEL_SCREEN)
                .parameterNamed(PixelScreenTypes.INPUT).orElseThrow().choices();
    }

    /** Runs {@code circuit} on both canvases; how many of the steps were painted by pieces. */
    private static int runOnBoth(SteppedCircuit circuit, View view) {
        LiveScreen live = new LiveScreen(circuit.openDocument(), view.deviceScale());
        PaintedCanvas whole = new PaintedCanvas(circuit.openDocument(), view.deviceScale());
        int byPieces = 0;
        show(live, whole, circuit.now(), view.zoom());
        for (int step = 0; step < STEPS; step++) {
            live.painted.passTime(STEP_MILLISECONDS);
            whole.passTime(STEP_MILLISECONDS);
            SimulationSnapshot snapshot = circuit.next();
            whole.canvas.display(snapshot);
            whole.paintWhole();
            live.painted.canvas.display(snapshot);
            byPieces += live.pieces.isEmpty() ? 0 : 1;
            live.animate();
            List<Rectangle> pieces = List.copyOf(live.pieces);
            live.catchUp();
            assertThat(live.painted.differenceWith(whole))
                    .as("step %d at zoom %s with the pieces %s", step, view, pieces).isEmpty();
        }
        live.painted.close();
        whole.close();
        return byPieces;
    }

    /** Shows {@code snapshot} on both (the same canvas twice is fine), painted whole. */
    private static void show(LiveScreen live, PaintedCanvas whole, SimulationSnapshot snapshot, double zoom) {
        for (PaintedCanvas canvas : List.of(live.painted, whole)) {
            canvas.canvas.display(snapshot);
            canvas.show(zoom, 3.3);
            canvas.paintWhole();
        }
        live.pending = null;
        live.wholes = 0;
    }
}
