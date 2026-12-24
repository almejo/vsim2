package cl.almejo.vsim.ui.sound;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import java.util.Optional;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Plays the Game Boy sound with {@code javax.sound.sampled} on its own daemon thread: {@link #write} only queues (the
 * caller is the simulation thread and never waits); the thread opens the line when the first chunk comes and blocks on
 * it. When the simulation makes sound faster than the line plays it, the chunks that do not fit are dropped (a gap) and
 * counted; slower, the line runs dry (a gap too). With no audio device it does nothing. The tests give it a fake line
 * and take the worker's turns.
 */
public final class JavaPcmSink implements PcmSink {

    private static final Logger LOGGER = LoggerFactory.getLogger(JavaPcmSink.class);
    private static final int BITS_PER_SAMPLE = 16;
    private static final int CHANNELS = 2;
    static final int QUEUE_CAPACITY = 64;
    /** A chunk goes to the line in slices, so that what is being written is counted only once: about 6 ms each. */
    private static final int SLICE_BYTES = 1_024;

    private final BlockingQueue<byte[]> pending = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
    private final AtomicLong droppedChunks = new AtomicLong();
    /** The bytes queued and not yet handed to the line. */
    private final AtomicLong queuedBytes = new AtomicLong();
    private final Supplier<Optional<Output>> opener;
    private final Consumer<Runnable> starter;
    private boolean started;
    private volatile Output output;
    private boolean unavailable;

    /** The line as the sink uses it; a fake one in the tests. */
    interface Output {

        /** Hands over {@code length} bytes of {@code pcm}, waiting while the line is full. */
        void write(byte[] pcm, int offset, int length);

        /** The bytes handed over and not heard yet. */
        int unheardBytes();
    }

    public JavaPcmSink() {
        this(JavaPcmSink::openLine, JavaPcmSink::startDaemon);
    }

    /** {@code opener} opens the line when the first chunk comes; {@code starter} runs the loop that feeds it. */
    JavaPcmSink(Supplier<Optional<Output>> opener, Consumer<Runnable> starter) {
        this.opener = opener;
        this.starter = starter;
    }

    @Override
    public synchronized void write(byte[] pcm) {
        if (unavailable) {
            return;
        }
        if (!started) {
            started = true;
            starter.accept(this::run);
        }
        if (pending.offer(pcm)) {
            queuedBytes.addAndGet(pcm.length);
        } else if (droppedChunks.incrementAndGet() == 1) {
            LOGGER.debug("The sound's queue is full: a chunk is dropped (heard as a gap); only the first is logged");
        }
    }

    @Override
    public int queuedFrames() {
        Output playing = output;
        long inLine = playing == null ? 0 : playing.unheardBytes();
        return (int) ((queuedBytes.get() + inLine) / BYTES_PER_SAMPLE);
    }

    private static void startDaemon(Runnable loop) {
        Thread worker = new Thread(loop, "vsim-game-boy-sound");
        worker.setDaemon(true);
        worker.start();
    }

    private void run() {
        while (true) {
            try {
                if (!play(pending.take())) {
                    return;
                }
            } catch (InterruptedException interruption) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** The chunks dropped because the queue was full. */
    long droppedChunks() {
        return droppedChunks.get();
    }

    /** Plays the next queued chunk, if there is one (the tests' turn of the worker). */
    void playNext() {
        byte[] pcm = pending.poll();
        if (pcm != null) {
            play(pcm);
        }
    }

    /** Hands {@code pcm} to the line; false when there is no device, and then nothing more is queued. */
    private boolean play(byte[] pcm) {
        if (!open()) {
            pending.clear();
            queuedBytes.set(0);
            return false;
        }
        for (int offset = 0; offset < pcm.length; offset += SLICE_BYTES) {
            int length = Math.min(SLICE_BYTES, pcm.length - offset);
            queuedBytes.addAndGet(-length); // from here on the line counts it
            output.write(pcm, offset, length);
        }
        return true;
    }

    private boolean open() {
        if (output != null) {
            return true;
        }
        Optional<Output> opened = opener.get();
        if (opened.isEmpty()) {
            markUnavailable();
            return false;
        }
        output = opened.get();
        return true;
    }

    private static Optional<Output> openLine() {
        try {
            AudioFormat format = new AudioFormat(SAMPLE_RATE, BITS_PER_SAMPLE, CHANNELS, true, false);
            SourceDataLine opened = AudioSystem.getSourceDataLine(format);
            opened.open(format);
            opened.start();
            return Optional.of(new LineOutput(opened));
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException exception) {
            LOGGER.info("No audio device: the Game Boy sound stays silent ({})", exception.toString());
            return Optional.empty();
        }
    }

    private record LineOutput(SourceDataLine line) implements Output {

        @Override
        public void write(byte[] pcm, int offset, int length) {
            line.write(pcm, offset, length);
        }

        @Override
        public int unheardBytes() {
            return line.getBufferSize() - line.available();
        }
    }

    private synchronized void markUnavailable() {
        unavailable = true;
    }
}
