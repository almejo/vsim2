package cl.almejo.vsim.ui.sound;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** What the sink counts as not heard yet, and what it drops, with a fake line and no thread. */
class JavaPcmSinkTest {

    private static final int CHUNK_BYTES = 4_000;

    /** A line that keeps everything handed to it unheard, and reads the sink's count while it is being written. */
    private static final class FakeOutput implements JavaPcmSink.Output {

        private final List<Integer> counted = new ArrayList<>();
        private JavaPcmSink sink;
        private int unheard;

        @Override
        public void write(byte[] pcm, int offset, int length) {
            unheard += length;
            counted.add(sink.queuedFrames());
        }

        @Override
        public int unheardBytes() {
            return unheard;
        }
    }

    private final FakeOutput output = new FakeOutput();
    private final JavaPcmSink sink = new JavaPcmSink(() -> Optional.of(output), loop -> { });

    JavaPcmSinkTest() {
        output.sink = sink;
    }

    @Test
    void theChunkBeingWrittenIsCountedOnce() {
        sink.write(new byte[CHUNK_BYTES]);
        sink.playNext();

        assertThat(output.counted).isNotEmpty().allMatch(frames -> frames == CHUNK_BYTES / PcmSink.BYTES_PER_SAMPLE);
        assertThat(sink.queuedFrames()).isEqualTo(CHUNK_BYTES / PcmSink.BYTES_PER_SAMPLE);
    }

    @Test
    void aChunkThatDoesNotFitIsDroppedAndCounted() {
        for (int chunk = 0; chunk < JavaPcmSink.QUEUE_CAPACITY; chunk++) {
            sink.write(new byte[CHUNK_BYTES]);
        }
        int full = sink.queuedFrames();

        sink.write(new byte[CHUNK_BYTES]);

        assertThat(sink.droppedChunks()).isEqualTo(1);
        assertThat(sink.queuedFrames()).isEqualTo(full);
    }
}
