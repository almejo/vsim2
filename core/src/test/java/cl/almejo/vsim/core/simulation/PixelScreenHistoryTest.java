package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.component.SharingBehaviorState;
import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.pixels.PixelImage;
import cl.almejo.vsim.core.simulation.history.EngineState;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.simulation.history.StepMark;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/** «Volver atrás» and «Play hacia atrás» with a pixel screen: the image of each instant, and what keeping it weighs. */
class PixelScreenHistoryTest {

    private static final long END = 6_000;
    private static final long LIMIT = 256L * 1024 * 1024;
    private static final String SCREEN = "screen";
    /** A write each 20 units: half of a 640 x 480 image (the next one would write the same numbers again). */
    private static final long HALF_DRAWN = 640 * 480 / 8 / 2 * 20 + 100;

    private static FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        ComponentType type = StandardComponentTypes.registry().require(typeId).specializedFor(parameters);
        return new FlatComponent(id, type, parameters);
    }

    private static FlatPinRef pin(FlatComponent component, String name) {
        return new FlatPinRef(component.id(), component.type().pinIndexOf(name).orElseThrow());
    }

    /** A clock moves an 8-bit counter, whose number is eight pixels of the screen. */
    private static SimulationEngine drawing(int width, int height) {
        FlatComponent clock = part("clock", StandardComponentTypes.CLOCK, Map.of("time-up", 10, "time-down", 10));
        FlatComponent counter = part("counter", StandardComponentTypes.COUNTER, Map.of("width", 8));
        FlatComponent screen = part(SCREEN, StandardComponentTypes.PIXEL_SCREEN, Map.of(PixelScreenTypes.WIDTH, width,
                PixelScreenTypes.HEIGHT, height, PixelScreenTypes.PIXELS_PER_WRITE, "8"));
        SimulationEngine engine = new SimulationEngine();
        engine.update(new FlatCircuit(List.of(clock, counter, screen), List.of(
                new FlatNet("edge", List.of(new FlatPinRef("clock", 0), pin(counter, "CLK"), pin(screen, "CLK")), 1,
                        false),
                new FlatNet("number", List.of(pin(counter, "Q"), pin(screen, "D")), 8, false))));
        return engine;
    }

    private static PixelScreenState shown(SimulationSnapshot snapshot) {
        return (PixelScreenState) snapshot.componentState(SCREEN);
    }

    /** What is drawn and where the cursor is: all but the version, which a restore moves forward. */
    private static List<Object> drawn(VisibleState state) {
        PixelScreenState screen = (PixelScreenState) state;
        return List.of(screen.image(), screen.cursorColumn(), screen.cursorRow(), screen.outOfRange());
    }

    /** What a run without history shows after each of its times. */
    private static TreeMap<Long, List<Object>> straightRun() {
        SimulationEngine engine = drawing(32, 16);
        TreeMap<Long, List<Object>> images = new TreeMap<>();
        images.put(engine.now(), drawn(shown(engine.snapshot())));
        while (engine.nextEventTime().orElse(END + 1) <= END) {
            engine.runUntil(engine.nextEventTime().getAsLong());
            images.put(engine.now(), drawn(shown(engine.snapshot())));
        }
        return images;
    }

    @Test
    void aRunWithRewindsShowsTheImagesOfAStraightOne() {
        TreeMap<Long, List<Object>> straight = straightRun();
        assertThat(straight.values().stream().distinct().count()).as("the image really changes").isGreaterThan(200);
        SimulationEngine engine = drawing(32, 16);
        engine.setEventsPerPhoto(40);
        engine.setHistoryEnabled(true, LIMIT);
        for (int round = 0; round < 3; round++) {
            engine.runUntil(END);
            int instants = 0;
            while (instants < 250 * (round + 1) && engine.rewind(RewindKind.EVENT).isPresent()) {
                assertThat(drawn(shown(engine.snapshot()))).as("time %d", engine.now())
                        .isEqualTo(straight.floorEntry(engine.now()).getValue());
                instants++;
            }
            assertThat(instants).isGreaterThan(200);
        }
        engine.runUntil(END);
        assertThat(drawn(shown(engine.snapshot()))).isEqualTo(straight.lastEntry().getValue());
    }

    @Test
    void aStateKeptBeforeARewindIsNeverTakenForOneDrawnAfterIt() {
        SimulationEngine engine = drawing(32, 16);
        engine.setHistoryEnabled(true, LIMIT);
        engine.runUntil(1_000);
        PixelScreenState later = shown(engine.snapshot());
        engine.rewind(RewindKind.EVENT, 20);
        assertThat(shown(engine.snapshot())).isNotEqualTo(later);
        engine.runUntil(1_000);
        assertThat(drawn(shown(engine.snapshot()))).isEqualTo(drawn(later));
    }

    @Test
    void twoPhotosWithOneRowChangedWeighOneRowMoreThanOne() {
        SimulationEngine engine = drawing(640, 480);
        engine.runUntil(HALF_DRAWN);
        SharingBehaviorState older = screenState(engine.saveState());
        engine.runUntil(engine.now() + 20);
        SharingBehaviorState newer = screenState(engine.saveState());

        assertThat(older.estimatedBytes()).as("the half drawn").isGreaterThan(640 * 480 / 8 / 2);
        assertThat(older.estimatedBytesNotSharedWith(older)).isZero();
        assertThat(older.estimatedBytesNotSharedWith(newer))
                .as("a row of 80 bytes and the list of rows").isBetween(480L * Long.BYTES + 80, 8_000L);
    }

    private static SharingBehaviorState screenState(EngineState state) {
        return state.behaviors().stream().filter(SharingBehaviorState.class::isInstance)
                .map(SharingBehaviorState.class::cast).findFirst().orElseThrow();
    }

    @Test
    void aPlaybackPieceCountsTheRowsEachInstantKeepsAndTheNewestImageWhole() {
        SimulationEngine engine = drawing(640, 480);
        engine.runUntil(HALF_DRAWN);
        ShownValues values = new ShownValues(engine);
        PlaybackPiece.Gatherer gatherer = new PlaybackPiece.Gatherer(values);
        EngineHistory.Checkpoint from = new EngineHistory.Checkpoint(new StepMark(new Position(engine.eventsRun(),
                engine.now()), 0, 0), engine.saveState());
        PixelImage first = shown(engine.snapshot()).image();
        int instants = 50;
        for (int instant = 0; instant < instants; instant++) {
            engine.runUntil(engine.now() + 20);
            gatherer.add(from.mark(), OpenWindows.NONE);
        }
        PixelImage last = shown(engine.snapshot()).image();
        long listsOfRows = instants * 480L * Long.BYTES;

        assertThat(gatherer.bytes()).as("each instant's list of rows and the row it wrote, not a whole image")
                .isGreaterThan(listsOfRows)
                .isLessThan(instants * first.estimatedBytes() / 4);
        assertThat(gatherer.build(from).estimatedBytes())
                .isGreaterThanOrEqualTo(gatherer.bytes() + from.estimatedBytes() + last.estimatedBytes());
    }
}
