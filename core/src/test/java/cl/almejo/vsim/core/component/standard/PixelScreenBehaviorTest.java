package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.BlockHarness;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.pixels.OutOfRange;
import cl.almejo.vsim.core.pixels.PixelImage;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import static cl.almejo.vsim.core.component.standard.PixelScreenPinout.CLEAR;
import static cl.almejo.vsim.core.component.standard.PixelScreenPinout.CLOCK;
import static cl.almejo.vsim.core.component.standard.PixelScreenPinout.COLUMN;
import static cl.almejo.vsim.core.component.standard.PixelScreenPinout.DATA;
import static cl.almejo.vsim.core.component.standard.PixelScreenPinout.HOME;
import static cl.almejo.vsim.core.component.standard.PixelScreenPinout.ROW;
import static cl.almejo.vsim.core.component.standard.PixelScreenPinout.WRITE_ENABLE;
import static org.assertj.core.api.Assertions.assertThat;

/** How the «Pantalla de píxeles» is written (spec §3.1, §3.4, §3.5): order, cursor, undefined pins, points outside. */
class PixelScreenBehaviorTest {

    private static final int WIDTH = 16;
    private static final int HEIGHT = 8;

    private static Map<String, Object> size(Map<String, Object> extra) {
        Map<String, Object> parameters = new HashMap<>(Map.of(PixelScreenTypes.WIDTH, WIDTH,
                PixelScreenTypes.HEIGHT, HEIGHT));
        parameters.putAll(extra);
        return parameters;
    }

    private static BlockHarness screen(Map<String, Object> extra, int... unconnected) {
        BlockHarness harness = new BlockHarness(StandardComponentTypes.PIXEL_SCREEN, size(extra), unconnected);
        for (int pinIndex : unconnected) {
            if (pinIndex == WRITE_ENABLE) {
                return harness;
            }
        }
        return harness.set(WRITE_ENABLE, 1).settle();
    }

    private static BlockHarness byCoordinates(int width, int height) {
        return screen(Map.of(PixelScreenTypes.INPUT, PixelScreenTypes.COORDINATES, PixelScreenTypes.WIDTH, width,
                PixelScreenTypes.HEIGHT, height, PixelScreenTypes.BITS, "4"));
    }

    private static void pulse(BlockHarness harness) {
        harness.set(CLOCK, 0).settle().set(CLOCK, 1).settle();
    }

    private static void write(BlockHarness harness, long data) {
        harness.set(DATA, data);
        pulse(harness);
    }

    private static void writeAt(BlockHarness harness, int column, int row, long data) {
        harness.set(COLUMN, column).set(ROW, row);
        write(harness, data);
    }

    private static PixelScreenState state(BlockHarness harness) {
        return (PixelScreenState) harness.state();
    }

    private static PixelImage image(BlockHarness harness) {
        return state(harness).image();
    }

    private static void assertCursor(BlockHarness harness, int column, int row) {
        assertThat(state(harness).cursorColumn()).as("cursor column").isEqualTo(column);
        assertThat(state(harness).cursorRow()).as("cursor row").isEqualTo(row);
    }

    /** Every bits × pixels of a write against an image drawn by hand, for one image and a bit of the next one. */
    @Test
    void theLeftmostPixelIsInTheMostSignificantBitsForEveryBitsAndPixels() {
        for (int bits : new int[]{1, 2, 4, 8, 16}) {
            for (int pixels : new int[]{1, 2, 4, 8}) {
                if (bits * pixels <= Value.MAXIMUM_WIDTH) {
                    assertDrawsInOrder(bits, pixels);
                }
            }
        }
    }

    private static void assertDrawsInOrder(int bits, int pixels) {
        Map<String, Object> parameters = size(Map.of(PixelScreenTypes.BITS, String.valueOf(bits),
                PixelScreenTypes.PIXELS_PER_WRITE, String.valueOf(pixels)));
        BehaviorDriver driver = new BehaviorDriver(StandardComponentTypes.registry()
                .require(StandardComponentTypes.PIXEL_SCREEN), parameters).defineInputs();
        driver.set(WRITE_ENABLE, 1);
        Random random = new Random(31L * bits + pixels);
        int[] expected = new int[WIDTH * HEIGHT];
        int writes = WIDTH * HEIGHT / pixels + 3;
        for (int write = 0; write < writes; write++) {
            long data = 0;
            for (int pixel = 0; pixel < pixels; pixel++) {
                int number = random.nextInt(1 << bits);
                data = data << bits | number;
                expected[(write * pixels + pixel) % expected.length] = number;
            }
            driver.set(DATA, data).set(CLOCK, 1).set(CLOCK, 0);
        }
        PixelScreenState shown = (PixelScreenState) driver.behavior().visibleState();
        for (int point = 0; point < expected.length; point++) {
            assertThat(shown.image().number(point % WIDTH, point / WIDTH))
                    .as("%d bits, %d pixels, point %d", bits, pixels, point).isEqualTo(expected[point]);
        }
        assertThat(shown.cursorRow() * WIDTH + shown.cursorColumn()).isEqualTo(3 * pixels);
    }

