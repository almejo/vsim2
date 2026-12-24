package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.component.standard.GamePadTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.pixels.PixelImage;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Game Boy con DMG-CPU»: the chip, a cartridge with a program of our own, the 8 KB work RAM, a screen, a gamepad and
 * a reset button. The picture is compared with one made here from the program's tiles.
 */
class GameBoyDmgCpuExampleTest {

    /** The clock of the example: 5 up, 5 down, so one machine cycle every 10 units. */
    private static final long PERIOD = 10;
    private static final long FRAME = 17_556 * PERIOD;
    /** Long enough to clear the memories and to draw a few pictures. */
    private static final long START_UP = 12 * FRAME;
    /** Long enough to cross the screen at two pixels a picture. */
    private static final long CROSSING = 90 * FRAME;

    private static final int SCREEN_WIDTH = 160;
    private static final int SCREEN_HEIGHT = 144;
    private static final int TILE = 8;
    /** Where the face starts, its top left corner on the screen. */
    private static final int START_X = 72;
    private static final int START_Y = 72;

    private static ExampleSimulation started() {
        return new ExampleSimulation(GameBoyDmgCpuExample.console(), Map.of()).runUntil(START_UP);
    }

    private static String id(ExampleSimulation simulation, String label, String typeId) {
        return simulation.component(label, typeId).id().value();
    }

    private static void run(ExampleSimulation simulation, long duration) {
        simulation.engine().advance(duration);
    }

    private static void hold(ExampleSimulation simulation, int... buttons) {
        int held = Arrays.stream(buttons).map(button -> 1 << button).sum();
        simulation.engine().setInput(id(simulation, "Control", StandardComponentTypes.GAME_PAD),
                Value.of(GamePadTypes.WIDTH, held));
    }

    private static void reset(ExampleSimulation simulation, boolean held) {
        simulation.engine().setInput(id(simulation, "Reinicio", StandardComponentTypes.PUSH_BUTTON), Value.of(held));
    }

    private static String screen(ExampleSimulation simulation) {
        PixelImage image = ((PixelScreenState) simulation.engine().snapshot()
                .componentState(id(simulation, "Pantalla", StandardComponentTypes.PIXEL_SCREEN))).image();
        StringBuilder text = new StringBuilder();
        for (int row = 0; row < image.height(); row++) {
            for (int column = 0; column < image.width(); column++) {
                text.append(image.number(column, row));
            }
            text.append('\n');
        }
        return text.toString();
    }

    /** The picture the program draws with the face at {@code (faceX, faceY)}, its mouth open or closed. */
    private static String picture(int faceX, int faceY, boolean open) {
        char[][] pixels = new char[SCREEN_HEIGHT][SCREEN_WIDTH];
        for (char[] row : pixels) {
            Arrays.fill(row, '0');
        }
        for (int column = 0; column < SCREEN_WIDTH; column += TILE) {
            stamp(pixels, GameBoyDmgCpuProgram.WALL, column, 0, false);
            stamp(pixels, GameBoyDmgCpuProgram.WALL, column, SCREEN_HEIGHT - TILE, false);
        }
        for (int row = TILE; row < SCREEN_HEIGHT - TILE; row += TILE) {
            stamp(pixels, GameBoyDmgCpuProgram.WALL, 0, row, false);
            stamp(pixels, GameBoyDmgCpuProgram.WALL, SCREEN_WIDTH - TILE, row, false);
        }
        for (int letter = 0; letter < GameBoyDmgCpuProgram.WORD.size(); letter++) {
            stamp(pixels, GameBoyDmgCpuProgram.WORD.get(letter), (8 + letter) * TILE, 2 * TILE, false);
        }
        String[] mouth = open ? GameBoyDmgCpuProgram.OPEN_MOUTH : GameBoyDmgCpuProgram.SMILE;
        stamp(pixels, GameBoyDmgCpuProgram.FACE_TOP, faceX, faceY, false);
        stamp(pixels, GameBoyDmgCpuProgram.FACE_TOP, faceX + TILE, faceY, true);
        stamp(pixels, mouth, faceX, faceY + TILE, false);
        stamp(pixels, mouth, faceX + TILE, faceY + TILE, true);
        StringBuilder text = new StringBuilder();
        for (char[] row : pixels) {
            text.append(row).append('\n');
        }
        return text.toString();
    }

    /** Puts a tile's pixels, its dots let through, mirrored or not. */
    private static void stamp(char[][] pixels, String[] tile, int left, int top, boolean mirrored) {
        for (int row = 0; row < TILE; row++) {
            for (int column = 0; column < TILE; column++) {
                char colour = tile[row].charAt(mirrored ? TILE - 1 - column : column);
                if (colour != '.') {
                    pixels[top + row][left + column] = colour;
                }
            }
        }
    }

    private static void assertNoProblem(ExampleSimulation simulation) {
        assertThat(simulation.engine().snapshot().failure()).isEmpty();
        assertThat(simulation.engine().snapshot().problems()).isEmpty();
    }

    /** How many different levels the sound took since the last look: 1 is silence. */
    private static long levels(ExampleSimulation simulation, String chip) {
        return Arrays.stream(simulation.engine().takeSound().getOrDefault(chip, new int[0])).distinct().count();
    }

    @Test
    void theExampleIsWiredAndExplainedCleanly() {
        ExampleChecks.assertExample(GameBoyDmgCpuExample.console());
    }

