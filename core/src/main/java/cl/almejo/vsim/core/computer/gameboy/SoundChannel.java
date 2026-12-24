package cl.almejo.vsim.core.computer.gameboy;

/**
 * One of the chip's four channels: a generator, its length timer and (for the pulses and the noise) its envelope.
 * Registers reach it as {@code offset} 0–4 from its NRx0.
 */
abstract class SoundChannel {

    static final int PERIOD_MASK = 0x7FF;
    static final int PERIOD_LOW_MASK = 0xFF;
    static final int PERIOD_HIGH_MASK = 0x07;
    static final int PERIOD_HIGH_SHIFT = 8;
    static final int PERIOD_RANGE = 2048;
    static final int TRIGGER_BIT = 0x80;
    static final int LENGTH_ENABLE_BIT = 0x40;
    static final int OFFSET_LENGTH = 1;
    static final int OFFSET_ENVELOPE = 2;
    static final int OFFSET_PERIOD_LOW = 3;
    static final int OFFSET_CONTROL = 4;
    static final int LENGTH_MASK = 0x3F;

    protected boolean enabled;
    protected final LengthCounter length;
    protected int period;
    protected int timer;

    SoundChannel(int lengthMaximum) {
        this.length = new LengthCounter(lengthMaximum);
    }

    boolean isOn() {
        return enabled;
    }

    /** One machine cycle (1 048 576 Hz). */
    abstract void tick();

    /** The digital output, 0–15 (0 when the channel is off). */
    abstract int output();

    /** The volume the face shows: the envelope's now, or for the wave its level code. */
    abstract int volume();

    abstract boolean dacOn();

    /** A write of {@code value} to NRx{@code offset}. */
    abstract void write(int offset, int value);

    /** Starts the channel from its registers (it stays off when its DAC is off). */
    abstract void trigger();

    abstract void powerOff();

    abstract int[] save();

    abstract void restore(int[] data);

    /** The length timer's own write, allowed while the chip is off (on the DMG). */
    abstract void writeLength(int value);

    /** One 256 Hz clock of the length timer. */
    void clockLength() {
        if (length.clock()) {
            enabled = false;
        }
    }

    /** One 128 Hz period sweep clock; only channel 1 has one. */
    void clockSweep() {
        // nothing by default
    }

    /** The period now (the sweep moves it). */
    int period() {
        return period;
    }

    /** One 64 Hz envelope tick; the wave has none. */
    void clockEnvelope() {
        // nothing by default
    }

    /** The low byte of the period (NRx3 or NRx4's three high bits) written. */
    protected void writePeriod(int offset, int value) {
        if (offset == OFFSET_PERIOD_LOW) {
            period = period & ~PERIOD_LOW_MASK | value & PERIOD_LOW_MASK;
        } else {
            period = period & PERIOD_LOW_MASK | (value & PERIOD_HIGH_MASK) << PERIOD_HIGH_SHIFT;
        }
    }

    /** NRx4: the length enable takes effect at once; a trigger bit starts the channel. */
    protected void writeControl(int value) {
        length.enable((value & LENGTH_ENABLE_BIT) != 0);
        if ((value & TRIGGER_BIT) != 0) {
            trigger();
        }
    }

    /** Switches the channel off when its DAC is off: it cannot sound without it. */
    protected void cutIfDacOff() {
        if (!dacOn()) {
            enabled = false;
        }
    }
}
