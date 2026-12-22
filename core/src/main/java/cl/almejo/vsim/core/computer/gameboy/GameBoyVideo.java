package cl.almejo.vsim.core.computer.gameboy;

import java.util.Objects;

import static cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters.LCD_ON;

/**
 * The Game Boy's video (the DMG's PPU) one machine cycle per {@link #step}, as the part calls it at each rising edge
 * of its clock (spec 2026-12-21-video-y-sistema §5, facts in §12; adapted from OSOM's {@code gpu/GPU.java}). A line
 * is 114 cycles: 20 of mode 2, 43 of mode 3 (fixed: no sprite penalties) and 51 of mode 0; a frame is 154 lines, the
 * last ten in mode 1. At the start of mode 3 the line is drawn whole ({@link GameBoyLineRenderer}) and then sent to
 * the screen eight pixels every two cycles. LY, STAT (its interrupt is the rising edge of the OR of its sources), the
 * frame interrupt, the processor's blocked accesses (VRAM in mode 3, OAM in modes 2 and 3 and during the DMA: a read
 * gives FF, a write is lost) and the sprite DMA ({@link GameBoyDma}) are here too. With LCDC bit 7 off it draws
 * nothing, LY is 0, the mode 0, and nothing is blocked.
 *
 * <p>The processor's accesses of a cycle (between two edges) see the state the last {@link #step} left: {@link #read}
 * has no side effect and may be asked as often as A changes; {@link #write} is done at the edge, before that edge's
 * {@link #step}. Not thread-safe: the simulation thread owns it. A new video is reset.
 */
public final class GameBoyVideo {

    /** The {@code cycle} of a screen off, or just turned on: the next step starts line 0. */
    public static final int NOT_STARTED = -1;
    public static final int CYCLES_PER_LINE = 114;
    public static final int VISIBLE_LINES = 144;
    public static final int LINES = 154;
    public static final int OAM_SCAN_CYCLES = 20;
    public static final int DRAWING_CYCLES = 43;
    /** The pixels of one write to the screen, and the writes of a line. */
    public static final int PIXELS_PER_WRITE = 8;
    public static final int WRITES_PER_LINE = GameBoyLinePixels.WIDTH / PIXELS_PER_WRITE;
    public static final int OAM_START = 0xFE00;
    public static final int OAM_SIZE = GameBoySprites.COUNT * GameBoySprites.BYTES_EACH;

    private static final int DRAWING_END = OAM_SCAN_CYCLES + DRAWING_CYCLES;
    private static final int CYCLES_PER_WRITE = 2;
    private static final int VRAM_PAGE = 256;
    private static final int OAM_PAGE = 32;
    private static final int BLOCKED_READ = 0xFF;
    private static final int BYTE_MASK = 0xFF;
    /** STAT bit 7 is not used and reads 1 (assumption: Pan Docs does not say). */
    private static final int STAT_UNUSED = 0x80;
    private static final int STAT_COINCIDENCE = 0x04;

    private final SharedBytes vram = new SharedBytes(GameBoyTiles.VRAM_SIZE, VRAM_PAGE);
    private final SharedBytes oam = new SharedBytes(OAM_SIZE, OAM_PAGE);
    private GameBoyVideoRegisters registers;
    private int line;
    private int cycle;
    private int windowLine;
    private boolean statLine;
    private GameBoyDma dma;
    private GameBoyLinePixels linePixels;

    public GameBoyVideo() {
        reset();
    }

    /** Back to the start: the registers as the BIOS leaves them (screen on), line 0, no DMA, VRAM and OAM at 0. */
    public void reset() {
        registers = GameBoyVideoRegisters.AFTER_BIOS;
        restartTiming();
        dma = GameBoyDma.IDLE;
        linePixels = GameBoyLinePixels.BLANK;
        vram.clear();
        oam.clear();
    }

    private void restartTiming() {
        line = 0;
        cycle = NOT_STARTED;
        windowLine = 0;
        statLine = false;
    }

