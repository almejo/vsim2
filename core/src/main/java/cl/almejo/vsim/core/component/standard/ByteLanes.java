package cl.almejo.vsim.core.component.standard;

/** The bytes of a word («Escritura por bytes»), numbered from 0, the lowest: the bits each one takes. */
public final class ByteLanes {

    private static final long BYTE_MASK = 0xFF;

    private ByteLanes() {
    }

    /** The bits of the word that byte {@code lane} takes. */
    public static long maskOf(int lane) {
        return BYTE_MASK << lane * Byte.SIZE;
    }

    /** Whether some of {@code bits} is in byte {@code lane}. */
    public static boolean touches(long bits, int lane) {
        return (bits & maskOf(lane)) != 0;
    }
}
