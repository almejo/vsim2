package cl.almejo.vsim.core.computer.riscv;

/** The access the core shows on its bus, kept in fields so that a step allocates nothing. */
final class Rv32Port {

    private static final int WORD_BITS = ~3;

    private Rv32Access.Kind kind;
    private int address;
    private int value;
    private int mask;

    /** Shows a read of the word where {@code byteAddress} is, that needs the bytes of {@code neededBytes}. */
    void showRead(int byteAddress, int neededBytes) {
        show(Rv32Access.Kind.READ, byteAddress, 0, neededBytes);
    }

    void showWrite(int byteAddress, int lanes, int writtenBytes) {
        show(Rv32Access.Kind.WRITE, byteAddress, lanes, writtenBytes);
    }

    /** Shows no access: the address stays. */
    void showNothing() {
        show(Rv32Access.Kind.NONE, address, 0, 0);
    }

    private void show(Rv32Access.Kind newKind, int byteAddress, int newValue, int newMask) {
        kind = newKind;
        address = byteAddress & WORD_BITS;
        value = newValue;
        mask = newMask;
    }

    boolean isIdle() {
        return kind == Rv32Access.Kind.NONE;
    }

    /** The answer to the read shown (see {@link Rv32Bus#answer}). */
    long takeAnswer(Rv32Bus bus) {
        return bus.read(address);
    }

    /** Whether {@code answer} lacks some of the bytes the read shown needs. */
    boolean lacksBytes(long answer) {
        return (Rv32Bus.undefinedBytes(answer) & mask) != 0;
    }

    /** Ends the write shown, if there is one. */
    void write(Rv32Bus bus) {
        if (kind == Rv32Access.Kind.WRITE) {
            bus.write(address, value, mask);
        }
    }

    Rv32Access access() {
        return new Rv32Access(address, value, mask, kind);
    }

    void restore(Rv32Access access) {
        show(access.kind(), access.address(), access.value(), access.mask());
    }
}
