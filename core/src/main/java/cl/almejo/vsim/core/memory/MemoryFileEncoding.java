package cl.almejo.vsim.core.memory;

import java.nio.ByteOrder;

/**
 * How the user wants a memory file read: let VSim decide, or force the «Texto» or «Binario» group of formats. In words
 * wider than a byte, a binary file's first byte is the lowest one, unless {@link #BINARY_BIG_ENDIAN} is asked for.
 */
public enum MemoryFileEncoding {
    AUTO,
    TEXT,
    BINARY,
    BINARY_BIG_ENDIAN;

    /** Whether this forces the «Binario» group. */
    public boolean isBinary() {
        return this == BINARY || this == BINARY_BIG_ENDIAN;
    }

    /** Which byte of a word comes first in a binary file. */
    public ByteOrder byteOrder() {
        return this == BINARY_BIG_ENDIAN ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN;
    }
}
