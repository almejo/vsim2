package cl.almejo.vsim.core.computer.gameboy;

/** The volume envelope of the pulse and noise channels (NRx2): ticks at 64 Hz, a step every {@code pace} ticks. */
final class Envelope {

    private static final int VOLUME_SHIFT = 4;
    private static final int MAXIMUM_VOLUME = 15;
    private static final int INCREASING_BIT = 0x08;
    private static final int PACE_MASK = 0x07;
    private static final int PACE_ZERO_COUNTS_AS = 8;
    private static final int DAC_MASK = 0xF8;

    private int register;
    private int volume;
    private int timer;

    void write(int value) {
        register = value;
    }

    /** The DAC is on while the initial volume or the direction bit is set (NRx2 & F8 not zero). */
    boolean dacOn() {
        return (register & DAC_MASK) != 0;
    }

    int volume() {
        return volume;
    }

    void trigger() {
        volume = register >> VOLUME_SHIFT;
        timer = pace();
    }

    private int pace() {
        int pace = register & PACE_MASK;
        return pace == 0 ? PACE_ZERO_COUNTS_AS : pace;
    }

    /** One 64 Hz tick; a pace of 0 turns the envelope off. */
    void clock() {
        if ((register & PACE_MASK) == 0) {
            return;
        }
        timer--;
        if (timer > 0) {
            return;
        }
        timer = pace();
        if ((register & INCREASING_BIT) != 0 && volume < MAXIMUM_VOLUME) {
            volume++;
        } else if ((register & INCREASING_BIT) == 0 && volume > 0) {
            volume--;
        }
    }

    void powerOff() {
        register = 0;
        volume = 0;
        timer = 0;
    }

    int[] save() {
        return new int[] {register, volume, timer};
    }

    void restore(int[] data) {
        register = data[0];
        volume = data[1];
        timer = data[2];
    }
}