    @Test
    void itHasItsSevenPartsAndOneToCutTheAddressAndNoTunnel() {
        CircuitDocument document = GameBoyDmgCpuExample.console().document();
        assertThat(document.components()).extracting(Component::typeId).containsExactlyInAnyOrder(
                StandardComponentTypes.DMG_CPU, StandardComponentTypes.GAME_BOY_CARTRIDGE, StandardComponentTypes.RAM,
                "bit-extender", StandardComponentTypes.PIXEL_SCREEN, StandardComponentTypes.GAME_PAD,
                StandardComponentTypes.PUSH_BUTTON, StandardComponentTypes.CLOCK);
    }

    private static Bounds box(CircuitBuilder builder, String typeId) {
        Component part = builder.document().components().stream()
                .filter(component -> component.typeId().equals(typeId)).findFirst().orElseThrow();
        return builder.registry().typeOf(part).bounds(part);
    }

    /** As in the console: cartridge, screen and gamepad in one column at the right, the work RAM above the chip. */
    @Test
    void theCartridgeIsAboveTheScreenAndTheWorkRamAboveTheChip() {
        CircuitBuilder builder = GameBoyDmgCpuExample.console();
        Bounds chip = box(builder, StandardComponentTypes.DMG_CPU);
        Bounds cartridge = box(builder, StandardComponentTypes.GAME_BOY_CARTRIDGE);
        Bounds screen = box(builder, StandardComponentTypes.PIXEL_SCREEN);
        Bounds pad = box(builder, StandardComponentTypes.GAME_PAD);
        Bounds ram = box(builder, StandardComponentTypes.RAM);

        assertThat(cartridge.x()).as("cartridge over the screen").isGreaterThanOrEqualTo(screen.x());
        assertThat(cartridge.x() + cartridge.width()).isLessThanOrEqualTo(screen.x() + screen.width());
        assertThat(cartridge.y() + cartridge.height()).isLessThan(screen.y());
        assertThat(screen.x()).as("the screen at the right of the chip").isGreaterThan(chip.x() + chip.width());
        assertThat(pad.y()).as("the gamepad under the screen").isGreaterThan(screen.y() + screen.height());
        assertThat(ram.y() + ram.height()).as("the work RAM above the chip").isLessThan(chip.y());
        assertThat(ram.x()).isLessThan(chip.x() + chip.width());
    }

    @Test
    void theListingIsWhatTheDisassemblerReadsInTheCartridge() {
        GameBoyDmgCpuProgram.assertListingMatches();
    }

    @Test
    void itDrawsTheWallTheWordAndTheFaceInTheMiddle() {
        ExampleSimulation simulation = started();
        assertThat(screen(simulation)).isEqualTo(picture(START_X, START_Y, false));
        assertNoProblem(simulation);
    }

    @Test
    void eachArrowTakesTheFaceToTheWallAndNoFurther() {
        ExampleSimulation simulation = started();
        hold(simulation, GamePadTypes.RIGHT);
        run(simulation, CROSSING);
        assertThat(screen(simulation)).as("right").isEqualTo(picture(136, START_Y, false));
        hold(simulation, GamePadTypes.LEFT);
        run(simulation, CROSSING);
        assertThat(screen(simulation)).as("left").isEqualTo(picture(8, START_Y, false));
        hold(simulation, GamePadTypes.UP);
        run(simulation, CROSSING);
        assertThat(screen(simulation)).as("up").isEqualTo(picture(8, 8, false));
        hold(simulation, GamePadTypes.DOWN);
        run(simulation, CROSSING);
        assertThat(screen(simulation)).as("down").isEqualTo(picture(8, 120, false));
        assertNoProblem(simulation);
    }

    @Test
    void theWorkRamHoldsWhereTheFaceIs() {
        ExampleSimulation simulation = started();
        hold(simulation, GamePadTypes.RIGHT);
        run(simulation, CROSSING);
        MemoryContents contents = simulation.engine()
                .memory(id(simulation, "RAM de trabajo", StandardComponentTypes.RAM)).orElseThrow().liveContents();
        assertThat(contents.word(0)).as("C000, the sprites' x: 136 + 8").isEqualTo(144);
        assertThat(contents.word(1)).as("C001, the sprites' y: 72 + 16").isEqualTo(88);
    }

    @Test
    void holdingAOpensTheMouthAndSoundsANote() {
        ExampleSimulation simulation = started();
        String chip = id(simulation, "", StandardComponentTypes.DMG_CPU);
        simulation.engine().takeSound();
        run(simulation, FRAME);
        assertThat(levels(simulation, chip)).as("no note yet: a flat line").isEqualTo(1);
        hold(simulation, GamePadTypes.A);
        run(simulation, 4 * FRAME);
        assertThat(screen(simulation)).isEqualTo(picture(START_X, START_Y, true));
        assertThat(levels(simulation, chip)).as("a note: the wave goes up and down").isGreaterThan(1);
        hold(simulation);
        run(simulation, 4 * FRAME);
        assertThat(screen(simulation)).isEqualTo(picture(START_X, START_Y, false));
        assertNoProblem(simulation);
    }

    @Test
    void theResetButtonStartsItAllAgain() {
        ExampleSimulation simulation = started();
        hold(simulation, GamePadTypes.RIGHT);
        run(simulation, 30 * FRAME);
        hold(simulation);
        run(simulation, 4 * FRAME);
        assertThat(screen(simulation)).isNotEqualTo(picture(START_X, START_Y, false));
        reset(simulation, true);
        run(simulation, 2 * FRAME);
        assertNoProblem(simulation);
        reset(simulation, false);
        run(simulation, START_UP);
        assertThat(screen(simulation)).isEqualTo(picture(START_X, START_Y, false));
        assertNoProblem(simulation);
    }
}
