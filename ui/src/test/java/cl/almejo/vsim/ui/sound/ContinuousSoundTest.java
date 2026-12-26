package cl.almejo.vsim.ui.sound;

import org.junit.jupiter.api.Test;

import java.util.OptionalDouble;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Sonido continuo» against a line simulated on a fake clock: it plays 44 100 frames a second of real time, and the
 * simulation makes its sound at {@code actual} times real speed in chunks.
 */
class ContinuousSoundTest {

    private static final int RATE = PcmSink.SAMPLE_RATE;
    private static final int CHUNK = 735;

    /** A line that plays on a fake clock and counts the frames it had nothing to play. */
    private static final class FakeLine implements PcmSink {

        private double queued;
        private double dryFrames;
        private long writtenFrames;
        private boolean started;

        @Override
        public void write(byte[] pcm) {
            queued += pcm.length / (double) BYTES_PER_SAMPLE;
            writtenFrames += pcm.length / BYTES_PER_SAMPLE;
            started = true;
        }

        @Override
        public int queuedFrames() {
            return (int) queued;
        }

        void play(double seconds) {
            double frames = seconds * RATE;
            if (started && frames > queued) {
                dryFrames += frames - queued;
            }
            queued = Math.max(0, queued - frames);
        }
    }

    private static final class FakeSteady implements SteadySound {

        private OptionalDouble share = OptionalDouble.empty();
        private int shortTold;

        @Override
        public boolean on() {
            return true;
        }

        @Override
        public OptionalDouble share() {
            return share;
        }

        @Override
        public void reserveShort() {
            shortTold++;
        }
    }

    private final FakeLine line = new FakeLine();
    private final FakeSteady steady = new FakeSteady();
    private final ContinuousSound sound = new ContinuousSound(line, steady);
    private long madeFrames;

    private float[] chunk() {
        float[] stereo = new float[CHUNK * 2];
        for (int frame = 0; frame < CHUNK; frame++) {
            float value = (float) (0.4 * Math.sin(2 * Math.PI * 440 * (madeFrames + frame) / RATE));
            stereo[frame * 2] = value;
            stereo[frame * 2 + 1] = value;
        }
        madeFrames += CHUNK;
        return stereo;
    }

    /** Runs {@code seconds} of real time with the simulation making sound at {@code actual} times real speed. */
    private void run(double seconds, double actual) {
        double chunkSeconds = CHUNK / (RATE * actual);
        for (double time = 0; time < seconds; time += chunkSeconds) {
            sound.play(chunk());
            line.play(chunkSeconds);
        }
    }

    @Test
    void itStaysSilentUntilTheShareIsKnown() {
        run(1, 0.8);

        assertThat(line.writtenFrames).isZero();
    }

    @Test
    void atAHeldShareTheLineNeverRunsDryOnceTheReserveIsFull() {
        steady.share = OptionalDouble.of(0.75);

        run(20, 0.75);

        assertThat(line.dryFrames).isZero();
        assertThat(steady.shortTold).isZero();
        assertThat(line.writtenFrames).isGreaterThan((long) (19.5 * RATE));
    }

    @Test
    void theReserveStaysNearItsMarkWhenTheSimulationDriftsALittle() {
        steady.share = OptionalDouble.of(0.75);

        run(30, 0.75 * 1.01);

        assertThat(line.dryFrames).isZero();
        assertThat(line.queued).isBetween(ContinuousSound.RESERVE_FRAMES * 0.3, ContinuousSound.RESERVE_FRAMES * 2.0);
    }

    @Test
    void atFullShareASlowSoundCardDoesNotLetTheReserveGrow() {
        steady.share = OptionalDouble.of(1);

        run(60, 1.01);

        assertThat(line.dryFrames).isZero();
        assertThat(line.queued).isLessThan(ContinuousSound.RESERVE_FRAMES * 2.0);
    }

    @Test
    void whenTheSimulationFallsBehindTheShareTheSimulationIsTold() {
        steady.share = OptionalDouble.of(0.75);
        run(2, 0.75);

        run(5, 0.6);

        assertThat(steady.shortTold).isPositive();
    }

    @Test
    void anEmptyShareAgainStartsAfresh() {
        steady.share = OptionalDouble.of(0.75);
        run(2, 0.75);
        long written = line.writtenFrames;

        steady.share = OptionalDouble.empty();
        run(1, 0.75);

        assertThat(line.writtenFrames).isEqualTo(written);
    }

    @Test
    void oneShortageIsToldOnceUntilTheReserveRecovers() {
        steady.share = OptionalDouble.of(0.75);
        run(2, 0.75);

        run(1.1, 0.6); // 220 of the 250 ms are spent: under the short mark
        int toldOnce = steady.shortTold;
        run(0.1, 0.6);

        assertThat(toldOnce).isEqualTo(1);
        assertThat(steady.shortTold).isEqualTo(1);
    }

    @Test
    void aReserveFoundEmptyAfterAStallOnlyFillsAgain() {
        steady.share = OptionalDouble.of(0.75);
        run(2, 0.75);

        line.play(1);
        run(2, 0.75);

        assertThat(steady.shortTold).isZero();
        assertThat(line.queued).isGreaterThan(ContinuousSound.SHORT_FRAMES);
    }
}
