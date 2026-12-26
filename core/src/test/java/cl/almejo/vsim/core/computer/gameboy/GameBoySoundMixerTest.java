package cl.almejo.vsim.core.computer.gameboy;

import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * What the computer plays of the chip's frames: the channels routed to each side, scaled by NR50, by each channel's own
 * listening controls and by the part's; the chip's own frames never change.
 */
class GameBoySoundMixerTest {

    private static final int BOTH_SIDES_OF_CHANNEL_ONE = 0x11;
    private static final int FULL_VOLUME = 7;

    private static int frame(int channelOne, int routing) {
        return GameBoySoundFrame.pack(new int[] {channelOne, 0, 0, 0}, routing, FULL_VOLUME, FULL_VOLUME);
    }

    private static float[] mixTwice(GameBoySoundMixer mixer, int frame) {
        float[] stereo = new float[2];
        for (int sample = 0; sample < 5; sample++) {
            mixer.mix(frame, stereo);
        }
        return stereo;
    }

    @Test
    void aRoutedChannelMakesSoundOnItsSideOnly() {
        GameBoySoundMixer mixer = new GameBoySoundMixer(GameBoySoundMixer.Listening.FULL);
        float[] stereo = new float[2];

        mixer.mix(frame(15, 0x01), stereo);
        mixer.mix(frame(0, 0x01), stereo);

        assertThat(stereo[0]).isZero();
        assertThat(stereo[1]).isNotZero();
    }

    @Test
    void aSilencedChannelAndASilencedPartPlayNothingWhileTheFrameIsUntouched() {
        int frame = frame(15, BOTH_SIDES_OF_CHANNEL_ONE);
        Map<String, Object> channelSilenced = Map.of(GameBoySoundTypes.channelMuted(0), true);
        Map<String, Object> partSilenced = Map.of(GameBoySoundTypes.MUTED, true);

        float[] heard = new float[2];
        new GameBoySoundMixer(GameBoySoundMixer.Listening.of(channelSilenced)).mix(frame, heard);
        float[] heardWithPartSilenced = new float[2];
        new GameBoySoundMixer(GameBoySoundMixer.Listening.of(partSilenced)).mix(frame, heardWithPartSilenced);

        assertThat(heard).containsOnly(0f);
        assertThat(heardWithPartSilenced).containsOnly(0f);
        assertThat(GameBoySoundFrame.output(frame, 0)).isEqualTo(15);
    }

    @Test
    void theChannelsVolumeAndTheGeneralVolumeScaleWhatIsHeard() {
        float[] full = new float[2];
        new GameBoySoundMixer(GameBoySoundMixer.Listening.FULL).mix(frame(15, BOTH_SIDES_OF_CHANNEL_ONE), full);
        float[] half = new float[2];
        new GameBoySoundMixer(GameBoySoundMixer.Listening.of(Map.of(GameBoySoundTypes.channelVolume(0), 50)))
                .mix(frame(15, BOTH_SIDES_OF_CHANNEL_ONE), half);
        float[] quarter = new float[2];
        new GameBoySoundMixer(GameBoySoundMixer.Listening.of(Map.of(GameBoySoundTypes.channelVolume(0), 50,
                GameBoySoundTypes.VOLUME, 50))).mix(frame(15, BOTH_SIDES_OF_CHANNEL_ONE), quarter);

        assertThat(full[0]).isNotZero();
        assertThat(half[0]).isCloseTo(full[0] / 2, within(1e-6f));
        assertThat(quarter[0]).isCloseTo(full[0] / 4, within(1e-6f));
    }

    @Test
    void theMasterVolumeOfNr50ScalesTheMixAndZeroStillSounds() {
        float[] loud = new float[2];
        new GameBoySoundMixer(GameBoySoundMixer.Listening.FULL).mix(
                GameBoySoundFrame.pack(new int[] {15, 0, 0, 0}, 0x11, 7, 7), loud);
        float[] quiet = new float[2];
        new GameBoySoundMixer(GameBoySoundMixer.Listening.FULL).mix(
                GameBoySoundFrame.pack(new int[] {15, 0, 0, 0}, 0x11, 0, 0), quiet);

        assertThat(quiet[0]).isNotZero().isCloseTo(loud[0] / 8, within(1e-6f));
    }

