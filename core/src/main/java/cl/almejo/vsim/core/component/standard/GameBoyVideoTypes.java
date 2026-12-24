package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinDirection;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;

import java.util.List;

/**
 * The «Video Game Boy» part (spec 2026-12-21-video-y-sistema §5): the Game Boy's video with its VRAM, its OAM and the
 * sprite DMA, one machine cycle per rising edge of {@code CLK} (see {@link GameBoyVideoBehavior}). It lives in
 * «Computadoras ▸ Game Boy» and has no parameters. The bus pins are on the left (A and RD are inputs, and outputs
 * only while the DMA copies), the screen's pins (D, WE, INI: the names of the «Pantalla de píxeles») and INT on the
 * right, CLK and RST below.
 */
public final class GameBoyVideoTypes {

    public static final String PIN_A = "A";
    public static final String PIN_DI = "DI";
    public static final String PIN_DO = "DO";
    public static final String PIN_RD = "RD";
    public static final String PIN_WR = "WR";
    public static final String PIN_DMA = "DMA";
    public static final String PIN_D = "D";
    public static final String PIN_WE = "WE";
    public static final String PIN_INI = "INI";
    public static final String PIN_INT = "INT";
    public static final String PIN_CLK = "CLK";
    public static final String PIN_RST = "RST";

    /** The part's size in grid units. */
    public static final int WIDTH = 36;
    public static final int HEIGHT = 32;
    /** The row over D where the face writes «pantalla», the group of the screen's pins. */
    public static final int SCREEN_GROUP_ROW = 4;

    private static final int ADDRESS_WIDTH = 16;
    private static final int DATA_WIDTH = 8;
    /** Eight pixels of two bits. */
    private static final int PIXELS_WIDTH = 16;
    private static final int INTERRUPT_WIDTH = 2;
    private static final GridSize SIZE = new GridSize(WIDTH, HEIGHT);
    /** In the order of {@link GameBoyVideoBehavior}'s pin indexes. */
    private static final List<PinSpec> PINS = List.of(
            new PinSpec(PIN_A, new GridPoint(0, 5), PinDirection.BIDIRECTIONAL, ADDRESS_WIDTH),
            PinSpec.output(PIN_DI, 0, 9, DATA_WIDTH),
            PinSpec.input(PIN_DO, 0, 13, DATA_WIDTH),
            new PinSpec(PIN_RD, new GridPoint(0, 17), PinDirection.BIDIRECTIONAL, 1),
            PinSpec.input(PIN_WR, 0, 20),
            PinSpec.output(PIN_DMA, 0, 26),
            PinSpec.output(PIN_D, WIDTH, SCREEN_GROUP_ROW + 2, PIXELS_WIDTH),
            PinSpec.output(PIN_WE, WIDTH, SCREEN_GROUP_ROW + 5),
            PinSpec.output(PIN_INI, WIDTH, SCREEN_GROUP_ROW + 8),
            PinSpec.output(PIN_INT, WIDTH, 22, INTERRUPT_WIDTH),
            PinSpec.input(PIN_CLK, 14, HEIGHT),
            PinSpec.input(PIN_RST, 20, HEIGHT));

    private GameBoyVideoTypes() {
    }

    static void register(ComponentTypeRegistry registry) {
        registry.register(new ComponentType(StandardComponentTypes.GAME_BOY_VIDEO, ComponentCategory.COMPUTERS, SIZE,
                PINS, List.of(), parameters -> new GameBoyVideoBehavior())
                .inSubcategory(ComponentSubcategory.GAME_BOY));
    }
}