    /** The mode of a video whose screen is {@code on}, at {@code cycle} of {@code line}. */
    static GameBoyVideoMode modeOf(boolean on, int line, int cycle) {
        if (!on || cycle == NOT_STARTED) {
            return GameBoyVideoMode.HORIZONTAL_BLANK;
        }
        if (line >= VISIBLE_LINES) {
            return GameBoyVideoMode.VERTICAL_BLANK;
        }
        if (cycle < OAM_SCAN_CYCLES) {
            return GameBoyVideoMode.OAM_SCAN;
        }
        return cycle < DRAWING_END ? GameBoyVideoMode.DRAWING : GameBoyVideoMode.HORIZONTAL_BLANK;
    }

    public GameBoyVideoMode mode() {
        return modeOf(registers.has(LCD_ON), line, cycle);
    }

    /** LY: the line the video is on. */
    public int line() {
        return line;
    }

    /** Whether the processor's access to {@code address}, one of the video's, is blocked now. */
    public boolean blocks(int address) {
        requireOwned(address);
        GameBoyVideoMode mode = mode();
        if (isVram(address)) {
            return mode == GameBoyVideoMode.DRAWING;
        }
        return isOam(address) && (mode == GameBoyVideoMode.DRAWING || mode == GameBoyVideoMode.OAM_SCAN
                || dma.isActive());
    }

    /** What the processor reads at {@code address}, one of the video's: FF when it is blocked. No side effect. */
    public int read(int address) {
        if (blocks(address)) {
            return BLOCKED_READ;
        }
        if (isVram(address)) {
            return vram.get(address - GameBoyTiles.VRAM_START);
        }
        if (isOam(address)) {
            return oam.get(address - OAM_START);
        }
        return switch (address) {
            case GameBoyVideoRegisters.LY -> line;
            case GameBoyVideoRegisters.STAT -> STAT_UNUSED | registers.statSelect()
                    | (line == registers.lyc() ? STAT_COINCIDENCE : 0) | mode().number();
            default -> registers.value(address);
        };
    }

    /** The processor writes {@code value} to {@code address}, one of the video's. FF46 starts the DMA. */
    public GameBoyVideoWrite write(int address, int value) {
        if (blocks(address)) {
            return GameBoyVideoWrite.BLOCKED;
        }
        if (isVram(address)) {
            vram.set(address - GameBoyTiles.VRAM_START, value);
        } else if (isOam(address)) {
            oam.set(address - OAM_START, value);
        } else if (address == GameBoyVideoRegisters.LCDC) {
            return writeControl(value);
        } else {
            registers = registers.with(address, value);
            if (address == GameBoyVideoRegisters.DMA) {
                dma = GameBoyDma.requested(value & BYTE_MASK);
            }
        }
        return GameBoyVideoWrite.TAKEN;
    }

    /** LCDC: turning the screen on starts line 0 at the next step; turning it off stops everything at once. */
    private GameBoyVideoWrite writeControl(int value) {
        boolean wasOn = registers.has(LCD_ON);
        GameBoyVideoMode before = mode();
        registers = registers.with(GameBoyVideoRegisters.LCDC, value);
        boolean on = registers.has(LCD_ON);
        if (on == wasOn) {
            return GameBoyVideoWrite.TAKEN;
        }
        restartTiming();
        return !on && before != GameBoyVideoMode.VERTICAL_BLANK ? GameBoyVideoWrite.TURNED_OFF_OUTSIDE_VERTICAL_BLANK
                : GameBoyVideoWrite.TAKEN;
    }

    /**
     * One machine cycle: first the DMA stores the byte of the address it put out in the last cycle ({@code dmaByte},
     * what DI brought; not used when it reads its own VRAM or OAM), then the video moves on one cycle and says what
     * goes on its pins until the next edge.
     */
    public GameBoyVideoOutput step(int dmaByte) {
        if (dma.phase() == GameBoyDma.Phase.COPYING) {
            int address = dma.address();
            oam.set(dma.copied(), isInside(address) ? inside(address) : dmaByte & BYTE_MASK);
            dma = dma.afterCopy();
        } else {
            dma = dma.advanced();
        }
        if (!registers.has(LCD_ON)) {
            return output(GameBoyVideoOutput.NONE, GameBoyVideoOutput.NONE, false, 0);
        }
        int interrupts = advance();
        int write = (cycle - OAM_SCAN_CYCLES) / CYCLES_PER_WRITE;
        boolean writing = line < VISIBLE_LINES && cycle >= OAM_SCAN_CYCLES
                && (cycle - OAM_SCAN_CYCLES) % CYCLES_PER_WRITE == 0 && write < WRITES_PER_LINE;
        if (!writing) {
            return output(GameBoyVideoOutput.NONE, GameBoyVideoOutput.NONE, false, interrupts);
        }
        int column = write * PIXELS_PER_WRITE;
        return output(linePixels.word(column, PIXELS_PER_WRITE), column, line == 0 && write == 0, interrupts);
    }

