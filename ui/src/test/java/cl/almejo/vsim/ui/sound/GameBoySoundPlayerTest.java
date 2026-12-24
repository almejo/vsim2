package cl.almejo.vsim.ui.sound;

import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundFrame;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** The sample player: frames of the sound parts become 16-bit stereo PCM for a sink, with no audio device. */
class GameBoySoundPlayerTest {

    private static final String PART = "chip";
    private final List<byte[]> written = new ArrayList<>();
    private final AtomicReference<Listening> listening = new AtomicReference<>(Listening.FULL);

    private GameBoySoundPlayer player() {
        return new GameBoySoundPlayer(written::add, partId -> PART.equals(partId) ? listening.get() : Listening.FULL);
    }

    /** Alternating loud and quiet frames of channel 1 on both sides: something to hear. */
    private static int[] audibleFrames(int count) {
        int[] frames = new int[count];
        for (int index = 0; index < count; index++) {
            frames[index] = GameBoySoundFrame.pack(new int[] {index % 2 == 0 ? 15 : 0, 0, 0, 0}, 0x11, 7, 7);
        }
        return frames;
    }

    private static boolean silent(byte[] pcm) {
        for (byte sample : pcm) {
            if (sample != 0) {
                return false;
            }
        }
        return true;
    }

    @Test
    void everyFrameBecomesOneStereoSampleOf16Bits() {
        player().accept(Map.of(PART, audibleFrames(50)));

        assertThat(written).hasSize(1);
        assertThat(written.get(0)).hasSize(50 * 4);
        assertThat(silent(written.get(0))).isFalse();
    }

    @Test
    void aSilencedPartPlaysSilenceButKeepsTheTime() {
        listening.set(Listening.of(Map.of(GameBoySoundTypes.MUTED, true)));

        player().accept(Map.of(PART, audibleFrames(50)));

        assertThat(written.get(0)).hasSize(50 * 4);
        assertThat(silent(written.get(0))).isTrue();
    }

    @Test
    void theControlsAreReadAgainAtEveryCallSoAChangeIsHeardAtOnce() {
        GameBoySoundPlayer player = player();
        player.accept(Map.of(PART, audibleFrames(50)));
        listening.set(Listening.of(Map.of(GameBoySoundTypes.channelMuted(0), true)));
        player.accept(Map.of(PART, audibleFrames(50)));

        assertThat(silent(written.get(0))).isFalse();
        assertThat(silent(written.get(1))).isTrue();
    }

    @Test
    void anUnknownPartPlaysAtFullVolumeAndTwoPartsAreAdded() {
        int[] frames = audibleFrames(50);
        GameBoySoundPlayer player = player();
        player.accept(Map.of("other", frames));
        player.accept(Map.of("other", frames, "another", frames));

        assertThat(written.get(1)).hasSize(50 * 4);
        assertThat(maximum(written.get(1))).isGreaterThan(maximum(written.get(0)));
    }

    private static int maximum(byte[] pcm) {
        int maximum = 0;
        for (int index = 0; index + 1 < pcm.length; index += 2) {
            maximum = Math.max(maximum, Math.abs((short) (pcm[index] & 0xFF | pcm[index + 1] << 8)));
        }
        return maximum;
    }

    @Test
    void nothingToPlayWritesNothing() {
        player().accept(Map.of());

        assertThat(written).isEmpty();
    }

    @Test
    void withContinuousSoundOnNothingPlaysUntilTheSteadyShareIsKnown() {
        SteadySound waiting = new SteadySound() {
            @Override
            public boolean on() {
                return true;
            }

            @Override
            public OptionalDouble share() {
                return OptionalDouble.empty();
            }

            @Override
            public void reserveShort() {
                // not asked here
            }
        };
        GameBoySoundPlayer player = new GameBoySoundPlayer(written::add, partId -> Listening.FULL, waiting);

        player.accept(Map.of(PART, audibleFrames(5000)));

        assertThat(written).isEmpty();
    }
}
