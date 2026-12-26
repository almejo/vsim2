package cl.almejo.vsim.core.computer.riscv;

/**
 * Bytes and halves inside the word of the bus: byte 0 is the lowest one. The {@code function3} of a load or store says
 * its size in the two lowest bits (0 a byte, 1 a half, 2 a word) and, in the third, that a load has no sign.
 */
final class Rv32Lanes {

    private static final int WITHOUT_SIGN = 0b100;
    private static final int WORD_ALIGNMENT = 3;

    private Rv32Lanes() {
    }

    /** How many bytes the access takes: 1, 2 or 4. */
    static int size(int function3) {
        return 1 << (function3 & 3);
    }

    static boolean isMisaligned(int function3, int address) {
        return (address & size(function3) - 1) != 0;
    }

    /** One bit per byte of the word that the access takes. */
    static int mask(int function3, int address) {
        return (1 << size(function3)) - 1 << (address & WORD_ALIGNMENT);
    }

    /** {@code value} moved to its lanes, with 0 in the others. */
    static int toLanes(int function3, int address, int value) {
        int unused = unusedBits(function3);
        return value << unused >>> unused << laneShift(address);
    }

    /** The byte, half or word that a load takes from {@code word}, with its sign or without it. */
    static int fromLanes(int function3, int address, int word) {
        int unused = unusedBits(function3);
        int high = word >>> laneShift(address) << unused;
        return (function3 & WITHOUT_SIGN) != 0 ? high >>> unused : high >> unused;
    }

    private static int unusedBits(int function3) {
        return Integer.SIZE - size(function3) * Byte.SIZE;
    }

    private static int laneShift(int address) {
        return (address & WORD_ALIGNMENT) * Byte.SIZE;
    }
}
