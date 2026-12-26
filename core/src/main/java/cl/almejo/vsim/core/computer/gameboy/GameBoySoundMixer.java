package cl.almejo.vsim.core.computer.gameboy;

import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What the computer plays of the chip's {@link GameBoySoundFrame}s: each channel's digital output (0–15) becomes an
 * analog value from −1 to 1, the channels routed to a side are added, and the sum is scaled by NR50's volume (0 counts
 * as 1, 7 as 8), by the channel's own listening volume and by the part's. The chip's DC removal follows (a high-pass
 * filter), so a channel that sits at a steady value fades instead of humming. A silenced channel or part adds nothing.
 * It scales only what is heard: the frames, the registers and the scopes are not touched. One mixer per part, because
 * the filter keeps its charge; deterministic.
 */
public final class GameBoySoundMixer {

    /**
     * The listening controls of a part: whether it sounds at all, its general volume (0–100 %) and each channel's
     * switch and volume (0–100 %). They are parameters of the part, saved with the circuit.
     */
    public record Listening(boolean muted, int volume, List<Boolean> channelMuted, List<Integer> channelVolumes,
                            boolean continuous) {

        /** Everything sounding at full volume: the parts' defaults. */
        public static final Listening FULL = of(Map.of());

        public Listening {
            channelMuted = List.copyOf(channelMuted);
            channelVolumes = List.copyOf(channelVolumes);
        }

        /** The controls {@code parameters} hold (the rest at its default); volumes are clamped to 0–100. */
        public static Listening of(Map<String, Object> parameters) {
            List<Boolean> muted = new ArrayList<>();
            List<Integer> volumes = new ArrayList<>();
            for (int channel = 0; channel < GameBoySoundFrame.CHANNELS; channel++) {
                muted.add(Boolean.TRUE.equals(parameters.get(GameBoySoundTypes.channelMuted(channel))));
                volumes.add(clampedVolume(parameters.get(GameBoySoundTypes.channelVolume(channel))));
            }
            return new Listening(Boolean.TRUE.equals(parameters.get(GameBoySoundTypes.MUTED)),
                    clampedVolume(parameters.get(GameBoySoundTypes.VOLUME)), muted, volumes,
                    !Boolean.FALSE.equals(parameters.get(GameBoySoundTypes.CONTINUOUS)));
        }

        private static int clampedVolume(Object value) {
            int volume = value instanceof Number number ? number.intValue() : GameBoySoundTypes.MAXIMUM_VOLUME;
            return Math.max(0, Math.min(GameBoySoundTypes.MAXIMUM_VOLUME, volume));
        }

        /** Nothing of the part can be heard: silenced as a whole or at volume 0 (four silent channels do not count). */
        public boolean silent() {
            return muted || volume == 0;
        }

        /** «Sonido continuo» holds the speed: it is on and something can be heard; a silent part leaves it waiting. */
        public boolean holdsSpeed() {
            return continuous && !silent();
        }

        public boolean isChannelMuted(int channel) {
            return channelMuted.get(channel);
        }

        public int channelVolume(int channel) {
            return channelVolumes.get(channel);
        }
    }

    private static final float HALF_RANGE = 7.5f;
    private static final float MASTER_STEPS = 8f;
    private static final float PERCENT = 100f;
    /** The chip's charge factor is 0.999958 at 4 194 304 Hz; at 44 100 Hz that is 0.999958 ^ (4 194 304 ÷ 44 100). */
    private static final float HIGH_PASS_CHARGE = 0.996f;
    private static final int LEFT_SHIFT = 4;

    private final Listening listening;
    private final float[] charge = new float[2];

    public GameBoySoundMixer(Listening listening) {
        this.listening = listening;
    }

    /** Mixes {@code frame} into {@code stereo}: left in element 0, right in element 1, each within −1 to 1. */
    public void mix(int frame, float[] stereo) {
        if (listening.muted()) {
            stereo[0] = 0;
            stereo[1] = 0;
            return;
        }
        int routing = GameBoySoundFrame.routing(frame);
        float left = 0;
        float right = 0;
        for (int channel = 0; channel < GameBoySoundFrame.CHANNELS; channel++) {
            float heard = listening.isChannelMuted(channel) ? 0 : analog(frame, channel)
                    * listening.channelVolume(channel) / PERCENT;
            left += (routing >> LEFT_SHIFT + channel & 1) * heard;
            right += (routing >> channel & 1) * heard;
        }
        float general = listening.volume() / PERCENT / GameBoySoundFrame.CHANNELS;
        stereo[0] = highPass(0, left * (GameBoySoundFrame.leftVolume(frame) + 1) / MASTER_STEPS * general);
        stereo[1] = highPass(1, right * (GameBoySoundFrame.rightVolume(frame) + 1) / MASTER_STEPS * general);
    }

    /** The DAC: digital 0 to 15 onto +1 to −1 (the slope is negative on the chip; the sign is no matter to the ear). */
    private static float analog(int frame, int channel) {
        return GameBoySoundFrame.output(frame, channel) / HALF_RANGE - 1;
    }

    private float highPass(int side, float input) {
        float output = input - charge[side];
        charge[side] = input - output * HIGH_PASS_CHARGE;
        return output;
    }
}
