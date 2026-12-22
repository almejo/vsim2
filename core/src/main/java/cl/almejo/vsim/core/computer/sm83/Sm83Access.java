package cl.almejo.vsim.core.computer.sm83;

import java.util.Objects;

/**
 * The bus access of one machine cycle, for the part's pins and for the painter. In an internal cycle ({@code NONE}) the
 * address is the one of the last access, so the address pins need not move; the value is then 0. A read that failed
 * (see {@link Sm83Problem}) has the value 0 too.
 *
 * @param address the address on the bus, 0–FFFF
 * @param value   the byte read or written, 0–255
 * @param kind    whether it was a read, a write or no access
 * @param inside  whether it was served inside the core (its high RAM): nothing outside answered or wrote
 */
public record Sm83Access(int address, int value, Kind kind, boolean inside) {

    /** What the processor did on the bus in the cycle. */
    public enum Kind {
        READ,
        WRITE,
        NONE
    }

    /** An access that went to the bus (or none). */
    public Sm83Access(int address, int value, Kind kind) {
        this(address, value, kind, false);
    }

    public Sm83Access {
        Objects.requireNonNull(kind, "kind");
    }

    /** No access, keeping {@code address} on the bus. */
    public static Sm83Access none(int address) {
        return new Sm83Access(address, 0, Kind.NONE);
    }
}
