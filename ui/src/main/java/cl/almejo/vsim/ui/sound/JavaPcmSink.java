package cl.almejo.vsim.ui.sound;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

/**
 * Plays the Game Boy sound with {@code javax.sound.sampled} on its own daemon thread: {@link #write} only queues (the
 * caller is the simulation thread and never waits); the thread opens the line when the first chunk comes and blocks on
 * it. When the simulation makes sound faster than the line plays it, the chunks that do not fit are dropped (a gap);
 * slower, the line runs dry (a gap too). With no audio device it does nothing. Never built in tests.
 */
public final class JavaPcmSink implements PcmSink {

    private static final Logger LOGGER = LoggerFactory.getLogger(JavaPcmSink.class);
    private static final int BITS_PER_SAMPLE = 16;
    private static final int CHANNELS = 2;
    private static final int QUEUE_CAPACITY = 64;

    private final BlockingQueue<byte[]> pending = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
    private Thread worker;
    private SourceDataLine line;
    private boolean unavailable;

    @Override
    public synchronized void write(byte[] pcm) {
        if (unavailable) {
            return;
        }
        if (worker == null) {
            worker = new Thread(this::run, "vsim-game-boy-sound");
            worker.setDaemon(true);
            worker.start();
        }
        pending.offer(pcm);
    }

    private void run() {
        while (true) {
            try {
                byte[] pcm = pending.take();
                if (!open()) {
                    pending.clear();
                    return;
                }
                line.write(pcm, 0, pcm.length);
            } catch (InterruptedException interruption) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private boolean open() {
        if (line != null) {
            return true;
        }
        try {
            AudioFormat format = new AudioFormat(SAMPLE_RATE, BITS_PER_SAMPLE, CHANNELS, true, false);
            SourceDataLine opened = AudioSystem.getSourceDataLine(format);
            opened.open(format);
            opened.start();
            line = opened;
            return true;
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException exception) {
            LOGGER.info("No audio device: the Game Boy sound stays silent ({})", exception.toString());
            markUnavailable();
            return false;
        }
    }

    private synchronized void markUnavailable() {
        unavailable = true;
    }
}
