package cl.almejo.vsim.ui.sound;

import java.util.Arrays;

/**
 * Plays a stereo stream slower (or a touch faster) without changing its pitch («Sonido continuo»): windows of the
 * input are added with half overlap at a steady pace in the output, while the input under them advances {@code speed}
 * times as fast; each window's start is searched near its nominal place for the one most like what naturally follows
 * the last window, so the waves join without a click. Works as a stream: it keeps only the input it may still need.
 * At speed 1 nothing is searched: each window is the one that follows the last, also right after another speed, so the
 * sound passes unchanged. Not thread-safe: one caller.
 */
public final class SoundStretch {

    /** The fastest it plays: the correction of the reserve asks for little more than 1. */
    private static final double MOST_SPEED = 2;
    private static final int STEREO = 2;
    private static final int COMPARED_EVERY = 2;
    private static final double NO_ENERGY = 1e-9;

    private final int window;
    private final int hop;
    private final int search;
    private final float[] weights;
    private final float[] tail;
    private float[] input = new float[0];
    /** The first input frame still kept, counted from the start of the stream. */
    private long keptFrom;
    private long inputFrames;
    private double nominal;
    private long previousStart = -1;
    private double speed = 1;

    /** {@code window} frames per window (even), searched within ±{@code search} frames. */
    public SoundStretch(int window, int search) {
        if (window <= 0 || window % 2 != 0 || search < 0) {
            throw new IllegalArgumentException("window " + window + ", search " + search);
        }
        this.window = window;
        this.hop = window / 2;
        this.search = search;
        weights = new float[window];
        for (int index = 0; index < window; index++) {
            weights[index] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * index / window));
        }
        tail = new float[hop * STEREO];
    }

    /** How fast it plays from the next window on, 1 being as it comes: above 0, at most 2. */
    public void setSpeed(double speed) {
        if (!(speed > 0 && speed <= MOST_SPEED)) {
            throw new IllegalArgumentException("speed " + speed);
        }
        this.speed = speed;
    }

    /** Adds {@code stereo} (interleaved) and returns the output ready now, interleaved too; maybe empty. */
    public float[] stretch(float[] stereo) {
        append(stereo);
        float[] output = new float[0];
        int size = 0;
        while (true) {
            boolean first = previousStart < 0;
            if (!first && speed == 1) {
                nominal = previousStart + hop; // what follows the last window, whatever speed it was found at
            }
            long center = Math.round(nominal);
            boolean searched = !first && speed != 1;
            if (center + (searched ? search : 0) + window > inputFrames) {
                break;
            }
            long start = searched ? bestStart(center) : center;
            if (size + hop * STEREO > output.length) {
                output = Arrays.copyOf(output, Math.max(output.length * 2, size + hop * STEREO));
            }
            addWindow(start, output, size);
            size += hop * STEREO;
            previousStart = start;
            nominal += hop * speed;
        }
        forgetUnneeded();
        return size == output.length ? output : Arrays.copyOf(output, size);
    }

    /** The input frames kept now (for tests: it must not grow with the stream). */
    int keptFrames() {
        return (int) (inputFrames - keptFrom);
    }

    private void addWindow(long start, float[] output, int at) {
        int offset = (int) (start - keptFrom) * STEREO;
        for (int index = 0; index < hop * STEREO; index++) {
            output[at + index] = tail[index] + input[offset + index] * weights[index / STEREO];
        }
        for (int index = 0; index < hop * STEREO; index++) {
            tail[index] = input[offset + hop * STEREO + index] * weights[hop + index / STEREO];
        }
    }

    /** The start within ±search of {@code center} whose first half is most like what follows the last window. */
    private long bestStart(long center) {
        long natural = previousStart + hop;
        long from = Math.max(keptFrom, center - search);
        long best = center;
        double bestScore = Double.NEGATIVE_INFINITY;
        int wanted = (int) (natural - keptFrom) * STEREO;
        for (long candidate = from; candidate <= center + search; candidate++) {
            int offered = (int) (candidate - keptFrom) * STEREO;
            double cross = 0;
            double energy = NO_ENERGY;
            for (int index = 0; index < hop * STEREO; index += COMPARED_EVERY * STEREO) {
                float wantedValue = input[wanted + index] + input[wanted + index + 1];
                float offeredValue = input[offered + index] + input[offered + index + 1];
                cross += wantedValue * offeredValue;
                energy += offeredValue * offeredValue;
            }
            double score = cross / Math.sqrt(energy);
            if (score > bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private void append(float[] stereo) {
        int keptValues = keptFrames() * STEREO;
        if (keptValues + stereo.length > input.length) {
            input = Arrays.copyOf(input, Math.max(input.length * 2, keptValues + stereo.length));
        }
        System.arraycopy(stereo, 0, input, keptValues, stereo.length);
        inputFrames += stereo.length / STEREO;
    }

    /** Drops the input before both the next search's first candidate and what follows the last window. */
    private void forgetUnneeded() {
        long needed = Math.round(nominal) - search;
        if (previousStart >= 0) {
            needed = Math.min(needed, previousStart + hop);
        }
        needed = Math.min(Math.max(needed, keptFrom), inputFrames);
        int dropped = (int) (needed - keptFrom);
        if (dropped > 0) {
            System.arraycopy(input, dropped * STEREO, input, 0, (keptFrames() - dropped) * STEREO);
            keptFrom = needed;
        }
    }
}
