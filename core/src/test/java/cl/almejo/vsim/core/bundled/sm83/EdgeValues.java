package cl.almejo.vsim.core.bundled.sm83;

import java.util.Random;

/** Bytes for the registers and operands of a test: mostly the values where carries, borrows and signs change. */
final class EdgeValues {

    static final int[] EDGES = {0x00, 0x01, 0x09, 0x0F, 0x10, 0x7F, 0x80, 0x99, 0x9A, 0xF0, 0xFE, 0xFF};

    private EdgeValues() {
    }

    static int edge(Random random) {
        return random.nextInt(3) == 0 ? random.nextInt(256) : EDGES[random.nextInt(EDGES.length)];
    }
}
