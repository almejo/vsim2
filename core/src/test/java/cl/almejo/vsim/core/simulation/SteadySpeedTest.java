package cl.almejo.vsim.core.simulation;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.OptionalDouble;

import static org.assertj.core.api.Assertions.assertThat;

/** The steady speed of «Sonido continuo»: how it is found, when it goes down and when it goes up. */
class SteadySpeedTest {

    private static final long TICK_NANOS = 10_000_000L;
    private static final int TICKS_PER_SECOND = 100;
    private static final double REAL_UNITS_PER_MILLISECOND = 10_000;
    private static final double CHOSEN = 50;

    private final SteadySpeed steadySpeed = new SteadySpeed();
    private int changes;

    /** Runs {@code seconds} on a machine that can do {@code possible} times the real speed. */
    private void runFor(int seconds, double possible) {
        for (int tick = 0; tick < seconds * TICKS_PER_SECOND; tick++) {
            double wanted = steadySpeed.aim(CHOSEN) / REAL_UNITS_PER_MILLISECOND;
            double done = Math.min(wanted, possible);
            run(done, (long) (TICK_NANOS * done / possible), REAL_UNITS_PER_MILLISECOND);
        }
    }

    private void run(double share, long busyNanos, double realUnitsPerMillisecond) {
        int samples = (int) Math.round(441 * share);
        long units = Math.round(samples * realUnitsPerMillisecond / 44.1);
        if (steadySpeed.ran(TICK_NANOS, busyNanos, units, samples)) {
            changes++;
        }
    }

    private void found(double possible) {
        steadySpeed.turn(true);
        runFor(2, possible);
    }

    private double share() {
        return steadySpeed.share().orElseThrow();
    }

    @Test
    void offItLeavesTheChosenSpeed() {
        runFor(3, 0.9);

        assertThat(steadySpeed.aim(CHOSEN)).isEqualTo(CHOSEN);
        assertThat(steadySpeed.share()).isEmpty();
    }

    @Test
    void withoutSoundTheChosenSpeedGoesOn() {
        steadySpeed.turn(true);
        for (int tick = 0; tick < 300; tick++) {
            steadySpeed.ran(TICK_NANOS, TICK_NANOS, 500, 0);
        }

        assertThat(steadySpeed.aim(CHOSEN)).isEqualTo(CHOSEN);
        assertThat(steadySpeed.share()).isEmpty();
    }

    @Test
    void itSettlesSomewhatBelowWhatTheMachineCanDo() {
        found(0.87);

        assertThat(share()).isEqualTo(0.82);
        assertThat(steadySpeed.aim(CHOSEN)).isBetween(8_150.0, 8_250.0);
        assertThat(changes).isEqualTo(1);
    }

    @Test
    void itNeverGoesOverTheRealSpeed() {
        found(3);

        assertThat(share()).isEqualTo(1);
    }

    @Test
    void aMachineThatDoesNotChangeKeepsOneShare() {
        found(0.87);
        runFor(600, 0.87);

        assertThat(share()).isEqualTo(0.82);
        assertThat(changes).isEqualTo(1);
    }

    @Test
    void itFallsWhenTheEngineIsBehind() {
        found(0.87);
        runFor(3, 0.6); // more than the 250 ms it makes up for later

        assertThat(share()).isEqualTo(0.56);
    }

    @Test
    void aShortReserveLowersTheShareOfAMachineWithoutRoom() {
        found(0.87);
        runFor(1, 0.83);

        steadySpeed.reserveShort();
        steadySpeed.reserveShort();
        runFor(1, 0.83);

        assertThat(share()).isEqualTo(0.78);
        assertThat(changes).isEqualTo(2);
    }

    @Test
    void aShortReserveChangesNothingWhenTheMachineHasRoom() {
        found(0.87);
        runFor(1, 0.87);

        steadySpeed.reserveShort();
        runFor(2, 0.87);

        assertThat(share()).isEqualTo(0.82);
        assertThat(changes).isEqualTo(1);
    }

    @Test
    void afterAQuietStretchItRisesAtOnceToWhatTheStretchHeld() {
        found(0.6);
        assertThat(share()).isEqualTo(0.56);
        runFor(1, 0.87);
        assertThat(share()).isEqualTo(0.56);

        runFor(3, 0.87);
        assertThat(share()).isEqualTo(0.82);
    }

