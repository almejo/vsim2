package cl.almejo.vsim.core.computer.gameboy;

import java.util.function.IntUnaryOperator;

/**
 * How the VRAM holds tiles (Pan Docs «Tile Data», «Tile Maps»): 16 bytes a tile, two a row, the first byte the low bit
 * of each pixel and the leftmost pixel in bit 7; maps of 32 × 32 tile numbers at 9800 and 9C00. Indexes are offsets
 * in the VRAM (address − 8000).
 */
final class GameBoyTiles {

    static final int VRAM_START = 0x8000;
    static final int VRAM_SIZE = 0x2000;
    static final int TILE_SIZE = 8;
    static final int MAP_SIDE = 32;
    static final int BYTES_PER_TILE = 16;
    static final int BYTES_PER_ROW = 2;
    private static final int LOW_MAP = 0x9800 - VRAM_START;
    private static final int HIGH_MAP = 0x9C00 - VRAM_START;
    /** Tile 0 of the signed numbering is at 9000; tile −128 at 8800. */
    private static final int SIGNED_TILE_ZERO = 0x9000 - VRAM_START;
    private static final int HIGHEST_BIT = 7;
    private static final int BYTE_MASK = 0xFF;

    private GameBoyTiles() {
    }

    /** The map at 9C00 when {@code high}, else at 9800, as an offset in the VRAM. */
    static int map(boolean high) {
        return high ? HIGH_MAP : LOW_MAP;
    }

    /**
     * Where tile {@code number} (a byte of a map) starts: from 8000 numbered 0–255 when {@code unsigned}, else from
     * 9000 numbered −128–127.
     */
    static int tileStart(int number, boolean unsigned) {
        return unsigned ? number * BYTES_PER_TILE : SIGNED_TILE_ZERO + (byte) number * BYTES_PER_TILE;
    }

    /** The colour number (0–3) of pixel {@code column} of row {@code row} of the tile starting at {@code start}. */
    static int colour(SharedBytes vram, int start, int row, int column) {
        return colour(vram::get, start, row, column);
    }

    /** The same, reading the VRAM through {@code vramByte} (a {@link SharedBytes.Photo}'s {@code get}, say). */
    static int colour(IntUnaryOperator vramByte, int start, int row, int column) {
        int low = vramByte.applyAsInt(start + row * BYTES_PER_ROW);
        int high = vramByte.applyAsInt(start + row * BYTES_PER_ROW + 1);
        int bit = HIGHEST_BIT - column;
        return (high >> bit & 1) << 1 | low >> bit & 1;
    }

    /** The tone {@code palette} (BGP, OBP0 or OBP1: two bits per colour, colour 0 in bits 1–0) gives {@code colour}. */
    static int tone(int palette, int colour) {
        return (palette & BYTE_MASK) >> colour * 2 & 0b11;
    }
}
