package cl.almejo.vsim.core.computer.gameboy;

/** A channel's length timer: counts down at 256 Hz while enabled and, at zero, switches the channel off. */
final class LengthCounter {

    private final int maximum;
    private int remaining;
    private boolean enabled;

    LengthCounter(int maximum) {
        this.maximum = maximum;
    }

    /** The initial length timer written to NRx1: the higher it is, the sooner the channel is cut. */
    void load(int written) {
        remaining = maximum - written;
    }

    void enable(boolean on) {
        enabled = on;
    }

    /** A trigger starts an expired timer over from its maximum. */
    void reloadIfExpired() {
        if (remaining == 0) {
            remaining = maximum;
        }
    }

    /** One 256 Hz clock; true when the timer reaches zero now, so the channel goes off. */
    boolean clock() {
        if (enabled && remaining > 0) {
            remaining--;
            return remaining == 0;
        }
        return false;
    }

    /** Power off keeps what is left (on the DMG the lengths survive it) and the enable bit goes with the registers. */
    void powerOff() {
        enabled = false;
    }

    int[] save() {
        return new int[] {remaining, enabled ? 1 : 0};
    }

    void restore(int[] data) {
        remaining = data[0];
        enabled = data[1] != 0;
    }
}
