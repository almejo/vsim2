package cl.almejo.vsim.core.computer.gameboy;

/**
 * Channels 1 and 2: a pulse of eight steps whose duty is picked by NRx1, with an envelope; channel 1 also has the
 * period sweep (NR10). The step advances every {@code 2048 − period} machine cycles, so a period of $740 gives 192
 * cycles per step and a tone of 1 048 576 ÷ 192 ÷ 8 = 682.67 Hz.
 */
final class PulseChannel extends SoundChannel {

    private static final int LENGTH_MAXIMUM = 64;
    /** The eight steps of each duty (12.5 %, 25 %, 50 %, 75 %), step 0 in the top bit. */
    private static final int[] DUTY_PATTERNS = {0b00000001, 0b10000001, 0b10000111, 0b01111110};
    private static final int DUTY_SHIFT = 6;
    private static final int LAST_STEP = 7;
    private static final int STEP_MASK = 7;
    private static final int SWEEP_PACE_SHIFT = 4;
    private static final int SWEEP_PACE_MASK = 7;
    private static final int SWEEP_SUBTRACT_BIT = 0x08;
    private static final int SWEEP_SHIFT_MASK = 7;
    private static final int PACE_ZERO_COUNTS_AS = 8;
    private static final int OFFSET_SWEEP = 0;

    private final boolean hasSweep;
    private final Envelope envelope = new Envelope();
    private int duty;
    private int dutyStep;
    private int sweepRegister;
    private int shadowPeriod;
    private int sweepTimer;
    private boolean sweepEnabled;

    PulseChannel(boolean hasSweep) {
        super(LENGTH_MAXIMUM);
        this.hasSweep = hasSweep;
    }

    @Override
    void tick() {
        timer--;
        if (timer <= 0) {
            timer += PERIOD_RANGE - period;
            dutyStep = dutyStep + 1 & STEP_MASK;
        }
    }

    @Override
    int output() {
        boolean high = (DUTY_PATTERNS[duty] >> LAST_STEP - dutyStep & 1) != 0;
        return enabled && high ? envelope.volume() : 0;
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
            case OFFSET_SWEEP -> sweepRegister = hasSweep ? value : 0;
            case OFFSET_LENGTH -> {
                duty = value >> DUTY_SHIFT;
                length.load(value & LENGTH_MASK);
            }
            case OFFSET_ENVELOPE -> {
                envelope.write(value);
                cutIfDacOff();
            }
            case OFFSET_PERIOD_LOW -> writePeriod(offset, value);
            case OFFSET_CONTROL -> {
                writePeriod(offset, value);
                writeControl(value);
            }
            default -> {
                // NR20 does not exist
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
        timer = PERIOD_RANGE - period;
        envelope.trigger();
        if (hasSweep) {
            startSweep();
        }
    }

    private void startSweep() {
        shadowPeriod = period;
        sweepTimer = sweepPace() == 0 ? PACE_ZERO_COUNTS_AS : sweepPace();
        sweepEnabled = sweepPace() != 0 || sweepShift() != 0;
        if (sweepShift() != 0 && nextPeriod() > PERIOD_MASK) {
            enabled = false;
        }
    }

    private int sweepPace() {
        return sweepRegister >> SWEEP_PACE_SHIFT & SWEEP_PACE_MASK;
    }

    private int sweepShift() {
        return sweepRegister & SWEEP_SHIFT_MASK;
    }

    /** The period the sweep would make next: the shadow ± the shadow shifted right. */
    private int nextPeriod() {
        int delta = shadowPeriod >> sweepShift();
        return (sweepRegister & SWEEP_SUBTRACT_BIT) != 0 ? shadowPeriod - delta : shadowPeriod + delta;
    }

    @Override
    void clockSweep() {
        if (!hasSweep) {
            return;
        }
        sweepTimer--;
        if (sweepTimer > 0) {
            return;
        }
        sweepTimer = sweepPace() == 0 ? PACE_ZERO_COUNTS_AS : sweepPace();
        if (!sweepEnabled || sweepPace() == 0) {
            return;
        }
        int next = nextPeriod();
        if (next > PERIOD_MASK) {
            enabled = false;
        } else if (sweepShift() != 0) {
            shadowPeriod = next;
            period = next;
            enabled &= nextPeriod() <= PERIOD_MASK;
        }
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
        duty = 0;
        dutyStep = 0;
        period = 0;
        sweepRegister = 0;
        sweepEnabled = false;
    }

    @Override
    int[] save() {
        int[] own = {enabled ? 1 : 0, period, timer, duty, dutyStep, sweepRegister, shadowPeriod, sweepTimer,
                sweepEnabled ? 1 : 0};
        return Saved.join(own, length.save(), envelope.save());
    }

    @Override
    void restore(int[] data) {
        enabled = data[0] != 0;
        period = data[1];
        timer = data[2];
        duty = data[3];
        dutyStep = data[4];
        sweepRegister = data[5];
        shadowPeriod = data[6];
        sweepTimer = data[7];
        sweepEnabled = data[8] != 0;
        length.restore(Saved.part(data, 9, 2));
        envelope.restore(Saved.part(data, 11, 3));
    }
}
