package cl.almejo.vsim.core.bundled.sm83;

/** The 64 KB of a test program, written byte by byte at a cursor. */
final class ProgramImage {

    private static final int ADDRESSES = 0x10000;
    private static final int FIRST_ADDRESS_AFTER_VECTORS = 0x0100;
    private static final int RETURN = 0xC9;
    private static final int RETURN_FROM_INTERRUPT = 0xD9;
    private static final int RESTART_STEP = 0x08;
    private static final int LAST_RESTART = 0x38;
    private static final int FIRST_INTERRUPT_VECTOR = 0x40;
    private static final int LAST_INTERRUPT_VECTOR = 0x60;

    /** DI; LD HL,FFFF; XOR A; then LD (HL−),A; BIT 7,L; JR NZ until FF80 is 0: IE and the high RAM are zero. */
    static final int[] CLEAR_HIGH_RAM = {0xF3, 0x21, 0xFF, 0xFF, 0xAF, 0x32, 0xCB, 0x7D, 0x20, 0xFB};
    /** What that takes: 5 cycles, 128 rounds of 7 and one less for the last jump. */
    static final int CLEARING_CYCLES = 5 + 128 * 7 - 1;

    private final int[] memory = new int[ADDRESSES];
    private int cursor;

    /** 64 KB of zeros that begin with {@code bytes}. */
    static int[] of(int... bytes) {
        int[] memory = new int[ADDRESSES];
        write(memory, 0, bytes);
        return memory;
    }

    static void write(int[] memory, int address, int... bytes) {
        System.arraycopy(bytes, 0, memory, address, bytes.length);
    }

    /** A jump to 0100, RET at the RST addresses but 0000 and RETI at the five interrupt vectors; goes on at 0100. */
    static ProgramImage withVectors() {
        ProgramImage image = new ProgramImage();
        image.at(0).emit(0xC3).word(FIRST_ADDRESS_AFTER_VECTORS);
        for (int address = RESTART_STEP; address <= LAST_RESTART; address += RESTART_STEP) {
            image.at(address).emit(RETURN);
        }
        for (int address = FIRST_INTERRUPT_VECTOR; address <= LAST_INTERRUPT_VECTOR; address += RESTART_STEP) {
            image.at(address).emit(RETURN_FROM_INTERRUPT);
        }
        return image.at(FIRST_ADDRESS_AFTER_VECTORS);
    }

    /**
     * {@link #withVectors} that begins by clearing IE and the high RAM, which the CPU made of parts keeps through a
     * reset and the Java core does not; then, as RST 00 needs one too, RET is written over the first jump.
     */
    static ProgramImage withClearedMemory() {
        return withVectors().emit(CLEAR_HIGH_RAM).emit(0x3E, RETURN, 0xEA).word(0);
    }

    ProgramImage at(int address) {
        cursor = address;
        return this;
    }

    int address() {
        return cursor;
    }

    ProgramImage emit(int... bytes) {
        for (int value : bytes) {
            memory[cursor++] = value & 0xFF;
        }
        return this;
    }

    /** {@code value}, low byte first. */
    ProgramImage word(int value) {
        return emit(value, value >> 8);
    }

    /** {@code JR −2}: the program waits there for good. */
    int end() {
        int address = cursor;
        emit(0x18, 0xFE);
        return address;
    }

    int[] memory() {
        return memory;
    }
}