    @Test
    void theCursorGoesToTheNextRowAndFromTheEndBackToTheCorner() {
        BlockHarness harness = screen(Map.of(PixelScreenTypes.PIXELS_PER_WRITE, "8"));
        assertCursor(harness, 0, 0);
        write(harness, 0xFF);
        assertCursor(harness, 8, 0);
        write(harness, 0xFF);
        assertCursor(harness, 0, 1);
        for (int count = 2; count < WIDTH * HEIGHT / 8; count++) {
            write(harness, 0xFF);
        }
        assertCursor(harness, 0, 0);
        assertThat(image(harness).number(15, 7)).as("what was drawn stays").isEqualTo(1);
    }

    @Test
    void itWritesOnTheChosenEdgeOnly() {
        BlockHarness falling = screen(Map.of(StandardParameters.EDGE.name(), StandardParameters.FALLING));
        falling.set(DATA, 1).set(CLOCK, 1).settle();
        assertCursor(falling, 0, 0);
        falling.set(CLOCK, 0).settle();
        assertCursor(falling, 1, 0);
    }

    @Test
    void iniTakesTheCursorToTheCornerAndTheWriteLandsThere() {
        BlockHarness harness = screen(Map.of());
        write(harness, 0);
        write(harness, 0);

        harness.set(HOME, 1);
        write(harness, 1);

        assertThat(image(harness).number(0, 0)).isEqualTo(1);
        assertThat(image(harness).number(2, 0)).isZero();
        assertCursor(harness, 1, 0);
    }

    @Test
    void iniWithoutWritingOnlyMovesTheCursor() {
        BlockHarness harness = screen(Map.of());
        write(harness, 1);
        write(harness, 1);

        harness.set(HOME, 1).set(WRITE_ENABLE, 0);
        write(harness, 0);

        assertCursor(harness, 0, 0);
        assertThat(image(harness).number(0, 0)).isEqualTo(1);
    }

    @Test
    void iniOutsideTheEdgeDoesNothing() {
        BlockHarness harness = screen(Map.of());
        write(harness, 1);
        harness.set(HOME, 1).settle().set(HOME, 0).settle();
        assertCursor(harness, 1, 0);
    }

    @Test
    void unconnectedTheWriteEnableIsOneAndIniAndClearAreZero() {
        BlockHarness harness = screen(Map.of(), WRITE_ENABLE, CLEAR, HOME);
        write(harness, 1);
        write(harness, 1);
        assertCursor(harness, 2, 0);
        assertThat(image(harness).number(1, 0)).isEqualTo(1);
    }

    @Test
    void iniWithAnUnconnectedWriteEnableWrites() {
        BlockHarness harness = screen(Map.of(), WRITE_ENABLE);
        write(harness, 0);
        harness.set(HOME, 1);
        write(harness, 1);
        assertThat(image(harness).number(0, 0)).isEqualTo(1);
        assertCursor(harness, 1, 0);
    }

    @Test
    void aConflictOnAControlPinDoesNothing() {
        for (int pinIndex : new int[]{WRITE_ENABLE, HOME, CLEAR}) {
            BlockHarness harness = screen(Map.of());
            write(harness, 1);
            harness.set(CLOCK, 0).settle().conflict(pinIndex).settle();
            write(harness, 1);
            assertCursor(harness, 1, 0);
            assertThat(image(harness).number(0, 0)).as("pin %d", pinIndex).isEqualTo(1);
            assertThat(image(harness).number(1, 0)).as("pin %d", pinIndex).isZero();
        }
    }

    @Test
    void anUndefinedClockIsNeverAnEdge() {
        BlockHarness harness = screen(Map.of());
        harness.set(DATA, 1).set(CLOCK, 0).settle();
        harness.release(CLOCK).settle().set(CLOCK, 1).settle();
        assertCursor(harness, 0, 0);
        harness.set(CLOCK, 0).settle().conflict(CLOCK).settle();
        assertCursor(harness, 0, 0);
    }

