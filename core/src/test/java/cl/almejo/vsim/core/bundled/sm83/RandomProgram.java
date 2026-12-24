package cl.almejo.vsim.core.bundled.sm83;

import java.util.Random;

/** Random bytes that make programs worth running. */
final class RandomProgram {

    private static final int CHOICES = 4096;
    private static final int[] FAVOURITES = {0xFB, 0xFB, 0xF3, 0x76, 0x10, 0xE0, 0xFF, 0xD9};

    private RandomProgram() {
    }

    /** 64 KB from {@link #choices}. */
    static int[] memory(Random random) {
        int[] choices = choices(random);
        return random.ints(0x10000, 0, choices.length).map(index -> choices[index]).toArray();
    }

    /**
     * Bytes to pick a program's from: mostly any byte; EI, DI, HALT, STOP and writes to IE more often than chance, and
     * few illegal opcodes.
     */
    static int[] choices(Random random) {
        int[] choices = new int[CHOICES];
        for (int index = 0; index < choices.length; index++) {
            int value = random.nextInt(12) == 0 ? FAVOURITES[random.nextInt(FAVOURITES.length)]
                    : random.nextInt(256);
            boolean illegal = Microcode.rowOf(false, value) == Microcode.ILLEGAL;
            choices[index] = illegal && random.nextInt(10) != 0 ? 0 : value;
        }
        return choices;
    }
}
