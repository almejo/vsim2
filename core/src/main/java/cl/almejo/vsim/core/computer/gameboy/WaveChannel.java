package cl.almejo.vsim.core.computer.gameboy;

/**
 * Channel 3: plays the 32 four-bit samples of wave RAM (high nibble first) at {@code 2 097 152 ÷ (2048 − period)} Hz,
 * scaled by NR32's level. The first sample read after a trigger is index 1; until it is read the channel still outputs
 * the last one it read.
 */
final class WaveChannel extends SoundChannel {

    private static final int LENGTH_MAXIMUM = 256;
    private static final int SAMPLES = 32;
    private static final int TIMER_CLOCKS_PER_CYCLE = 2;
    private static final int DAC_BIT = 0x80;
    private static final int LEVEL_SHIFT = 5;
    private static final int LEVEL_MASK = 3;
    private static final int NIBBLE = 0x0F;
    private static final int NIBBLE_BITS = 4;
    private static final int OFFSET_DAC = 0;
    /** Level code 0 is mute; 1, 2 and 3 shift a sample right by 0, 1 and 2 bits. */
    private static final int MUTE = 0;

    private final byte[] waveRam;
    private boolean dac;
    private int level;
    private int index;
    private int sampleBuffer;

    WaveChannel(byte[] waveRam) {
        super(LENGTH_MAXIMUM);
        this.waveRam = waveRam;
    }

    @Override
    void tick() {
        timer -= TIMER_CLOCKS_PER_CYCLE;
        while (timer <= 0) {
            timer += PERIOD_RANGE - period;
            index = index + 1 & SAMPLES - 1;
            int packed = waveRam[index >> 1] & 0xFF;
            sampleBuffer = (index & 1) == 0 ? packed >> NIBBLE_BITS : packed & NIBBLE;
        }
    }

    @Override
    int output() {
        if (!enabled || level == MUTE) {
            return 0;
        }
        return sampleBuffer >> level - 1;
    }

    @Override
    int volume() {
        return level;
    }

    @Override
    boolean dacOn() {
        return dac;
    }

    @Override
    void write(int offset, int value) {
        switch (offset) {
            case OFFSET_DAC -> {
                dac = (value & DAC_BIT) != 0;
                cutIfDacOff();
            }
            case OFFSET_LENGTH -> length.load(value);
            case OFFSET_ENVELOPE -> level = value >> LEVEL_SHIFT & LEVEL_MASK;
            case OFFSET_PERIOD_LOW -> writePeriod(offset, value);
            default -> {
                writePeriod(offset, value);
                writeControl(value);
            }
        }
    }

    @Override
    void writeLength(int value) {
        length.load(value);
    }

    @Override
    void trigger() {
        if (!dac) {
            return;
        }
        enabled = true;
        length.reloadIfExpired();
        timer = PERIOD_RANGE - period;
        index = 0;
    }

    @Override
    void powerOff() {
        enabled = false;
        length.powerOff();
        dac = false;
        level = 0;
        period = 0;
        sampleBuffer = 0;
    }

    @Override
    int[] save() {
        return Saved.join(new int[] {enabled ? 1 : 0, period, timer, dac ? 1 : 0, level, index, sampleBuffer},
                length.save());
    }

    @Override
    void restore(int[] data) {
        enabled = data[0] != 0;
        period = data[1];
        timer = data[2];
        dac = data[3] != 0;
        level = data[4];
        index = data[5];
        sampleBuffer = data[6];
        length.restore(Saved.part(data, 7, 2));
    }
}
