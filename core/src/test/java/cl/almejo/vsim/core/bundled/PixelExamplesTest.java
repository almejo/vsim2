package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.component.standard.GamePadTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.pixels.PixelImage;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/** The two pixel screen examples: wired and explained cleanly, and what each one draws, without a window. */
class PixelExamplesTest {

    private static final int SIDE = 32;
    private static final int WRITES = SIDE * SIDE / 8;
    /** The drawing's clock: low 20, high 20, so a rising edge at 20 and then every 40 units. */
    private static final long DRAWING_HALF = 20;
    /** The point's clock: low 30, high 30; the registers load on the falling edges, at 60, 120…; the screen writes on
     * the rising ones, at 30, 90… */
    private static final long POINT_HALF = 30;
    private static final long POINT_PERIOD = 2 * POINT_HALF;
    private static final int RIGHT = 1;
    private static final int LEFT = 2;
    private static final int UP = 4;
    private static final int DOWN = 8;
    private static final int START = 128;

    private static PixelImage image(ExampleSimulation simulation) {
        Component screen = simulation.component("Pantalla", StandardComponentTypes.PIXEL_SCREEN);
        return ((PixelScreenState) simulation.engine().snapshot().componentState(screen.id().value())).image();
    }

    private static String rows(PixelImage image) {
        StringBuilder text = new StringBuilder();
        for (int row = 0; row < image.height(); row++) {
            for (int column = 0; column < image.width(); column++) {
                text.append(image.number(column, row) == 1 ? '#' : '.');
            }
            text.append('\n');
        }
        return text.toString();
    }

    private static String picture(int fromRow, int toRow) {
        StringBuilder text = new StringBuilder();
        for (int row = fromRow; row < toRow; row++) {
            text.append(PixelExamples.PICTURE[row]).append('\n');
        }
        return text.toString();
    }

    private static String blank(int rowCount) {
        return (".".repeat(SIDE) + "\n").repeat(rowCount);
    }

    /** The lit pixels as "column,row", in order. */
    private static Set<String> lit(ExampleSimulation simulation) {
        PixelImage image = image(simulation);
        Set<String> lit = new TreeSet<>();
        for (int row = 0; row < image.height(); row++) {
            for (int column = 0; column < image.width(); column++) {
                if (image.number(column, row) == 1) {
                    lit.add(column + "," + row);
                }
            }
        }
        return lit;
    }

    private static void hold(ExampleSimulation simulation, int buttons) {
        Component pad = simulation.component("Control", StandardComponentTypes.GAME_PAD);
        simulation.engine().setInput(pad.id().value(), Value.of(GamePadTypes.WIDTH, buttons));
    }

    private static ExampleSimulation point() {
        return new ExampleSimulation(PixelExamples.movingPoint(), Map.of());
    }

    /** Runs to just after the screen's {@code count}-th write of the point's example (the first is number 1). */
    private static void afterWrite(ExampleSimulation simulation, int count) {
        simulation.runUntil(POINT_HALF + POINT_PERIOD * (count - 1) + 1);
    }

    @Test
    void bothExamplesAreWiredAndExplainedCleanly() {
        ExampleChecks.assertExample(PixelExamples.drawing());
        ExampleChecks.assertExample(PixelExamples.movingPoint());
    }

    @Test
    void theRomHoldsTheDrawingAsFourBytesForEachRowOfEightPixelsEach() {
        assertThat(PixelExamples.PICTURE).hasSize(SIDE).allSatisfy(row -> assertThat(row).hasSize(SIDE));
        assertThat(PixelExamples.pictureContents().word(0)).as("row 0, first byte").isZero();
        String firstByte = PixelExamples.PICTURE[15].substring(0, 8).replace('#', '1').replace('.', '0');
        assertThat(PixelExamples.pictureContents().word(4 * 15)).as("row 15, first byte")
                .isEqualTo(Long.parseLong(firstByte, 2)).isEqualTo(0xE0L);
    }

