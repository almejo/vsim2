package cl.almejo.vsim.core.computer.gameboy;

/** Where a channel's scope starts drawing, so that a steady note stands still instead of crawling. */
public final class GameBoyScope {

    private static final int MIDDLE = 8;
    private static final int LEFT_VOLUME_SHIFT = 4;
    private static final int VOLUME_MASK = 7;
    private static final float HALF_RANGE = 7.5f;
    private static final float MASTER_STEPS = 8f;

    private GameBoyScope() {
    }

    /** The same for analog levels from −1 to 1: the first rising crossing of 0. */
    public static int triggerStart(float[] scope, int shown) {
        for (int index = 1; index + shown <= scope.length; index++) {
            if (scope[index - 1] < 0 && scope[index] >= 0) {
                return index;
            }
        }
        return 0;
    }

    /**
     * The index in {@code scope} (a channel's latest outputs, oldest first) of the first rising crossing of the middle
     * level that leaves {@code shown} samples to draw after it; 0 when there is none (a silent channel, noise at a
     * steady value) or when the crossing is too late.
     */
    public static int triggerStart(byte[] scope, int shown) {
        for (int index = 1; index + shown <= scope.length; index++) {
            if (scope[index - 1] < MIDDLE && scope[index] >= MIDDLE) {
                return index;
            }
        }
        return 0;
    }

    /**
     * The whole chip's scope on one side: the four channels' latest outputs routed there (NR51), added, scaled by that
     * side's NR50 volume, from −1 to 1; {@link GameBoySound#SCOPE_LENGTH} values, oldest first. A silent chip is flat
     * at 0 (the DAC's middle, as the speaker rests).
     */
    public static float[] mixed(GameBoySound.State state, boolean left) {
        int panning = state.register(GameBoySound.NR51);
        int volume = state.register(GameBoySound.NR50) >> (left ? LEFT_VOLUME_SHIFT : 0) & VOLUME_MASK;
        float[] mixed = new float[GameBoySound.SCOPE_LENGTH];
        for (int channel = 0; channel < GameBoySoundFrame.CHANNELS; channel++) {
            boolean routed = (panning >> (left ? GameBoySoundFrame.CHANNELS : 0) + channel & 1) != 0;
            if (!routed || !state.power() || !state.isOn(channel)) {
                continue;
            }
            byte[] scope = state.scopeOf(channel);
            for (int index = 0; index < mixed.length; index++) {
                mixed[index] += (scope[index] / HALF_RANGE - 1) * (volume + 1) / MASTER_STEPS
                        / GameBoySoundFrame.CHANNELS;
            }
        }
        return mixed;
    }
}