    @Test
    void aSteadyValueFadesAwayThroughTheHighPassFilterLikeTheChipsDcRemoval() {
        GameBoySoundMixer mixer = new GameBoySoundMixer(GameBoySoundMixer.Listening.FULL);
        float[] stereo = new float[2];
        mixer.mix(frame(15, BOTH_SIDES_OF_CHANNEL_ONE), stereo);
        float first = Math.abs(stereo[0]);

        for (int sample = 0; sample < 5000; sample++) {
            mixer.mix(frame(15, BOTH_SIDES_OF_CHANNEL_ONE), stereo);
        }

        assertThat(Math.abs(stereo[0])).isLessThan(first / 100);
        assertThat(mixTwice(mixer, frame(15, BOTH_SIDES_OF_CHANNEL_ONE))[0]).isNotNaN();
    }

    @Test
    void theListeningControlsAreReadFromTheResolvedParametersAndAreClamped() {
        GameBoySoundMixer.Listening listening = GameBoySoundMixer.Listening.of(Map.of(
                GameBoySoundTypes.VOLUME, 250, GameBoySoundTypes.channelVolume(2), -4));

        assertThat(listening.volume()).isEqualTo(100);
        assertThat(listening.channelVolume(2)).isZero();
        assertThat(listening.channelVolume(1)).isEqualTo(100);
        assertThat(listening.muted()).isFalse();
        assertThat(listening.isChannelMuted(0)).isFalse();
    }

    @Test
    void theScopeStartsAtARisingCrossingSoASteadyNoteStandsStill() {
        byte[] scope = new byte[GameBoySound.SCOPE_LENGTH];
        for (int index = 0; index < scope.length; index++) {
            scope[index] = (byte) (index % 40 < 20 ? 15 : 0);
        }

        int start = GameBoyScope.triggerStart(scope, 100);

        assertThat(scope[start - 1]).isZero();
        assertThat(scope[start]).isEqualTo((byte) 15);
        assertThat(start + 100).isLessThanOrEqualTo(scope.length);
    }

    @Test
    void aScopeWithoutACrossingStartsAtTheBeginning() {
        assertThat(GameBoyScope.triggerStart(new byte[GameBoySound.SCOPE_LENGTH], 100)).isZero();
    }

    @Test
    void theWholeChipsScopeIsOnlyWhatIsRoutedToThatSide() {
        GameBoySound sound = new GameBoySound();
        sound.write(0xFF26, 0x80);
        sound.write(0xFF24, 0x77);
        sound.write(0xFF25, 0x01);
        sound.write(0xFF12, 0xF0);
        sound.write(0xFF11, 0x80);
        sound.write(0xFF13, 0x00);
        sound.write(0xFF14, 0x87);
        for (int cycle = 0; cycle < 100_000; cycle++) {
            sound.step();
        }
        GameBoySound.State state = sound.state();

        assertThat(GameBoyScope.mixed(state, true)).containsOnly(0f);
        assertThat(GameBoyScope.mixed(state, false)).isNotEqualTo(new float[GameBoySound.SCOPE_LENGTH]);
    }

    @Test
    void continuousSoundIsOnUnlessThePartSaysOff() {
        assertThat(GameBoySoundMixer.Listening.FULL.continuous()).isTrue();
        assertThat(GameBoySoundMixer.Listening.of(Map.of(GameBoySoundTypes.CONTINUOUS, false)).continuous()).isFalse();
    }

    @Test
    void continuousSoundHoldsTheSpeedOnlyWhileSomethingCanBeHeard() {
        assertThat(GameBoySoundMixer.Listening.FULL.holdsSpeed()).isTrue();
        GameBoySoundMixer.Listening muted = GameBoySoundMixer.Listening.of(Map.of(GameBoySoundTypes.MUTED, true));
        GameBoySoundMixer.Listening atZero = GameBoySoundMixer.Listening.of(Map.of(GameBoySoundTypes.VOLUME, 0));

        assertThat(muted.silent()).isTrue();
        assertThat(muted.continuous()).isTrue();
        assertThat(muted.holdsSpeed()).isFalse();
        assertThat(atZero.silent()).isTrue();
        assertThat(atZero.holdsSpeed()).isFalse();
        assertThat(GameBoySoundMixer.Listening.of(Map.of(GameBoySoundTypes.CONTINUOUS, false)).holdsSpeed())
                .isFalse();
    }

    @Test
    void fourSilencedChannelsDoNotCountAsASilentPart() {
        Map<String, Object> parameters = new HashMap<>();
        for (int channel = 0; channel < GameBoySoundFrame.CHANNELS; channel++) {
            parameters.put(GameBoySoundTypes.channelMuted(channel), true);
        }

        assertThat(GameBoySoundMixer.Listening.of(parameters).holdsSpeed()).isTrue();
    }
}
