package cl.almejo.vsim.ui.sound;

import java.util.Arrays;
import java.util.OptionalDouble;

/**
 * The sound of «Sonido continuo»: stretched by the steady share of real speed so it lasts as long as it takes to make,
 * and played from a reserve of about 250 ms so the line never runs dry. It stays silent until the share is known,
 * then holds back the first sound until the reserve is full. A small correction of the stretch (at most 2 %, the pitch
 * does not change) keeps the reserve at its mark; when it runs short anyway the simulation is told, once each time it
 * falls under the short mark (again only after it was back over half). Found empty without having been short first (a
 * pause, one long stall), it only fills again: that is no sign the machine cannot hold the speed. It never invents
 * sound: when the reserve empties, a gap is heard and the reserve fills again. Used on the simulation thread only.
 */
final class ContinuousSound {

    static final int WINDOW = 1024;
    static final int SEARCH = 256;
    /** About 250 ms of sound: as long as the delay the steady speed makes up for later. */
    static final int RESERVE_FRAMES = PcmSink.SAMPLE_RATE / 4;
    static final int SHORT_FRAMES = RESERVE_FRAMES / 4;
    static final int RECOVERED_FRAMES = RESERVE_FRAMES / 2;
    static final double MOST_CORRECTION = 0.02;
    private static final int STEREO = 2;

    private final PcmSink sink;
    private final SteadySound steady;
    private SoundStretch stretch = new SoundStretch(WINDOW, SEARCH);
    private float[] held = new float[0];
    private boolean full;
    private boolean shortTold;

    ContinuousSound(PcmSink sink, SteadySound steady) {
        this.sink = sink;
        this.steady = steady;
    }

    /** Plays {@code stereo}, the sound made since the last call (interleaved, from -1 to 1). */
    void play(float[] stereo) {
        OptionalDouble share = steady.share();
        if (share.isEmpty()) {
            reset();
            return;
        }
        int queued = sink.queuedFrames();
        double correction = 1;
        if (full && queued >= 0) {
            if (queued == 0) {
                full = false;
            } else if (queued < SHORT_FRAMES && !shortTold) {
                shortTold = true;
                steady.reserveShort();
            } else if (queued > RECOVERED_FRAMES) {
                shortTold = false;
            }
            correction = Math.clamp(1 + MOST_CORRECTION * (queued - RESERVE_FRAMES) / RESERVE_FRAMES,
                    1 - MOST_CORRECTION, 1 + MOST_CORRECTION);
        }
        // above 1 at a full share: a sound card slower than the system clock would grow the reserve without end
        stretch.setSpeed(share.getAsDouble() * correction);
        float[] made = stretch.stretch(stereo);
        if (full) {
            write(made);
            return;
        }
        int size = held.length;
        held = Arrays.copyOf(held, size + made.length);
        System.arraycopy(made, 0, held, size, made.length);
        if (held.length / STEREO + Math.max(queued, 0) >= RESERVE_FRAMES) {
            full = true;
            write(held);
            held = new float[0];
        }
    }

    /** Forgets what it was stretching and holding: the next sound starts afresh. */
    void reset() {
        stretch = new SoundStretch(WINDOW, SEARCH);
        held = new float[0];
        full = false;
        shortTold = false;
    }

    private void write(float[] stereo) {
        if (stereo.length > 0) {
            sink.write(GameBoySoundPlayer.pcm(stereo));
        }
    }
}
