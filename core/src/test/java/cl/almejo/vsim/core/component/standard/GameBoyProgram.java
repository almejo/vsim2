package cl.almejo.vsim.core.component.standard;

import java.util.Arrays;

/**
 * A small cartridge image written by hand in a test: 32 K with bytes put where the test says and, in the header, a
 * controller MBC1 with 8 K of RAM, so the cartridge takes writes too. The core starts at 0100. Never a real game.
 */
final class GameBoyProgram {

    static final int START = 0x0100;
    private static final int SIZE = 0x8000;
    private static final int TYPE = 0x147;
    private static final int RAM_SIZE = 0x149;
    private static final int MBC1_RAM = 0x02;
    private static final int EIGHT_KILOBYTES = 0x02;

    private final byte[] image = new byte[SIZE];

    GameBoyProgram() {
        image[TYPE] = MBC1_RAM;
        image[RAM_SIZE] = EIGHT_KILOBYTES;
        // every interrupt and RST returns unless the test says otherwise
        for (int vector = 0; vector < START; vector += 8) {
            at(vector, vector < 0x40 ? "C9" : "D9");
        }
    }

    /** A program whose main part is at 0150, where the start jumps to: past the header. */
    static GameBoyProgram main(String bytes) {
        return new GameBoyProgram().at(START, "C3 50 01").at(0x0150, bytes);
    }

    /** Puts {@code bytes}, two hex digits each with spaces between, from {@code address} on. */
    GameBoyProgram at(int address, String bytes) {
        int next = address;
        for (String digits : bytes.trim().split("\\s+")) {
            image[next++] = (byte) Integer.parseInt(digits, 16);
        }
        return this;
    }

    byte[] image() {
        return Arrays.copyOf(image, image.length);
    }
}
