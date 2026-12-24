package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.computer.gameboy.GameBoyDma;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.ArrayList;
import java.util.List;

import static cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters.BACKGROUND_MAP_HIGH;
import static cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters.BACKGROUND_ON;
import static cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters.SPRITES_ON;
import static cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters.TALL_SPRITES;
import static cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters.TILES_UNSIGNED;
import static cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters.WINDOW_MAP_HIGH;
import static cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters.WINDOW_ON;

import static cl.almejo.vsim.ui.paint.GameBoyCoreTexts.hex;

/**
 * The rows of the inspector's «Registros» tab (mockup 2026-12-21): FF40–FF4B with their name (the hardware's, the same
 * in every language), the value the processor reads now and what it means in words («línea actual (87)»).
 */
final class GameBoyVideoRegisterTexts {

    /** One register: its address, name and value as shown, and its meaning. */
    record Row(String address, String name, String value, String meaning) {
    }

    /** WX is the window's left edge on screen plus this. */
    private static final int WINDOW_X_OFFSET = 7;
    /** The registers' names, from FF40. */
    private static final List<String> NAMES = List.of("LCDC", "STAT", "SCY", "SCX", "LY", "LYC", "DMA", "BGP", "OBP0",
            "OBP1", "WY", "WX");
    private static final String PREFIX = "gameBoyVideo.registers.";
    private static final String MAP_LOW = "9800";
    private static final String MAP_HIGH = "9C00";
    private static final String TILES_LOW = "8800";
    private static final String TILES_HIGH = "8000";
    private static final String SMALL_SPRITES = "8×8";
    private static final String BIG_SPRITES = "8×16";
    private static final int TONE_MASK = 0b11;
    private static final int PAGE_SHIFT = 8;

    private GameBoyVideoRegisterTexts() {
    }

    /** The twelve rows of {@code state}, in address order. */
    static List<Row> rows(GameBoyVideoState state) {
        List<Row> rows = new ArrayList<>();
        for (int address = GameBoyVideoRegisters.FIRST; address <= GameBoyVideoRegisters.LAST; address++) {
            int value = state.register(address);
            rows.add(new Row(hex(address, 4), NAMES.get(address - GameBoyVideoRegisters.FIRST), hex(value, 2),
                    meaning(state, address, value)));
        }
        return rows;
    }

    private static String meaning(GameBoyVideoState state, int address, int value) {
        return switch (address) {
            case GameBoyVideoRegisters.LCDC -> control(state.registers());
            case GameBoyVideoRegisters.STAT -> status(state);
            case GameBoyVideoRegisters.SCY -> text("scy", value);
            case GameBoyVideoRegisters.SCX -> text("scx", value);
            case GameBoyVideoRegisters.LY -> text("ly", value);
            case GameBoyVideoRegisters.LYC -> text("lyc", value);
            case GameBoyVideoRegisters.DMA -> dma(state.dma());
            case GameBoyVideoRegisters.BGP -> text("backgroundPalette", tone(value, 0), tone(value, 1), tone(value, 2),
                    tone(value, 3));
            case GameBoyVideoRegisters.OBP0, GameBoyVideoRegisters.OBP1 -> text("spritePalette", tone(value, 1),
                    tone(value, 2), tone(value, 3));
            case GameBoyVideoRegisters.WY -> text("wy", value);
            default -> text("wx", value - WINDOW_X_OFFSET);
        };
    }

    /** «pantalla encendida · con fondo (9800) · sin ventana · fichas en 8000 · con sprites de 8×8». */
    private static String control(GameBoyVideoRegisters registers) {
        String screen = Messages.text(registers.has(GameBoyVideoRegisters.LCD_ON) ? "gameBoyVideo.face.screenOn"
                : "gameBoyVideo.face.screenOff");
        String background = registers.has(BACKGROUND_ON)
                ? text("background", registers.has(BACKGROUND_MAP_HIGH) ? MAP_HIGH : MAP_LOW) : text("noBackground");
        String window = registers.has(WINDOW_ON)
                ? text("window", registers.has(WINDOW_MAP_HIGH) ? MAP_HIGH : MAP_LOW) : text("noWindow");
        String sprites = registers.has(SPRITES_ON)
                ? text("sprites", registers.has(TALL_SPRITES) ? BIG_SPRITES : SMALL_SPRITES) : text("noSprites");
        return text("lcdc", screen, background, window, registers.has(TILES_UNSIGNED) ? TILES_HIGH : TILES_LOW,
                sprites);
    }

    /** «modo 0; LY = LYC: no; avisa en: modo 0, LY = LYC». */
    private static String status(GameBoyVideoState state) {
        int select = state.registers().statSelect();
        List<String> sources = new ArrayList<>();
        addIf(sources, select, GameBoyVideoRegisters.STAT_COINCIDENCE_SOURCE, text("coincidence"));
        addIf(sources, select, GameBoyVideoRegisters.STAT_MODE_2_SOURCE, mode(2));
        addIf(sources, select, GameBoyVideoRegisters.STAT_MODE_1_SOURCE, mode(1));
        addIf(sources, select, GameBoyVideoRegisters.STAT_MODE_0_SOURCE, mode(0));
        String coincidence = text(state.line() == state.registers().lyc() ? "yes" : "no");
        int mode = state.mode().number();
        return sources.isEmpty() ? text("statQuiet", mode, coincidence)
                : text("stat", mode, coincidence, String.join(", ", sources));
    }

    private static String mode(int number) {
        return text("mode", number);
    }

    private static void addIf(List<String> sources, int select, int bit, String name) {
        if ((select & bit) != 0) {
            sources.add(name);
        }
    }

    /** «copiando desde C000 (90 de 160)» or «sin copia». */
    private static String dma(GameBoyDma dma) {
        return dma.isActive() ? text("dmaCopying", hex(dma.source() << PAGE_SHIFT, 4), dma.copied(), GameBoyDma.LENGTH)
                : text("dmaIdle");
    }

    private static int tone(int palette, int colour) {
        return palette >> colour * 2 & TONE_MASK;
    }

    private static String text(String key, Object... arguments) {
        return Messages.format(PREFIX + key, arguments);
    }

}
