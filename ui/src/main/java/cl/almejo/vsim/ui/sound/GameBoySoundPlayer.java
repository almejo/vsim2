package cl.almejo.vsim.ui.sound;

import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Turns the frames the sound parts made into PCM for a {@link PcmSink}: each part through its own
 * {@link GameBoySoundMixer} (the DC filter keeps its charge) with the listening controls the part has at that moment,
 * the parts added. Called on the simulation thread; the controls come from a function that only reads what the EDT
 * left for it, so a change is heard at the next call. With «Sonido continuo» on, the sum goes through a
 * {@link ContinuousSound} (stretched, from a reserve). Never touches an audio device.
 */
public final class GameBoySoundPlayer {

    private static final double FULL_SCALE = Short.MAX_VALUE;
    private static final int BYTES_PER_CHANNEL = 2;
    private static final int STEREO = 2;
    private static final int BYTE_BITS = 8;

    private final PcmSink sink;
    private final Function<String, Listening> listeningOf;
    private final Map<String, GameBoySoundMixer> mixers = new HashMap<>();
    private final Map<String, Listening> mixed = new HashMap<>();
    private final SteadySound steady;
    private final ContinuousSound continuous;

    /** {@code listeningOf} gives the controls of a part by its id in the simulation (full volume when unknown). */
    public GameBoySoundPlayer(PcmSink sink, Function<String, Listening> listeningOf) {
        this(sink, listeningOf, SteadySound.NONE);
    }

    /** As above, and with «Sonido continuo» as {@code steady} says. */
    public GameBoySoundPlayer(PcmSink sink, Function<String, Listening> listeningOf, SteadySound steady) {
        this.sink = Objects.requireNonNull(sink, "sink");
        this.listeningOf = Objects.requireNonNull(listeningOf, "listeningOf");
        this.steady = Objects.requireNonNull(steady, "steady");
        continuous = new ContinuousSound(sink, steady);
    }

    /** Plays {@code frames}, by part: the sound made since the last call, in the order it is to be heard. */
    public void accept(Map<String, int[]> frames) {
        int length = frames.values().stream().mapToInt(part -> part.length).max().orElse(0);
        if (length == 0) {
            return;
        }
        float[] sum = new float[length * STEREO];
        float[] stereo = new float[STEREO];
        for (Map.Entry<String, int[]> part : frames.entrySet()) {
            GameBoySoundMixer mixer = mixerOf(part.getKey());
            int[] partFrames = part.getValue();
            for (int index = 0; index < partFrames.length; index++) {
                mixer.mix(partFrames[index], stereo);
                sum[index * STEREO] += stereo[0];
                sum[index * STEREO + 1] += stereo[1];
            }
        }
        if (steady.on()) {
            continuous.play(sum);
        } else {
            continuous.reset();
            sink.write(pcm(sum));
        }
    }

    /** The part's mixer, made again when its controls changed (a new one starts with an empty filter). */
    private GameBoySoundMixer mixerOf(String partId) {
        Listening now = listeningOf.apply(partId);
        if (!now.equals(mixed.get(partId))) {
            mixed.put(partId, now);
            mixers.put(partId, new GameBoySoundMixer(now));
        }
        return mixers.get(partId);
    }

    static byte[] pcm(float[] samples) {
        byte[] pcm = new byte[samples.length * BYTES_PER_CHANNEL];
        for (int index = 0; index < samples.length; index++) {
            short value = (short) Math.round(Math.max(-1f, Math.min(1f, samples[index])) * FULL_SCALE);
            pcm[index * BYTES_PER_CHANNEL] = (byte) value;
            pcm[index * BYTES_PER_CHANNEL + 1] = (byte) (value >> BYTE_BITS);
        }
        return pcm;
    }
}
