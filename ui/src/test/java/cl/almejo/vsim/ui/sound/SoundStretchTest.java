package cl.almejo.vsim.ui.sound;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SoundStretchTest {

    private static final int RATE = PcmSink.SAMPLE_RATE;
    private static final int WINDOW = 1024;
    private static final int SEARCH = 256;
    private static final int CHUNK = 735;

    /** A stereo square wave of {@code frequency} Hz, {@code seconds} long, the same on both sides. */
    private static float[] square(double frequency, double seconds) {
        int frames = (int) (seconds * RATE);
        float[] stereo = new float[frames * 2];
        for (int frame = 0; frame < frames; frame++) {
            float value = (frame * frequency / RATE) % 1 < 0.5 ? 0.5f : -0.5f;
            stereo[frame * 2] = value;
            stereo[frame * 2 + 1] = value;
        }
        return stereo;
    }

    private static float[] inChunks(SoundStretch stretch, float[] stereo, int chunkFrames) {
        float[] output = new float[0];
        for (int from = 0; from < stereo.length; from += chunkFrames * 2) {
            float[] chunk = Arrays.copyOfRange(stereo, from, Math.min(stereo.length, from + chunkFrames * 2));
            float[] made = stretch.stretch(chunk);
            int size = output.length;
            output = Arrays.copyOf(output, size + made.length);
            System.arraycopy(made, 0, output, size, made.length);
        }
        return output;
    }

    /** The frequency of a stereo square wave, from its rising crossings of zero on the left side. */
    private static double frequencyOf(float[] stereo, int skipFrames) {
        int first = -1;
        int last = -1;
        int crossings = 0;
        for (int frame = skipFrames + 1; frame < stereo.length / 2; frame++) {
            if (stereo[(frame - 1) * 2] < 0 && stereo[frame * 2] >= 0) {
                if (first < 0) {
                    first = frame;
                } else {
                    crossings++;
                }
                last = frame;
            }
        }
        return crossings * (double) RATE / (last - first);
    }

    @Test
    void aSlowedSquareWaveKeepsItsPitch() {
        for (double frequency : new double[] {110, 440, 1046.5}) {
            SoundStretch stretch = new SoundStretch(WINDOW, SEARCH);
            stretch.setSpeed(0.75);
            float[] output = inChunks(stretch, square(frequency, 2), CHUNK);
            assertThat(frequencyOf(output, WINDOW)).as("%s Hz", frequency)
                    .isCloseTo(frequency, within(frequency / 100));
        }
    }

    @Test
    void theOutputLastsTheInputOverTheSpeed() {
        SoundStretch stretch = new SoundStretch(WINDOW, SEARCH);
        stretch.setSpeed(0.75);
        float[] output = inChunks(stretch, square(440, 3), CHUNK);
        double expectedFrames = 3 * RATE / 0.75;
        assertThat(output.length / 2.0).isCloseTo(expectedFrames, within(2.0 * (WINDOW + SEARCH) / 0.75));
    }

    @Test
    void chunkSizeDoesNotChangeTheSound() {
        float[] input = square(440, 1);
        SoundStretch whole = new SoundStretch(WINDOW, SEARCH);
        whole.setSpeed(0.8);
        SoundStretch pieces = new SoundStretch(WINDOW, SEARCH);
        pieces.setSpeed(0.8);
        float[] fromWhole = whole.stretch(input);
        float[] fromPieces = inChunks(pieces, input, 97);
        assertThat(fromPieces).containsExactly(fromWhole);
    }

    @Test
    void atFullSpeedTheSoundPassesUnchangedAfterTheFirstHalfWindow() {
        SoundStretch stretch = new SoundStretch(WINDOW, SEARCH);
        float[] input = square(440, 1);
        float[] output = inChunks(stretch, input, CHUNK);
        assertThat(output.length).isGreaterThan(input.length - 2 * WINDOW * 2);
        for (int index = WINDOW; index < output.length; index++) {
            assertThat(output[index]).as("sample %d", index).isCloseTo(input[index], within(1e-5f));
        }
    }

    @Test
    void theSpeedCanChangeWhileItPlays() {
        SoundStretch stretch = new SoundStretch(WINDOW, SEARCH);
        stretch.setSpeed(0.8);
        float[] first = inChunks(stretch, square(440, 1), CHUNK);
        stretch.setSpeed(0.6);
        float[] second = inChunks(stretch, square(440, 1), CHUNK);
        assertThat(second.length).isGreaterThan(first.length);
        assertThat(frequencyOf(second, WINDOW)).isCloseTo(440, within(4.4));
    }

    @Test
    void theInputItNoLongerNeedsIsLetGo() {
        SoundStretch stretch = new SoundStretch(WINDOW, SEARCH);
        stretch.setSpeed(0.7);
        inChunks(stretch, square(440, 10), CHUNK);
        assertThat(stretch.keptFrames()).isLessThan(4 * (WINDOW + SEARCH));
    }

    @Test
    void goingBackToFullSpeedContinuesTheLastWindowWithoutAJump() {
        float step = 1e-5f;
        float[] ramp = new float[2 * RATE];
        for (int frame = 0; frame < RATE; frame++) {
            ramp[frame * 2] = frame * step;
            ramp[frame * 2 + 1] = frame * step;
        }
        SoundStretch stretch = new SoundStretch(WINDOW, SEARCH);
        stretch.setSpeed(0.9);
        float[] slowed = stretch.stretch(Arrays.copyOf(ramp, RATE));
        stretch.setSpeed(1);
        float[] full = stretch.stretch(Arrays.copyOfRange(ramp, RATE, 2 * RATE));

        float previous = slowed[slowed.length - 2];
        assertThat(full.length).isGreaterThan(RATE / 2);
        for (int index = 0; index < full.length; index += 2) {
            assertThat(full[index] - previous).as("frame %d", index / 2).isCloseTo(step, within(step / 2));
            previous = full[index];
        }
    }
}
