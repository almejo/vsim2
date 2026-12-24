package cl.almejo.vsim.core.computer.gameboy;

import java.util.ArrayList;
import java.util.List;

/**
 * A {@link GameBoyVideo} driven by hand, as the part drives it: VRAM, OAM and registers written with the screen off (so
 * nothing is blocked), then one {@link #cycle} per machine cycle, the pixel writes put in a 160 × 144 image the way a
 * «Pantalla de píxeles» puts them (INI back to the corner, 8 pixels of 2 bits per write, the first one in the top
 * bits).
 */
final class VideoBench {

    static final int WIDTH = 160;
    static final int HEIGHT = 144;
    static final int CYCLES_PER_LINE = 114;
    static final int LINES = 154;
    static final int CYCLES_PER_FRAME = CYCLES_PER_LINE * LINES;
    static final int LCDC = 0xFF40;
    static final int STAT = 0xFF41;
    static final int SCY = 0xFF42;
    static final int SCX = 0xFF43;
    static final int LY = 0xFF44;
    static final int LYC = 0xFF45;
    static final int DMA = 0xFF46;
    static final int BGP = 0xFF47;
    static final int OBP0 = 0xFF48;
    static final int OBP1 = 0xFF49;
    static final int WY = 0xFF4A;
    static final int WX = 0xFF4B;
    /** LCD on, background on, tiles at 8000, background map at 9800, sprites off, window off. */
    static final int LCDC_ON = 0x91;
    private static final int PIXELS_PER_WRITE = 8;
    private static final int BITS_PER_PIXEL = 2;
    private static final int PIXEL_MASK = 0b11;

    final GameBoyVideo video = new GameBoyVideo();
    final List<GameBoyVideoOutput> outputs = new ArrayList<>();
    final int[][] image = new int[HEIGHT][WIDTH];
    private int column;
    private int row;
    /** What DI gives the DMA at the next cycle: the byte of each address, by default its low byte. */
    private java.util.function.IntUnaryOperator bus = address -> address & 0xFF;

    VideoBench() {
        video.write(LCDC, 0x00);
    }

    /** Writes with the screen off: nothing is blocked. */
    void poke(int address, int value) {
        GameBoyVideoWrite result = video.write(address, value);
        if (result != GameBoyVideoWrite.TAKEN) {
            throw new IllegalStateException("not taken: " + Integer.toHexString(address) + " " + result);
        }
    }

    void pokeAll(int address, int... values) {
        for (int index = 0; index < values.length; index++) {
            poke(address + index, values[index]);
        }
    }

    void answerDmaWith(java.util.function.IntUnaryOperator answers) {
        bus = answers;
    }

    /** One machine cycle; DI for the DMA is what {@link #answerDmaWith} says of the address out since the last one. */
    GameBoyVideoOutput cycle() {
        GameBoyVideoOutput last = outputs.isEmpty() ? null : outputs.get(outputs.size() - 1);
        int dmaByte = last != null && last.dmaAddress() != GameBoyVideoOutput.NONE
                ? bus.applyAsInt(last.dmaAddress()) : 0;
        GameBoyVideoOutput output = video.step(dmaByte);
        outputs.add(output);
        if (output.frameStart()) {
            column = 0;
            row = 0;
        }
        if (output.pixels() != GameBoyVideoOutput.NONE) {
            draw(output.pixels());
        }
        return output;
    }

    void cycles(int count) {
        for (int index = 0; index < count; index++) {
            cycle();
        }
    }

    /** Turns the screen on with {@code lcdc} and runs one whole frame from its first cycle. */
    int[][] frame(int lcdc) {
        poke(LCDC, lcdc);
        cycles(CYCLES_PER_FRAME);
        return image;
    }

    private void draw(int word) {
        for (int pixel = 0; pixel < PIXELS_PER_WRITE; pixel++) {
            int shift = (PIXELS_PER_WRITE - 1 - pixel) * BITS_PER_PIXEL;
            image[row][column + pixel] = word >>> shift & PIXEL_MASK;
        }
        column += PIXELS_PER_WRITE;
        if (column >= WIDTH) {
            column = 0;
            row = (row + 1) % HEIGHT;
        }
    }

    /** Writes tile {@code tile} (at 8000) with every pixel of row {@code y} as {@code rows[y]}, eight 0–3 digits. */
    void tile(int base, int tile, String... rows) {
        for (int y = 0; y < rows.length; y++) {
            int low = 0;
            int high = 0;
            for (int x = 0; x < PIXELS_PER_WRITE; x++) {
                int colour = rows[y].charAt(x) - '0';
                low |= (colour & 1) << (7 - x);
                high |= (colour >> 1) << (7 - x);
            }
            poke(base + tile * 16 + y * 2, low);
            poke(base + tile * 16 + y * 2 + 1, high);
        }
    }

    /** Every pixel of the tile the same colour. */
    void solidTile(int base, int tile, int colour) {
        String row = String.valueOf(colour).repeat(PIXELS_PER_WRITE);
        tile(base, tile, row, row, row, row, row, row, row, row);
    }

    /** Fills the 32 × 32 map at {@code map} with {@code tile}. */
    void fillMap(int map, int tile) {
        for (int index = 0; index < 32 * 32; index++) {
            poke(map + index, tile);
        }
    }

    /** Puts sprite {@code number} at screen (x, y) with {@code tile} and {@code attributes}. */
    void sprite(int number, int x, int y, int tile, int attributes) {
        pokeAll(0xFE00 + number * 4, y + 16, x + 8, tile, attributes);
    }
}
