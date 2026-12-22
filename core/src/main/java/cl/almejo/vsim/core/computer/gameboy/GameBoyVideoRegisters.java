package cl.almejo.vsim.core.computer.gameboy;

import java.util.Arrays;

/**
 * The video's registers FF40–FF4B as the processor wrote them (Pan Docs «LCDC», «STAT», «Scrolling», «Palettes»).
 * Immutable: a write gives a new one. LY (FF44) is not kept here: it is the line the video is on. Of STAT only the
 * bits 6–3 the processor chooses are kept; its other bits come from the video's line and mode.
 */
public final class GameBoyVideoRegisters {

    public static final int LCDC = 0xFF40;
    public static final int STAT = 0xFF41;
    public static final int SCY = 0xFF42;
    public static final int SCX = 0xFF43;
    public static final int LY = 0xFF44;
    public static final int LYC = 0xFF45;
    public static final int DMA = 0xFF46;
    public static final int BGP = 0xFF47;
    public static final int OBP0 = 0xFF48;
    public static final int OBP1 = 0xFF49;
    public static final int WY = 0xFF4A;
    public static final int WX = 0xFF4B;
    /** The first and the last register. */
    public static final int FIRST = LCDC;
    public static final int LAST = WX;

    /** LCDC bit 7: the screen is on. */
    public static final int LCD_ON = 0x80;
    /** LCDC bit 6: the window's map is 9C00 (else 9800). */
    public static final int WINDOW_MAP_HIGH = 0x40;
    /** LCDC bit 5: the window is on. */
    public static final int WINDOW_ON = 0x20;
    /** LCDC bit 4: tiles from 8000, numbered 0–255 (else from 9000, numbered −128–127). */
    public static final int TILES_UNSIGNED = 0x10;
    /** LCDC bit 3: the background's map is 9C00 (else 9800). */
    public static final int BACKGROUND_MAP_HIGH = 0x08;
    /** LCDC bit 2: sprites are 8 × 16 (else 8 × 8). */
    public static final int TALL_SPRITES = 0x04;
    /** LCDC bit 1: sprites are on. */
    public static final int SPRITES_ON = 0x02;
    /** LCDC bit 0 (on a DMG): the background and the window are on; off, both are blank. */
    public static final int BACKGROUND_ON = 0x01;

    /** STAT bits 6–3, the sources of the line interrupt: LY = LYC, mode 2, mode 1, mode 0. */
    public static final int STAT_SELECT_MASK = 0x78;
    public static final int STAT_COINCIDENCE_SOURCE = 0x40;
    public static final int STAT_MODE_2_SOURCE = 0x20;
    public static final int STAT_MODE_1_SOURCE = 0x10;
    public static final int STAT_MODE_0_SOURCE = 0x08;

    /**
     * The registers a Game Boy has when its BIOS ends (Pan Docs «Power Up Sequence»): the screen on with the background
     * from tiles at 8000, BGP FC, the rest 0.
     */
    public static final GameBoyVideoRegisters AFTER_BIOS = afterBios();

    private static final int STAT_UNUSED = 0x80;
    private static final int STAT_COINCIDENCE = 0x04;
    private static final int COUNT = LAST - FIRST + 1;
    private static final int BYTE_MASK = 0xFF;
    private static final int AFTER_BIOS_LCDC = 0x91;
    private static final int AFTER_BIOS_BGP = 0xFC;
    private static final int AFTER_BIOS_DMA = 0xFF;

    private final int[] values;

    private GameBoyVideoRegisters(int[] values) {
        this.values = values;
    }

    private static GameBoyVideoRegisters afterBios() {
        int[] values = new int[COUNT];
        values[LCDC - FIRST] = AFTER_BIOS_LCDC;
        values[DMA - FIRST] = AFTER_BIOS_DMA;
        values[BGP - FIRST] = AFTER_BIOS_BGP;
        return new GameBoyVideoRegisters(values);
    }

    /** Whether {@code address} is one of FF40–FF4B. */
    public static boolean isRegister(int address) {
        return address >= FIRST && address <= LAST;
    }

    /** The value the processor last wrote to {@code address} (of STAT, only bits 6–3; LY is always 0 here). */
    public int value(int address) {
        if (!isRegister(address)) {
            throw new IllegalArgumentException("not a video register: " + Integer.toHexString(address));
        }
        return values[address - FIRST];
    }

    /**
     * What the processor reads at {@code address} with the video on {@code line} in {@code mode}: LY is the line;
     * STAT is its select bits, bit 2 (LY = LYC), the mode in bits 1–0 and bit 7 at 1 (unused: an assumption, Pan Docs
     * does not say); the rest as written.
     */
    public int read(int address, int line, GameBoyVideoMode mode) {
        return switch (address) {
            case LY -> line;
            case STAT -> STAT_UNUSED | statSelect() | (line == lyc() ? STAT_COINCIDENCE : 0) | mode.number();
            default -> value(address);
        };
    }

    /** These registers after the processor writes {@code value} to {@code address}; LY ignores it. */
    GameBoyVideoRegisters with(int address, int value) {
        int kept = switch (address) {
            case LY -> 0;
            case STAT -> value & STAT_SELECT_MASK;
            default -> value & BYTE_MASK;
        };
        if (kept == value(address)) {
            return this;
        }
        int[] changed = values.clone();
        changed[address - FIRST] = kept;
        return new GameBoyVideoRegisters(changed);
    }

    public int lcdc() {
        return values[LCDC - FIRST];
    }

    /** Whether LCDC has {@code bit} (one of the LCDC constants) on. */
    public boolean has(int bit) {
        return (lcdc() & bit) != 0;
    }

    public int statSelect() {
        return values[STAT - FIRST];
    }

    public int scy() {
        return values[SCY - FIRST];
    }

    public int scx() {
        return values[SCX - FIRST];
    }

    public int lyc() {
        return values[LYC - FIRST];
    }

    public int dma() {
        return values[DMA - FIRST];
    }

    public int bgp() {
        return values[BGP - FIRST];
    }

    public int obp0() {
        return values[OBP0 - FIRST];
    }

    public int obp1() {
        return values[OBP1 - FIRST];
    }

    public int wy() {
        return values[WY - FIRST];
    }

    public int wx() {
        return values[WX - FIRST];
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof GameBoyVideoRegisters registers && Arrays.equals(values, registers.values);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(values);
    }
}
