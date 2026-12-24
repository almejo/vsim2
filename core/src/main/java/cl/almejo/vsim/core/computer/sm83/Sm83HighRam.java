package cl.almejo.vsim.core.computer.sm83;

import java.util.Arrays;

/**
 * The core's own memory with «RAM alta interna»: 127 bytes at FF80–FFFE and, at FFFF, IE (interrupt enable). Immutable:
 * a write makes a new one, so the state copies of «volver atrás» share it and cost nothing until something is written.
 */
public final class Sm83HighRam {

    /** The first address inside. */
    public static final int FIRST_ADDRESS = 0xFF80;
    /** The last byte of RAM; the next address is IE. */
    public static final int LAST_RAM_ADDRESS = 0xFFFE;
    /** IE: bit 0 V-blank … bit 4 buttons. */
    public static final int INTERRUPT_ENABLE_ADDRESS = 0xFFFF;

    private static final int SIZE = INTERRUPT_ENABLE_ADDRESS - FIRST_ADDRESS + 1;
    private static final int BYTE_MASK = 0xFF;
    private static final Sm83HighRam EMPTY = new Sm83HighRam(new byte[SIZE]);

    private final byte[] bytes;

    private Sm83HighRam(byte[] bytes) {
        this.bytes = bytes;
    }

    /** All zeros: the RAM and IE after a reset. */
    public static Sm83HighRam empty() {
        return EMPTY;
    }

    /** Whether {@code address} (0–FFFF) is one of the 128 inside: FF80–FFFF. */
    public static boolean covers(int address) {
        return address >= FIRST_ADDRESS && address <= INTERRUPT_ENABLE_ADDRESS;
    }

    /** The byte at {@code address}, FF80–FFFF, 0–255. */
    public int at(int address) {
        return bytes[address - FIRST_ADDRESS] & BYTE_MASK;
    }

    /** A copy with {@code value} (0–255) at {@code address}, FF80–FFFF. */
    public Sm83HighRam with(int address, int value) {
        byte[] copy = bytes.clone();
        copy[address - FIRST_ADDRESS] = (byte) value;
        return new Sm83HighRam(copy);
    }

    /** IE, the byte at FFFF. */
    public int interruptEnable() {
        return at(INTERRUPT_ENABLE_ADDRESS);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Sm83HighRam same && Arrays.equals(bytes, same.bytes);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(bytes);
    }

    @Override
    public String toString() {
        return "Sm83HighRam" + Arrays.toString(bytes);
    }
}
