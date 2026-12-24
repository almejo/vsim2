package cl.almejo.vsim.core.computer.gameboy;

/**
 * Channel 4: a linear feedback shift register of 15 bits (7 in the short mode) clocked every
 * {@code 4 × divider × 2^shift} machine cycles (divider 0 counts as 0.5); a shift of 14 or 15 stops it. The new bit is
 * bit 0 XNOR bit 1 into bit 15 (and bit 7 in the short mode); the register starts at 0 at every trigger. Bit 0 picks
 * silence or the envelope's volume.
 */
final class NoiseChannel extends SoundChannel {

    private static final int LENGTH_MAXIMUM = 64;
    private static final int DIVIDER_MASK = 0x07;
    private static final int WIDTH_BIT = 0x08;
    private static final int SHIFT_SHIFT = 4;
    private static final int STOPPED_SHIFT = 14;
    private static final int CYCLES_PER_DIVIDER_STEP = 4;
    /** Divider 0 counts as 0.5: two cycles at shift 0. */
    private static final int HALF_DIVIDER_CYCLES = 2;
    private static final int NEW_BIT_POSITION = 15;
    private static final int SHORT_BIT_POSITION = 7;
    private static final int STATE_MASK = 0x7FFF;
    private static final int OFFSET_POLYNOMIAL = 3;

    private final Envelope envelope = new Envelope();
    private int polynomial;
    private int lfsr;

    NoiseChannel() {
        super(LENGTH_MAXIMUM);
    }

    private int shift() {
        return polynomial >> SHIFT_SHIFT;
    }

    private int cyclesPerClock() {
        int divider = polynomial & DIVIDER_MASK;
        return (divider == 0 ? HALF_DIVIDER_CYCLES : CYCLES_PER_DIVIDER_STEP * divider) << shift();
    }

    @Override
    void tick() {
        if (shift() >= STOPPED_SHIFT) {
            return;
        }
        timer--;
        if (timer <= 0) {
            timer += cyclesPerClock();
            clockRegister();
        }
    }

    private void clockRegister() {
        int newBit = ~(lfsr ^ lfsr >> 1) & 1;
        int next = lfsr & STATE_MASK | newBit << NEW_BIT_POSITION;
        if ((polynomial & WIDTH_BIT) != 0) {
            next = next & ~(1 << SHORT_BIT_POSITION) | newBit << SHORT_BIT_POSITION;
        }
        lfsr = next >> 1;
    }

    @Override
    int output() {
        return enabled && (lfsr & 1) != 0 ? envelope.volume() : 0;
    }

    @Override
    int volume() {
        return envelope.volume();
    }

    @Override
    boolean dacOn() {
        return envelope.dacOn();
    }

    @Override
    void write(int offset, int value) {
        switch (offset) {
            case OFFSET_LENGTH -> length.load(value & LENGTH_MASK);
            case OFFSET_ENVELOPE -> {
                envelope.write(value);
                cutIfDacOff();
            }
            case OFFSET_POLYNOMIAL -> polynomial = value;
            case OFFSET_CONTROL -> writeControl(value);
            default -> {
                // NR40 does not exist
            }
        }
    }

    @Override
    void writeLength(int value) {
        length.load(value & LENGTH_MASK);
    }

    @Override
    void trigger() {
        if (!envelope.dacOn()) {
            return;
        }
        enabled = true;
        length.reloadIfExpired();
        envelope.trigger();
        lfsr = 0;
        timer = cyclesPerClock();
    }

    @Override
    void clockEnvelope() {
        envelope.clock();
    }

    @Override
    void powerOff() {
        enabled = false;
        length.powerOff();
        envelope.powerOff();
        polynomial = 0;
        lfsr = 0;
    }

    @Override
    int[] save() {
        return Saved.join(new int[] {enabled ? 1 : 0, timer, polynomial, lfsr}, length.save(), envelope.save());
    }

    @Override
    void restore(int[] data) {
        enabled = data[0] != 0;
        timer = data[1];
        polynomial = data[2];
        lfsr = data[3];
        length.restore(Saved.part(data, 4, 2));
        envelope.restore(Saved.part(data, 6, 3));
    }
}
