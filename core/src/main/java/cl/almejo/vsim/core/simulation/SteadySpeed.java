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
 * do, and settles somewhat below. It goes down when the engine loses time for good, or when the sound's reserve runs
 * short and the machine has no room left. After three seconds with time to spare it goes up at once to what the worst
 * of them held: that first second is often measured before Java has made the code fast, and the machine's room changes
 * from one second to the next. It waits longer, up to twelve seconds, after each rise that did not hold, so the tempo
 * does not wander on its own. It has no clock and no thread: {@link SimulationThread} tells it what each tick did.
 */
final class SteadySpeed {

    /** The shares are whole multiples of this: 50 of them are the real speed. */
    private static final int STEPS = 50;
    /** The part of what the machine can do that is asked of it; the rest takes its ups and downs. */
    private static final double MARGIN = 0.95;
    /** The engine is behind when it lost more than this part of a second for good. */
    private static final double LOST = 0.03;
    /**
     * A delay of at most this long is made up for later, so it is not lost: what the sound's reserve covers (the
     * «Sonido Game Boy» player's 250 ms). With 100 a laptop whose cores keep changing their clock fell often and cut
     * the sound; 250 held the real speed through its slowest seconds, with no cut, and the sound's lag behind the
     * screen was hardly noticed.
     */
    static final double DEBT_MILLISECONDS = 250;
    /** A chip whose clock changed this much makes the speed be found again. */
    private static final double SAME_PACE = 0.05;
    private static final long SECOND = 1_000_000_000L;
    private static final long FIRST_QUIET_NANOS = 3 * SECOND;
    /** A machine that was slowed for a while, by its heat for one, is not kept slow long after. */
    private static final long LONGEST_QUIET_NANOS = 12 * SECOND;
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
    /** The milliseconds at the steady speed that were not run, and could not be made up for, in this window. */
    private double windowLost;
    /** The milliseconds at the steady speed still owed: a late tick is made up for in the next ones. */
    private double owed;
    /** The sound's reserve ran short in this window. */
    private boolean reserveShort;
    /** How long there has been time to spare, how long there has to be, and the time since the last rise. */
    private long quietNanos;
    /** The share the worst second of the stretch with time to spare could hold. */
    private int quietLowestStep = STEPS;
    private long quietNeededNanos = FIRST_QUIET_NANOS;
    private long sinceRiseNanos = TRIAL_NANOS;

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
        owed = 0;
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
        if (phase == Phase.STEADY) {
            owed += elapsedNanos / NANOS_PER_MILLISECOND - units / aim(0);
            windowLost += Math.max(0, owed - DEBT_MILLISECONDS);
            owed = Math.clamp(owed, 0, DEBT_MILLISECONDS);
        }
        windowNanos += elapsedNanos;
        windowBusyNanos += Math.min(busyNanos, elapsedNanos);
        windowUnits += units;
        windowSamples += samples;
        sinceRiseNanos += elapsedNanos;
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
            owed = 0;
            endQuiet();
            sinceRiseNanos = TRIAL_NANOS;
            return true;
        }
        if (Math.abs(real / realUnitsPerMillisecond - 1) > SAME_PACE) {
            phase = Phase.FINDING;
            return false;
        }
        if (windowLost * NANOS_PER_MILLISECOND > LOST * windowNanos) {
            return fallTo(Math.min(step - 1, stepFor(possible)));
        }
        if (reserveShort && stepFor(possible) < step) {
            return fallTo(stepFor(possible));
        }
        return riseAfterQuiet(possible);
    }

    private boolean riseAfterQuiet(double possible) {
        int held = stepFor(possible);
        if (step >= STEPS || held <= step) {
            endQuiet();
            return false;
        }
        quietNanos += windowNanos;
        quietLowestStep = Math.min(quietLowestStep, held);
        if (quietNanos < quietNeededNanos) {
            return false;
        }
        step = quietLowestStep;
        endQuiet();
        sinceRiseNanos = 0;
        return true;
    }

    private void endQuiet() {
        quietNanos = 0;
        quietLowestStep = STEPS;
    }

    /**
     * The sound's reserve is running short: at the end of this second the share goes down if the machine cannot hold it
     * with some room. If it can, a slower simulation would not fill the reserve, only the stretch does.
     */
    void reserveShort() {
        reserveShort = true;
    }

    private boolean fallTo(int lower) {
        if (sinceRiseNanos < TRIAL_NANOS) {
            quietNeededNanos = Math.min(LONGEST_QUIET_NANOS, 2 * quietNeededNanos);
        }
        sinceRiseNanos = TRIAL_NANOS;
        endQuiet();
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
        windowLost = 0;
        reserveShort = false;
    }
}