    /** Moves the line and the cycle on, draws a line at the start of its mode 3; the interrupts this cycle asks for. */
    private int advance() {
        cycle++;
        if (cycle == CYCLES_PER_LINE) {
            cycle = 0;
            line = (line + 1) % LINES;
        }
        int interrupts = 0;
        if (cycle == 0 && line == 0) {
            windowLine = 0;
        }
        if (cycle == 0 && line == VISIBLE_LINES) {
            interrupts |= GameBoyVideoOutput.FRAME_INTERRUPT;
        }
        if (cycle == OAM_SCAN_CYCLES && line < VISIBLE_LINES) {
            GameBoyLineRenderer.Line drawn = GameBoyLineRenderer.render(registers, line, windowLine, vram, oam);
            linePixels = drawn.pixels();
            windowLine += drawn.windowDrawn() ? 1 : 0;
        }
        boolean sources = statSources();
        if (sources && !statLine) {
            interrupts |= GameBoyVideoOutput.LINE_INTERRUPT;
        }
        statLine = sources;
        return interrupts;
    }

    /** The OR of the line interrupt's sources STAT selects: LY = LYC, and modes 2, 1 and 0. */
    private boolean statSources() {
        int select = registers.statSelect();
        GameBoyVideoMode mode = mode();
        return line == registers.lyc() && (select & GameBoyVideoRegisters.STAT_COINCIDENCE_SOURCE) != 0
                || mode == GameBoyVideoMode.OAM_SCAN && (select & GameBoyVideoRegisters.STAT_MODE_2_SOURCE) != 0
                || mode == GameBoyVideoMode.VERTICAL_BLANK && (select & GameBoyVideoRegisters.STAT_MODE_1_SOURCE) != 0
                || mode == GameBoyVideoMode.HORIZONTAL_BLANK
                && (select & GameBoyVideoRegisters.STAT_MODE_0_SOURCE) != 0;
    }

    private GameBoyVideoOutput output(int pixels, int column, boolean frameStart, int interrupts) {
        boolean copying = dma.phase() == GameBoyDma.Phase.COPYING;
        int address = copying ? dma.address() : GameBoyVideoOutput.NONE;
        return new GameBoyVideoOutput(pixels, column, frameStart, interrupts, dma.isActive(), address,
                copying && isInside(address));
    }

    /** Whether the DMA reads {@code address} inside: the video's own VRAM or OAM (spec §5, an assumption). */
    private static boolean isInside(int address) {
        return isVram(address) || isOam(address);
    }

    /** A byte of the video's VRAM or OAM as the DMA reads it: never blocked. */
    private int inside(int address) {
        return isVram(address) ? vram.get(address - GameBoyTiles.VRAM_START) : oam.get(address - OAM_START);
    }

    private static boolean isVram(int address) {
        return address >= GameBoyTiles.VRAM_START && address < GameBoyTiles.VRAM_START + GameBoyTiles.VRAM_SIZE;
    }

    private static boolean isOam(int address) {
        return address >= OAM_START && address < OAM_START + OAM_SIZE;
    }

    private static void requireOwned(int address) {
        if (!GameBoyMap.isVideo(address)) {
            throw new IllegalArgumentException("not a video address: " + Integer.toHexString(address));
        }
    }

    /** Everything the video keeps now, immutable; cheap (the VRAM and the OAM are shared, not copied). */
    public GameBoyVideoState state() {
        return new GameBoyVideoState(registers, line, cycle, windowLine, statLine, dma, linePixels, vram.share(),
                oam.share());
    }

    /** Back to {@code state}, one of this video's. */
    public void restore(GameBoyVideoState state) {
        Objects.requireNonNull(state, "state");
        registers = state.registers();
        line = state.line();
        cycle = state.cycle();
        windowLine = state.windowLine();
        statLine = state.statLine();
        dma = state.dma();
        linePixels = state.linePixels();
        vram.restore(state.vram());
        oam.restore(state.oam());
    }
}