    @Test
    void theWorstSecondOfTheQuietStretchSaysHowHighItRises() {
        found(0.6);
        runFor(1, 1.2);
        runFor(1, 0.87);
        runFor(1, 1.2);
        runFor(1, 1.2);

        assertThat(share()).isEqualTo(0.82);
    }

    @Test
    void aFirstSecondMeasuredColdIsLeftBehindWithinSeconds() {
        found(0.36);
        assertThat(share()).isEqualTo(0.34);

        runFor(4, 1.1);

        assertThat(share()).isEqualTo(1);
    }

    @Test
    void aMachineWithRoomForOneMoreStepRisesOneStep() {
        found(0.6);
        for (int tick = 0; tick < 4 * TICKS_PER_SECOND; tick++) {
            double wanted = steadySpeed.aim(CHOSEN) / REAL_UNITS_PER_MILLISECOND;
            run(wanted, (long) (TICK_NANOS * wanted / 0.615), REAL_UNITS_PER_MILLISECOND);
        }

        assertThat(share()).isEqualTo(0.58);
    }

    @Test
    void aShortSlowStretchThatIsMadeUpForChangesNothing() {
        found(0.87);
        runFor(1, 0.87);
        for (int round = 0; round < 20; round++) {
            for (int tick = 0; tick < 20; tick++) {
                run(0.5, TICK_NANOS, REAL_UNITS_PER_MILLISECOND); // 200 ms at 0.50, 64 ms of delay
            }
            for (int tick = 0; tick < 160; tick++) {
                run(0.87, TICK_NANOS, REAL_UNITS_PER_MILLISECOND);
            }
        }

        assertThat(share()).isEqualTo(0.82);
        assertThat(changes).isEqualTo(1);
    }

    @Test
    void aBadStretchIsMadeUpForSoon() {
        found(0.87);
        runFor(3, 0.6);
        assertThat(share()).isEqualTo(0.56);
        runFor(45, 0.87);

        assertThat(share()).isEqualTo(0.82);
    }

    @Test
    void afterARiseThatDidNotHoldItWaitsTwiceAsLong() {
        found(0.6);
        runFor(4, 0.87);
        assertThat(share()).isEqualTo(0.82);
        runFor(1, 0.6);
        steadySpeed.reserveShort();
        runFor(1, 0.6);
        assertThat(share()).isEqualTo(0.56);

        runFor(5, 0.87);
        assertThat(share()).isEqualTo(0.56);
        runFor(2, 0.87);
        assertThat(share()).isEqualTo(0.82);
    }

    @Test
    void afterManyRisesThatDidNotHoldItStillTriesAgainSoon() {
        found(0.6);
        for (int round = 0; round < 8; round++) {
            runFor(14, 0.7);
            runFor(3, 0.5);
        }
        double low = share();

        runFor(14, 0.87);
        assertThat(share()).isGreaterThan(low);
    }

    @Test
    void aChipWithAnotherClockMakesItLookAgain() {
        found(0.87);
        for (int tick = 0; tick < TICKS_PER_SECOND + 1; tick++) {
            run(0.8, TICK_NANOS, 2 * REAL_UNITS_PER_MILLISECOND);
        }
        assertThat(steadySpeed.share()).isEqualTo(OptionalDouble.empty());
        assertThat(steadySpeed.aim(CHOSEN)).isInfinite();
        for (int tick = 0; tick < TICKS_PER_SECOND; tick++) {
            run(0.87, TICK_NANOS, 2 * REAL_UNITS_PER_MILLISECOND);
        }

        assertThat(share()).isEqualTo(0.82);
        assertThat(steadySpeed.aim(CHOSEN)).isBetween(16_300.0, 16_500.0);
    }

    @Test
    void theFastestOfSeveralChipsSaysWhatIsReal() {
        assertThat(SteadySpeed.samplesIn(Map.of("one", new int[3], "other", new int[5]))).isEqualTo(5);
        assertThat(SteadySpeed.samplesIn(Map.of())).isZero();
    }
}
