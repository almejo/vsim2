package cl.almejo.vsim.ui.sound;

/**
 * Where the Game Boy sound goes: 16-bit little-endian stereo PCM at 44 100 Hz. Implementations never block the caller
 * (it is the simulation thread) and never fail when there is no device.
 */
@FunctionalInterface
public interface PcmSink {

    /** The rate the samples are made at. */
    int SAMPLE_RATE = 44_100;
    /** A stereo sample of 16 bits. */
    int BYTES_PER_SAMPLE = 4;

    void write(byte[] pcm);

    /** The frames written and not heard yet (queued and in the line), or -1 when this sink cannot tell. */
    default int queuedFrames() {
        return -1;
    }
}
