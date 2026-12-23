package cl.almejo.vsim.core.computer.gameboy;

import java.util.Arrays;

/** Joins and cuts the int arrays a channel saves its parts in. */
final class Saved {

    private Saved() {
    }

    static int[] join(int[]... parts) {
        int total = 0;
        for (int[] part : parts) {
            total += part.length;
        }
        int[] joined = new int[total];
        int next = 0;
        for (int[] part : parts) {
            System.arraycopy(part, 0, joined, next, part.length);
            next += part.length;
        }
        return joined;
    }

    static int[] part(int[] data, int from, int count) {
        return Arrays.copyOfRange(data, from, from + count);
    }
}