    @Test
    void clearInTheMiddleOfAnImageStartsOverAtOnce() {
        BlockHarness harness = screen(Map.of());
        for (int count = 0; count < WIDTH + 3; count++) {
            write(harness, 1);
        }
        PixelImage drawn = image(harness);

        harness.set(CLEAR, 1).settle();

        assertCursor(harness, 0, 0);
        assertThat(image(harness).number(0, 0)).isZero();
        assertThat(drawn.number(0, 0)).as("the published image stays as it was").isEqualTo(1);
        write(harness, 1);
        assertThat(image(harness).number(0, 0)).as("CLR wins over the clock").isZero();
    }

    @Test
    void onlyThePixelsWithAnUndefinedBitAreUnknownUntilTheyAreWrittenAgain() {
        BlockHarness harness = screen(Map.of(PixelScreenTypes.BITS, "2", PixelScreenTypes.PIXELS_PER_WRITE, "4"));
        harness.set(DATA, new Value(8, 0b11_00_01_10, 0b00_01_00_00, false));
        pulse(harness);

        assertThat(image(harness).unknown(0, 0)).isFalse();
        assertThat(image(harness).unknown(1, 0)).isTrue();
        assertThat(image(harness).unknown(2, 0)).isFalse();
        assertThat(image(harness).number(0, 0)).isEqualTo(3);
        assertThat(image(harness).number(3, 0)).isEqualTo(2);
        harness.set(HOME, 1);
        write(harness, 0);
        assertThat(image(harness).unknown(1, 0)).isFalse();
    }

    @Test
    void aConflictOnDataLeavesEveryPixelOfTheWriteUnknown() {
        BlockHarness harness = screen(Map.of(PixelScreenTypes.PIXELS_PER_WRITE, "8"));
        harness.conflict(DATA);
        pulse(harness);
        for (int x = 0; x < 8; x++) {
            assertThat(image(harness).unknown(x, 0)).isTrue();
        }
        assertThat(image(harness).unknown(8, 0)).isFalse();
    }

    @Test
    void byCoordinatesItWritesOnePointAndTheCursorIsWhereTheNextOneLands() {
        BlockHarness harness = byCoordinates(20, 10);
        writeAt(harness, 19, 9, 5);
        writeAt(harness, 0, 3, 6);

        assertThat(image(harness).number(19, 9)).isEqualTo(5);
        assertThat(image(harness).number(0, 3)).isEqualTo(6);
        harness.set(COLUMN, 7).settle();
        assertCursor(harness, 7, 3);
    }

    @Test
    void aPointOutsideDrawsNothingAndIsCountedUntilTheScreenIsCleared() {
        BlockHarness harness = byCoordinates(20, 10);
        writeAt(harness, 25, 3, 5);
        writeAt(harness, 4, 12, 5);

        assertThat(state(harness).outOfRange()).isEqualTo(new OutOfRange(2, 4, 12));
        assertCursor(harness, -1, -1);
        assertThat(image(harness).number(4, 3)).isZero();
        writeAt(harness, 4, 3, 5);
        assertThat(state(harness).outOfRange().count()).as("a good one keeps the mark").isEqualTo(2);

        harness.set(CLEAR, 1).settle();
        assertThat(state(harness).outOfRange()).isEqualTo(OutOfRange.NONE);
    }

    @Test
    void aPointWithAnUndefinedCoordinateIsCountedToo() {
        BlockHarness harness = byCoordinates(20, 10);
        harness.release(COLUMN).set(ROW, 4);
        write(harness, 5);
        assertThat(state(harness).outOfRange()).isEqualTo(new OutOfRange(1, OutOfRange.UNKNOWN, 4));
        harness.set(COLUMN, 2).conflict(ROW);
        write(harness, 5);
        assertThat(state(harness).outOfRange()).isEqualTo(new OutOfRange(2, 2, OutOfRange.UNKNOWN));
    }

    @Test
    void restartingLeavesItAtColourZero() {
        BlockHarness harness = screen(Map.of());
        write(harness, 1);
        harness.restart().settle();
        assertThat(image(harness).number(0, 0)).isZero();
        assertCursor(harness, 0, 0);
    }

