package cl.almejo.vsim.core.computer.gameboy;

/**
 * One sample of the sound chip's mix, packed in an int so that a second of sound is 172 KB: the four channels' digital
 * outputs (4 bits each, channel 1 lowest), which of them go to each side (NR51 with the channels whose DAC is off left
 * out: a silent DAC adds nothing) and NR50's two volumes. The listener scales and adds them (a channel's own volume,
 * the part's mute), so what the computer plays never changes what the chip does.
 */
public final class GameBoySoundFrame {

    /** The four channels: two pulses, the wave and the noise. */
    public static final int CHANNELS = 4;
    private static final int NIBBLE = 0x0F;
    private static final int NIBBLE_BITS = 4;
    private static final int ROUTING_SHIFT = CHANNELS * NIBBLE_BITS;
    private static final int ROUTING_MASK = 0xFF;
    private static final int LEFT_SHIFT = ROUTING_SHIFT + 8;
    private static final int RIGHT_SHIFT = LEFT_SHIFT + 3;
    private static final int VOLUME_MASK = 0x07;

    private GameBoySoundFrame() {
    }

    /** The frame of {@code outputs} (0–15 per channel), {@code routing} (bits 0–3 right, 4–7 left) and the volumes. */
    public static int pack(int[] outputs, int routing, int leftVolume, int rightVolume) {
        int frame = (routing & ROUTING_MASK) << ROUTING_SHIFT | (leftVolume & VOLUME_MASK) << LEFT_SHIFT
                | (rightVolume & VOLUME_MASK) << RIGHT_SHIFT;
        for (int channel = 0; channel < CHANNELS; channel++) {
            frame |= (outputs[channel] & NIBBLE) << channel * NIBBLE_BITS;
        }
        return frame;
    }

    /** The digital output (0–15) of {@code channel}, 0 to 3. */
    public static int output(int frame, int channel) {
        return frame >> channel * NIBBLE_BITS & NIBBLE;
    }

    /** Bits 0–3: channels 1–4 go to the right; bits 4–7: to the left. */
    public static int routing(int frame) {
        return frame >> ROUTING_SHIFT & ROUTING_MASK;
    }

    /** NR50's left volume, 0–7 (0 sounds as 1 and 7 as 8). */
    public static int leftVolume(int frame) {
        return frame >> LEFT_SHIFT & VOLUME_MASK;
    }

    /** NR50's right volume, 0–7. */
    public static int rightVolume(int frame) {
        return frame >> RIGHT_SHIFT & VOLUME_MASK;
    }
}
