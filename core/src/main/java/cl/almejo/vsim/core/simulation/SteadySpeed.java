package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.computer.gameboy.GameBoySound;

import java.util.Map;
import java.util.OptionalDouble;

/**
 * Finds and keeps the speed of «Sonido continuo»: a share of the real speed of the circuit's sound chips that this
 * machine holds, in steps of 0.02 and never over 1, so that the sound can be stretched evenly instead of cut. What is
 * real comes from the chips: they make {@link GameBoySound#SAMPLE_RATE} samples per second of their own time, so the
 * samples made and the units run say how many units a real second has.
 *
 * <p>It waits at the chosen speed until a chip makes sound, runs one second at full speed to see what the machine can
 * do, and settles somewhat below. It goes down when the sound's reserve runs short or the engine falls behind for a
 * whole second. It goes up one step after three seconds with time to spare, and waits twice as long after each rise
 * that did not hold, so the tempo does not wander on its own. It has no clock and no thread: {@link SimulationThread}
 * tells it what each tick did.
 */
final class SteadySpeed {

    /** The shares are whole multiples of this: 50 of them are the real speed. */
    private static final int STEPS = 50;
    /** The steps a short reserve takes away: one of them would hardly fill it again. */
    private static final int SHORT_RESERVE_STEPS = 2;
    /** The part of what the machine can do that is asked of it; the rest takes its ups and downs. */
    private static final double MARGIN = 0.95;
    /** Below this part of the units asked for, the engine is behind. */
    private static final double BEHIND = 0.97;
    /** A chip whose clock changed this much makes the speed be found again. */
    private static final double SAME_PACE = 0.05;
    private static final long SECOND = 1_000_000_000L;
    private static final long FIRST_QUIET_NANOS = 3 * SECOND;
    private static final long LONGEST_QUIET_NANOS = 384 * SECOND;
    /** A rise that is taken back within this time did not hold. */
    private static final long TRIAL_NANOS = 30 * SECOND;
    private static final double NANOS_PER_MILLISECOND = 1e6;
    private static final double SAMPLES_PER_MILLISECOND = GameBoySound.SAMPLE_RATE / 1000.0;

    private enum Phase { OFF, WAITING, FINDING, STEADY }

    private Phase phase = Phase.OFF;
    private int step;
    private double realUnitsPerMillisecond;
    /** The window being measured, about a second long. */
    private long windowNanos;
    private long windowBusyNanos;
    private long windowUnits;
    private long windowSamples;
    /** How long there has been time to spare, how long there has to be, and the time since the last rise and fall. */
    private long quietNanos;
    private long quietNeededNanos = FIRST_QUIET_NANOS;
    private long sinceRiseNanos = TRIAL_NANOS;
    private long sinceFallNanos = SECOND;

    boolean isOn() {
        return phase != Phase.OFF;
    }

    void turn(boolean on) {
        if (on == isOn()) {
            return;
        }
        phase = on ? Phase.WAITING : Phase.OFF;
        quietNeededNanos = FIRST_QUIET_NANOS;
        startWindow();
    }

    /** The share of the real speed kept now; empty while off or not found yet. */
    OptionalDouble share() {
        return phase == Phase.STEADY ? OptionalDouble.of(step / (double) STEPS) : OptionalDouble.empty();
    }

    /** The units per real millisecond to aim at, {@code chosen} being the user's speed. */
    double aim(double chosen) {
        return switch (phase) {
            case OFF, WAITING -> chosen;
            case FINDING -> Double.POSITIVE_INFINITY;
            case STEADY -> realUnitsPerMillisecond * step / STEPS;
        };
    }

    /** The samples of the chip that made most of them: with several, the fastest one says what is real. */
    static int samplesIn(Map<String, int[]> sound) {
        return sound.values().stream().mapToInt(frames -> frames.length).max().orElse(0);
    }

    /** The simulation stopped or something else moves it: the window begins again when it runs. */
    void interrupted() {
        startWindow();
    }

    /**
     * A running tick, {@code elapsedNanos} after the one before, ran {@code units} and made {@code samples}, and kept
     * the thread busy for {@code busyNanos}.
     *
     * @return whether the share changed
     */
    boolean ran(long elapsedNanos, long busyNanos, long units, int samples) {
        if (phase == Phase.OFF) {
            return false;
        }
        if (phase == Phase.WAITING) {
            if (samples > 0) {
                phase = Phase.FINDING;
                startWindow();
            }
            return false;
        }
        windowNanos += elapsedNanos;
        windowBusyNanos += Math.min(busyNanos, elapsedNanos);
        windowUnits += units;
        windowSamples += samples;
        sinceRiseNanos += elapsedNanos;
        sinceFallNanos += elapsedNanos;
        if (windowNanos < SECOND) {
            return false;
        }
        boolean changed = judgeWindow();
        startWindow();
        return changed;
    }

    private boolean judgeWindow() {
        if (windowSamples == 0 || windowUnits == 0) {
            phase = Phase.WAITING; // the chip's clock stopped: at the chosen speed until it sounds again
            return false;
        }
        double real = windowUnits * SAMPLES_PER_MILLISECOND / windowSamples;
        double achieved = windowUnits * NANOS_PER_MILLISECOND / windowNanos / real;
        double possible = achieved * windowNanos / Math.max(1, windowBusyNanos);
        if (phase == Phase.FINDING) {
            realUnitsPerMillisecond = real;
            phase = Phase.STEADY;
            step = stepFor(possible);
            quietNanos = 0;
            sinceFallNanos = 0;
            sinceRiseNanos = TRIAL_NANOS;
            return true;
        }
        if (Math.abs(real / realUnitsPerMillisecond - 1) > SAME_PACE) {
            phase = Phase.FINDING;
            return false;
        }
        if (achieved < BEHIND * step / STEPS) {
            return fallTo(Math.min(step - 1, stepFor(achieved)));
        }
        return riseAfterQuiet(possible);
    }

    private boolean riseAfterQuiet(double possible) {
        if (step >= STEPS || stepFor(possible) <= step) {
            quietNanos = 0;
            return false;
        }
        quietNanos += windowNanos;
        if (quietNanos < quietNeededNanos) {
            return false;
        }
        quietNanos = 0;
        sinceRiseNanos = 0;
        step++;
        return true;
    }

    /**
     * The sound's reserve is running short: two steps down, once for the calls of the same second.
     *
     * @return whether the share changed
     */
    boolean reserveShort() {
        return phase == Phase.STEADY && sinceFallNanos >= SECOND && fallTo(step - SHORT_RESERVE_STEPS);
    }

    private boolean fallTo(int lower) {
        if (sinceRiseNanos < TRIAL_NANOS) {
            quietNeededNanos = Math.min(LONGEST_QUIET_NANOS, 2 * quietNeededNanos);
        }
        sinceRiseNanos = TRIAL_NANOS;
        quietNanos = 0;
        sinceFallNanos = 0;
        int before = step;
        step = Math.max(1, lower);
        startWindow();
        return step != before;
    }

    private static int stepFor(double possible) {
        return (int) Math.max(1, Math.min(STEPS, Math.floor(possible * MARGIN * STEPS)));
    }

    private void startWindow() {
        windowNanos = 0;
        windowBusyNanos = 0;
        windowUnits = 0;
        windowSamples = 0;
    }
}