    @Test
    void theDrawingGrowsRowByRowAndEndsAsThePicture() {
        ExampleSimulation simulation = new ExampleSimulation(PixelExamples.drawing(), Map.of());
        simulation.runUntil(DRAWING_HALF - 1);
        assertThat(rows(image(simulation))).as("nothing before the first write").isEqualTo(blank(SIDE));
        simulation.runUntil(DRAWING_HALF + 2 * DRAWING_HALF * 7 + 1);
        assertThat(rows(image(simulation))).as("eight writes: two rows").isEqualTo(picture(0, 2) + blank(SIDE - 2));
        simulation.runUntil(DRAWING_HALF + 2 * DRAWING_HALF * (WRITES - 1) + 1);
        assertThat(rows(image(simulation))).isEqualTo(picture(0, SIDE));
    }

    @Test
    void theWholePictureIsDrawnInFewerThanSixSecondsAtTheDefaultSpeed() {
        assertThat(DRAWING_HALF + 2 * DRAWING_HALF * (WRITES - 1)).as("simulated milliseconds, at ×1")
                .isLessThan(6000);
    }

    @Test
    void thePictureStaysRightAfterTheCounterWrapsAround() {
        ExampleSimulation simulation = new ExampleSimulation(PixelExamples.drawing(), Map.of());
        for (int pass = 1; pass <= 3; pass++) {
            simulation.runUntil(DRAWING_HALF + 2 * DRAWING_HALF * (WRITES * pass - 1) + 1);
            assertThat(rows(image(simulation))).as("end of pass %d", pass).isEqualTo(picture(0, SIDE));
            simulation.runUntil(DRAWING_HALF + 2 * DRAWING_HALF * (WRITES * pass + 10) + 1);
            assertThat(rows(image(simulation))).as("drawing it again, pass %d", pass + 1).isEqualTo(picture(0, SIDE));
        }
    }

    @Test
    void thePointStartsAloneInTheTopLeftCorner() {
        ExampleSimulation simulation = point();
        simulation.runUntil(POINT_HALF - 1);
        assertThat(lit(simulation)).isEmpty();
        afterWrite(simulation, 1);
        assertThat(lit(simulation)).containsExactly("0,0");
        afterWrite(simulation, 6);
        assertThat(lit(simulation)).as("it does not move by itself").containsExactly("0,0");
    }

    @Test
    void holdingRightMovesItOnePixelEachClockAndLeavesATrail() {
        ExampleSimulation simulation = point();
        hold(simulation, RIGHT);
        afterWrite(simulation, 6);
        assertThat(lit(simulation)).containsExactly("0,0", "1,0", "2,0", "3,0", "4,0", "5,0");
        hold(simulation, 0);
        afterWrite(simulation, 12);
        assertThat(lit(simulation)).as("let go: it stays where it is").hasSize(6).contains("5,0");
    }

    @Test
    void downAndUpMoveItInTheRowsAndTheTopEdgeLeadsToTheBottomOne() {
        ExampleSimulation simulation = point();
        hold(simulation, DOWN);
        afterWrite(simulation, 4);
        assertThat(lit(simulation)).containsExactly("0,0", "0,1", "0,2", "0,3");
        hold(simulation, UP);
        afterWrite(simulation, 9);
        assertThat(lit(simulation)).as("back up to the top row and over it to the last two rows")
                .containsExactly("0,0", "0,1", "0,2", "0,3", "0,30", "0,31");
    }

    @Test
    void goingLeftFromTheCornerComesOutOnTheRightEdge() {
        ExampleSimulation simulation = point();
        hold(simulation, LEFT);
        afterWrite(simulation, 3);
        assertThat(lit(simulation)).containsExactly("0,0", "30,0", "31,0");
    }

    @Test
    void oppositeArrowsTogetherLeaveItStill() {
        ExampleSimulation simulation = point();
        hold(simulation, RIGHT | LEFT | UP | DOWN);
        afterWrite(simulation, 5);
        assertThat(lit(simulation)).containsExactly("0,0");
    }

    @Test
    void startEmptiesTheScreenAndOnlyThePointComesBack() {
        ExampleSimulation simulation = point();
        hold(simulation, DOWN);
        afterWrite(simulation, 4);
        hold(simulation, START);
        simulation.runUntil(simulation.engine().now() + 1);
        assertThat(lit(simulation)).as("emptied at once").isEmpty();
        hold(simulation, 0);
        afterWrite(simulation, 9);
        assertThat(lit(simulation)).as("the point writes itself again where it is").containsExactly("0,3");
    }
}
