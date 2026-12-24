package cl.almejo.vsim.ui.sound;

import java.awt.GraphicsEnvironment;

/** Chooses the Game Boy sound's sink: the sound card unless the environment is headless. */
public final class PcmSinks {

    private PcmSinks() {
    }

    /** One real sink for the application, or one that drops everything in a headless run. */
    public static PcmSink forEnvironment() {
        return GraphicsEnvironment.isHeadless() ? pcm -> { } : new JavaPcmSink();
    }
}
