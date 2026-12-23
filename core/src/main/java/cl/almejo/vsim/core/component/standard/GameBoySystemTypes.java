package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.geometry.GridSize;

import java.util.ArrayList;
import java.util.List;

/**
 * The «Sistema Game Boy» part: the divider and timer, the interrupt flags, the joypad and the BIOS switch of the
 * Game Boy's chip, on the same bus as the core (see {@link GameBoySystemBehavior}). It lives in «Computadoras ▸ Game
 * Boy». The bus is on the left edge, the interrupts and the rest on the right, the clock and reset at the bottom.
 */
public final class GameBoySystemTypes {

    public static final String PIN_CLK = "CLK";
    public static final String PIN_RST = "RST";
    public static final String PIN_A = "A";
    public static final String PIN_DO = "DO";
    public static final String PIN_RD = "RD";
    public static final String PIN_WR = "WR";
    public static final String PIN_DI = "DI";
    public static final String PIN_IRQ = "IRQ";
    public static final String PIN_IACK = "IACK";
    public static final String PIN_INT = "INT";
    public static final String PIN_BOT = "BOT";
    public static final String PIN_DIV = "DIV";
    public static final String PIN_BIOS = "BIOS";
    public static final String PIN_BOOT = "BOOT";

    /** The size of the part, in grid units. */
    public static final int WIDTH = 36;
    public static final int HEIGHT = 34;

    private static final int ADDRESS_WIDTH = 16;
    private static final int DATA_WIDTH = 8;
    /** The five interrupt flags, and the two the video requests. */
    private static final int FLAGS_WIDTH = 5;
    private static final int VIDEO_REQUESTS_WIDTH = 2;
    private static final int GAMEPAD_WIDTH = 8;
    private static final int FIRST_ROW = 4;
    private static final int ROW_STEP = 4;
    private static final int CLOCK_COLUMN = 12;
    private static final int RESET_COLUMN = 24;

    private GameBoySystemTypes() {
    }

    static void register(ComponentTypeRegistry registry) {
        registry.register(new ComponentType(StandardComponentTypes.GAME_BOY_SYSTEM, ComponentCategory.COMPUTERS,
                new GridSize(WIDTH, HEIGHT), pins(), List.of(), parameters -> new GameBoySystemBehavior())
                .inSubcategory(ComponentSubcategory.GAME_BOY));
    }

    /** The pins, in the order {@link GameBoySystemBehavior} numbers them (CLK first, BOOT last). */
    private static List<PinSpec> pins() {
        List<PinSpec> pins = new ArrayList<>(busPins(HEIGHT, CLOCK_COLUMN, RESET_COLUMN));
        pins.addAll(List.of(
                PinSpec.output(PIN_IRQ, WIDTH, row(0), FLAGS_WIDTH),
                PinSpec.input(PIN_IACK, WIDTH, row(1), FLAGS_WIDTH),
                PinSpec.input(PIN_INT, WIDTH, row(2), VIDEO_REQUESTS_WIDTH),
                PinSpec.input(PIN_BOT, WIDTH, row(3), GAMEPAD_WIDTH),
                PinSpec.output(PIN_DIV, WIDTH, row(4)),
                PinSpec.output(PIN_BIOS, WIDTH, row(5)),
                PinSpec.input(PIN_BOOT, WIDTH, row(6))));
        return pins;
    }

    /**
     * The pins every part on the core's bus starts with, in this order: CLK and RST at the bottom edge (in the columns
     * given), then on the left edge A, DO (the core's DO), RD, WR and DI (to the core's DI).
     */
    static List<PinSpec> busPins(int height, int clockColumn, int resetColumn) {
        return List.of(
                PinSpec.input(PIN_CLK, clockColumn, height),
                PinSpec.input(PIN_RST, resetColumn, height),
                PinSpec.input(PIN_A, 0, row(0), ADDRESS_WIDTH),
                PinSpec.input(PIN_DO, 0, row(1), DATA_WIDTH),
                PinSpec.input(PIN_RD, 0, row(2)),
                PinSpec.input(PIN_WR, 0, row(3)),
                PinSpec.output(PIN_DI, 0, row(4), DATA_WIDTH));
    }

    private static int row(int index) {
        return FIRST_ROW + index * ROW_STEP;
    }
}
