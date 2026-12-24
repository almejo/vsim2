package cl.almejo.vsim.core.computer.w65c02;

/** The steps that put together the address an instruction works on, a byte at a time. */
final class W65c02Addressing {

    private static final int BYTE = 0xFF;
    private static final int WORD = 0xFFFF;
    private static final int BYTE_BITS = 8;
    private static final int PAGE = 0xFF00;

    private W65c02Addressing() {
    }

    static void zeroPage(W65c02Machine machine) {
        machine.first = machine.readImmediate();
        machine.setAddress(machine.first);
    }

    /** Adds the index while the bus reads the address without it; the sum never leaves page zero. */
    static void indexInZeroPage(W65c02Machine machine, int index) {
        machine.readUnused(machine.address);
        machine.setAddress(machine.address + index & BYTE);
    }

    static void low(W65c02Machine machine) {
        machine.first = machine.readImmediate();
        machine.address = machine.first;
        machine.addressBytes = 1;
    }

    static void high(W65c02Machine machine, int index) {
        machine.second = machine.readImmediate();
        setIndexed(machine, word(machine.second, machine.first), index);
    }

    /** The low byte of the pointer waits in {@code data} until the high one comes. */
    static void pointerLow(W65c02Machine machine) {
        machine.data = machine.read(machine.address);
    }

    /** The pointer's second byte: after 00FF comes 0000. */
    static void zeroPagePointerHigh(W65c02Machine machine, int index) {
        int high = machine.read(machine.address + 1 & BYTE);
        setIndexed(machine, word(high, machine.data), index);
    }

    private static void setIndexed(W65c02Machine machine, int base, int index) {
        machine.setAddress(base + index & WORD);
        machine.crossed = isOtherPage(base, machine.address);
    }

    static boolean isOtherPage(int from, int to) {
        return ((from ^ to) & PAGE) != 0;
    }

    static int word(int high, int low) {
        return high << BYTE_BITS | low;
    }
}