    @Test
    void theLookAndTheScaleKeepTheImage() {
        for (Map<String, Object> change : java.util.List.<Map<String, Object>>of(Map.of(PixelScreenTypes.SCALE, "8"),
                Map.of(PixelScreenTypes.PALETTE, PixelScreenTypes.PALETTE_GREENS),
                Map.of(PixelScreenTypes.SHOW_CURSOR, true))) {
            BlockHarness harness = screen(Map.of());
            write(harness, 1);
            harness.reconfigure(size(change)).settle();
            assertThat(image(harness).number(0, 0)).as("%s", change).isEqualTo(1);
            assertCursor(harness, 1, 0);
        }
    }

    @Test
    void morePixelsPerWriteKeepTheImageWithTheCursorAtTheStartOfItsWrite() {
        BlockHarness harness = screen(Map.of());
        for (int count = 0; count < 5; count++) {
            write(harness, 1);
        }
        harness.reconfigure(size(Map.of(PixelScreenTypes.PIXELS_PER_WRITE, "4"))).settle();
        assertThat(image(harness).number(4, 0)).isEqualTo(1);
        assertCursor(harness, 4, 0);
    }

    @Test
    void theSizeTheBitsAndTheModeStartOver() {
        for (Map<String, Object> change : java.util.List.<Map<String, Object>>of(Map.of(PixelScreenTypes.WIDTH, 24),
                Map.of(PixelScreenTypes.HEIGHT, 9), Map.of(PixelScreenTypes.BITS, "2"),
                Map.of(PixelScreenTypes.INPUT, PixelScreenTypes.COORDINATES))) {
            BlockHarness harness = screen(Map.of());
            write(harness, 1);
            harness.reconfigure(size(change)).settle();
            assertThat(image(harness).number(0, 0)).as("%s", change).isZero();
        }
    }

    @Test
    void aSnapshotWithNothingNewIsTheSameOne() {
        BlockHarness harness = screen(Map.of());
        write(harness, 1);
        PixelScreenState first = state(harness);
        harness.set(DATA, 0).settle();
        assertThat(state(harness)).isSameAs(first);
        write(harness, 1);
        assertThat(state(harness)).isNotEqualTo(first);
        assertThat(state(harness).image().rowIdentity(5)).isSameAs(first.image().rowIdentity(5));
    }

    @Test
    void everyWriteIsCountedOnesOutsideTheImageToo() {
        BlockHarness inOrder = screen(Map.of());
        assertThat(state(inOrder).writes()).isZero();
        write(inOrder, 1);
        write(inOrder, 0);
        inOrder.set(WRITE_ENABLE, 0).settle();
        write(inOrder, 1);
        assertThat(state(inOrder).writes()).as("WE = 0 writes nothing").isEqualTo(2);

        BlockHarness points = byCoordinates(20, 10);
        writeAt(points, 25, 3, 5);
        writeAt(points, 4, 3, 5);
        assertThat(state(points).writes()).isEqualTo(2);
    }

    @Test
    void theCountGoesBackToZeroWithClearAndWithARestartAndSurvivesALookChange() {
        BlockHarness harness = screen(Map.of());
        write(harness, 1);
        write(harness, 1);
        harness.reconfigure(size(Map.of(PixelScreenTypes.SCALE, "8"))).settle();
        assertThat(state(harness).writes()).as("the look keeps the image and its writes").isEqualTo(2);

        harness.set(CLEAR, 1).settle();
        assertThat(state(harness).writes()).as("CLR leaves a blank image").isZero();
        harness.set(CLEAR, 0).settle();
        write(harness, 1);
        harness.restart().settle();
        assertThat(state(harness).writes()).isZero();
    }

    @Test
    void theCountIsSavedAndRestoredWithTheHistory() {
        Map<String, Object> parameters = size(Map.of());
        BehaviorDriver driver = new BehaviorDriver(StandardComponentTypes.registry()
                .require(StandardComponentTypes.PIXEL_SCREEN), parameters).defineInputs();
        driver.set(WRITE_ENABLE, 1);
        driver.set(DATA, 1).set(CLOCK, 1).set(CLOCK, 0);
        BehaviorState photo = driver.behavior().saveState();
        driver.set(DATA, 1).set(CLOCK, 1).set(CLOCK, 0).set(CLOCK, 1).set(CLOCK, 0);
        assertThat(((PixelScreenState) driver.behavior().visibleState()).writes()).isEqualTo(3);

        driver.behavior().restoreState(photo);

        assertThat(((PixelScreenState) driver.behavior().visibleState()).writes()).isEqualTo(1);
    }
}
