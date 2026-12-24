package cl.almejo.vsim.core.computer.gameboy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The sound chip, one machine cycle at a time: registers, the four channels, the frame sequencer and the mix. */
class GameBoySoundTest {

    private static final int NR10 = 0xFF10;
    private static final int NR11 = 0xFF11;
    private static final int NR12 = 0xFF12;
    private static final int NR13 = 0xFF13;
    private static final int NR14 = 0xFF14;
    private static final int NR21 = 0xFF16;
    private static final int NR22 = 0xFF17;
    private static final int NR23 = 0xFF18;
    private static final int NR24 = 0xFF19;
    private static final int NR30 = 0xFF1A;
    private static final int NR32 = 0xFF1C;
    private static final int NR33 = 0xFF1D;
    private static final int NR34 = 0xFF1E;
    private static final int NR42 = 0xFF21;
    private static final int NR43 = 0xFF22;
    private static final int NR44 = 0xFF23;
    private static final int NR50 = 0xFF24;
    private static final int NR51 = 0xFF25;
    private static final int NR52 = 0xFF26;
    private static final int WAVE_RAM = 0xFF30;
    private static final int PULSE_ONE = 0;
    private static final int PULSE_TWO = 1;
    private static final int WAVE = 2;
    private static final int NOISE = 3;
    private static final int CYCLES_PER_SECOND = 1_048_576;
    private static final int SAMPLES_PER_SECOND = 44_100;
    private static final int TRIGGER = 0x80;
    private static final int LENGTH_ENABLE = 0x40;

    private final GameBoySound sound = new GameBoySound();

    @BeforeEach
    void powerOn() {
        sound.reset();
        sound.write(NR52, 0x80);
    }

    private void cycles(int count) {
        for (int index = 0; index < count; index++) {
            sound.step();
        }
    }

    private void frameTicks(int count) {
        for (int index = 0; index < count; index++) {
            sound.divFell();
        }
    }

    /** A pulse channel one: duty, volume 15 held, the period and the trigger. */
    private void playPulseOne(int duty, int period) {
        sound.write(NR11, duty << 6);
        sound.write(NR12, 0xF0);
        sound.write(NR13, period & 0xFF);
        sound.write(NR14, TRIGGER | period >> 8);
    }

    private void playNoise(int polynomial) {
        sound.write(NR42, 0xF0);
        sound.write(NR43, polynomial);
        sound.write(NR44, TRIGGER);
    }

    private List<Integer> outputsEveryCycle(int channel, int count) {
        List<Integer> outputs = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            sound.step();
            outputs.add(sound.channelOutput(channel));
        }
        return outputs;
    }

    @Test
    void registersReadBackWithTheirUnusedAndWriteOnlyBitsAsOnes() {
        sound.write(NR11, 0x40);
        sound.write(NR12, 0xF3);
        sound.write(NR13, 0x12);
        sound.write(NR14, 0x07);
        sound.write(NR50, 0x77);
        sound.write(NR51, 0xA5);

        assertThat(sound.read(NR11)).isEqualTo(0x7F);
        assertThat(sound.read(NR12)).isEqualTo(0xF3);
        assertThat(sound.read(NR13)).isEqualTo(0xFF);
        assertThat(sound.read(NR14)).isEqualTo(0xBF);
        assertThat(sound.read(NR10)).isEqualTo(0x80);
        assertThat(sound.read(NR50)).isEqualTo(0x77);
        assertThat(sound.read(NR51)).isEqualTo(0xA5);
        assertThat(sound.read(0xFF27)).isEqualTo(0xFF);
    }

    @Test
    void nr52ReadsPowerAndTheChannelFlagsAndIgnoresWritesToTheFlags() {
        assertThat(sound.read(NR52)).isEqualTo(0xF0);
        playPulseOne(2, 0x740);

        assertThat(sound.read(NR52)).isEqualTo(0xF1);
        sound.write(NR52, 0x8F);
        assertThat(sound.read(NR52)).isEqualTo(0xF1);
    }

    @Test
    void turningThePowerOffClearsTheRegistersAndMakesThemReadOnlyButKeepsWaveRam() {
        sound.write(WAVE_RAM, 0xAB);
        sound.write(NR50, 0x77);
        playPulseOne(2, 0x740);

        sound.write(NR52, 0x00);

        assertThat(sound.read(NR50)).isZero();
        assertThat(sound.read(NR12)).isZero();
        assertThat(sound.read(NR52)).isEqualTo(0x70);
        assertThat(sound.read(WAVE_RAM)).isEqualTo(0xAB);
        sound.write(NR50, 0x55);
        assertThat(sound.read(NR50)).isZero();
        sound.write(WAVE_RAM, 0xCD);
        assertThat(sound.read(WAVE_RAM)).isEqualTo(0xCD);
        assertThat(sound.channelOutput(PULSE_ONE)).isZero();
    }

    @Test
    void aPulseWithPeriod740SoundsAt682Point67Hertz() {
        playPulseOne(2, 0x740);

        cycles(8 * 192);
        int risingEdges = 0;
        int previous = sound.channelOutput(PULSE_ONE);
        for (int index = 0; index < CYCLES_PER_SECOND; index++) {
            sound.step();
            int output = sound.channelOutput(PULSE_ONE);
            if (output > 0 && previous == 0) {
                risingEdges++;
            }
            previous = output;
        }

        assertThat(risingEdges).isBetween(682, 683);
    }

    @Test
    void theDutyCyclesHaveTheirPatterns() {
        int[] expectedPatterns = {0b00000001, 0b10000001, 0b10000111, 0b01111110};
        for (int duty = 0; duty < expectedPatterns.length; duty++) {
            sound.reset();
            sound.write(NR52, 0x80);
            playPulseOne(duty, 0x7FF);
            List<Integer> outputs = outputsEveryCycle(PULSE_ONE, 16);
            assertThat(isRotationOf(outputs.subList(0, 8), expectedPatterns[duty]))
                    .as("duty %d: %s", duty, outputs).isTrue();
            assertThat(outputs.subList(8, 16)).isEqualTo(outputs.subList(0, 8));
        }
    }

    private static boolean isRotationOf(List<Integer> steps, int pattern) {
        for (int rotation = 0; rotation < steps.size(); rotation++) {
            boolean same = true;
            for (int step = 0; step < steps.size(); step++) {
                int expected = pattern >> 7 - (step + rotation) % steps.size() & 1;
                same &= (steps.get(step) > 0 ? 1 : 0) == expected;
            }
            if (same) {
                return true;
            }
        }
        return false;
    }

    @Test
    void theEnvelopeStepsAt64HertzEveryEighthFrameTick() {
        sound.write(NR12, 0xF1);
        sound.write(NR14, TRIGGER);
        assertThat(sound.channelVolume(PULSE_ONE)).isEqualTo(15);

        frameTicks(7);
        assertThat(sound.channelVolume(PULSE_ONE)).isEqualTo(15);
        frameTicks(1);
        assertThat(sound.channelVolume(PULSE_ONE)).isEqualTo(14);
        frameTicks(16);
        assertThat(sound.channelVolume(PULSE_ONE)).isEqualTo(12);
    }

    @Test
    void anEnvelopeOfPace3StepsEveryThreeEnvelopeTicksAndStopsAtTheEnds() {
        sound.write(NR12, 0x0B);
        sound.write(NR14, TRIGGER);

        frameTicks(8 * 3);
        assertThat(sound.channelVolume(PULSE_ONE)).isEqualTo(1);
        frameTicks(8 * 3 * 20);
        assertThat(sound.channelVolume(PULSE_ONE)).isEqualTo(15);

        sound.write(NR12, 0x11);
        sound.write(NR14, TRIGGER);
        frameTicks(8 * 3);
        assertThat(sound.channelVolume(PULSE_ONE)).isZero();
        assertThat(sound.isChannelOn(PULSE_ONE)).isTrue();
    }

    @Test
    void theLengthExpiresAfter64ClocksAt256HertzAndSwitchesTheChannelOff() {
        sound.write(NR11, 0x00);
        sound.write(NR12, 0xF0);
        sound.write(NR14, TRIGGER | LENGTH_ENABLE);

        frameTicks(126);
        assertThat(sound.isChannelOn(PULSE_ONE)).isTrue();
        frameTicks(1);
        assertThat(sound.isChannelOn(PULSE_ONE)).isFalse();
        assertThat(sound.read(NR52) & 1).isZero();
    }

    @Test
    void withoutTheLengthEnableTheChannelKeepsSounding() {
        sound.write(NR11, 0x3F);
        sound.write(NR12, 0xF0);
        sound.write(NR14, TRIGGER);

        frameTicks(64);

        assertThat(sound.isChannelOn(PULSE_ONE)).isTrue();
    }

    @Test
    void aSweepThatOverflowsTheRangeSwitchesChannelOneOffAndWritesTheNewPeriodBack() {
        sound.write(NR10, 0x11);
        playPulseOne(2, 0x500);
        assertThat(sound.isChannelOn(PULSE_ONE)).isTrue();

        frameTicks(3);

        assertThat(sound.isChannelOn(PULSE_ONE)).isFalse();
        assertThat(sound.state().periodOf(PULSE_ONE)).isEqualTo(0x780);
    }

    @Test
    void aSweepThatOverflowsAtTheTriggerSwitchesTheChannelOffAtOnce() {
        sound.write(NR10, 0x11);
        playPulseOne(2, 0x600);

        assertThat(sound.isChannelOn(PULSE_ONE)).isFalse();
    }

    @Test
    void aSubtractingSweepLowersThePeriodAndNeverSwitchesTheChannelOff() {
        sound.write(NR10, 0x19);
        playPulseOne(2, 0x400);

        frameTicks(3);

        assertThat(sound.state().periodOf(PULSE_ONE)).isEqualTo(0x400 - 0x200);
        frameTicks(4 * 20);
        assertThat(sound.isChannelOn(PULSE_ONE)).isTrue();
    }

    @Test
    void aTriggerWithTheDacOffDoesNothingAndTurningTheDacOffSwitchesTheChannelOff() {
        sound.write(NR12, 0x00);
        sound.write(NR14, TRIGGER);
        assertThat(sound.isChannelOn(PULSE_ONE)).isFalse();

        sound.write(NR12, 0xF0);
        sound.write(NR14, TRIGGER);
        assertThat(sound.isChannelOn(PULSE_ONE)).isTrue();
        sound.write(NR12, 0x07);
        assertThat(sound.isChannelOn(PULSE_ONE)).isFalse();
    }

    @Test
    void theWaveChannelReadsTheHighNibbleFirstAndStartsAtTheSecondSample() {
        sound.write(WAVE_RAM, 0x12);
        sound.write(WAVE_RAM + 1, 0x34);
        sound.write(NR30, 0x80);
        sound.write(NR32, 0x20);
        sound.write(NR33, 0xFE);
        sound.write(NR34, TRIGGER | 0x07);

        assertThat(outputsEveryCycle(WAVE, 4)).containsExactly(2, 3, 4, 0);
    }

    @Test
    void theWaveChannelReadsSample0WhenTheWaveRepeatsAndScalesTheLevel() {
        for (int index = 0; index < 16; index++) {
            sound.write(WAVE_RAM + index, index == 0 ? 0xA0 : 0x00);
        }
        sound.write(NR30, 0x80);
        sound.write(NR32, 0x40);
        sound.write(NR33, 0xFE);
        sound.write(NR34, TRIGGER | 0x07);

        List<Integer> outputs = outputsEveryCycle(WAVE, 32);

        assertThat(outputs.get(31)).isEqualTo(5);
        assertThat(outputs.subList(0, 31)).containsOnly(0);
    }

    @Test
    void theWaveChannelIsSilentWhenItsLevelIsMute() {
        sound.write(WAVE_RAM, 0xFF);
        sound.write(NR30, 0x80);
        sound.write(NR32, 0x00);
        sound.write(NR33, 0xFE);
        sound.write(NR34, TRIGGER | 0x07);

        assertThat(outputsEveryCycle(WAVE, 40)).containsOnly(0);
    }

    @Test
    void theNoiseLfsrOf15BitsFirstGoesHighAtItsFifteenthClock() {
        playNoise(0x00);

        List<Integer> outputs = new ArrayList<>();
        for (int clock = 0; clock < 15; clock++) {
            cycles(2);
            outputs.add(sound.channelOutput(NOISE));
        }

        assertThat(outputs.subList(0, 14)).containsOnly(0);
        assertThat(outputs.get(14)).isEqualTo(15);
    }

    @Test
    void theNoiseLfsrOf7BitsFirstGoesHighAtItsSeventhClockAndRepeatsAfter127() {
        playNoise(0x08);

        List<Integer> outputs = new ArrayList<>();
        for (int clock = 0; clock < 127 * 2; clock++) {
            cycles(2);
            outputs.add(sound.channelOutput(NOISE));
        }

        assertThat(outputs.subList(0, 6)).containsOnly(0);
        assertThat(outputs.get(6)).isEqualTo(15);
        assertThat(outputs.subList(0, 127)).isEqualTo(outputs.subList(127, 254));
        assertThat(outputs.subList(0, 127)).contains(0, 15);
    }

    @Test
    void theNoiseClockFollowsTheDividerAndTheShiftAndAShiftOf14StopsIt() {
        playNoise(0x23);
        cycles(4 * 3 * 4 * 15 - 1);
        assertThat(sound.channelOutput(NOISE)).isZero();
        cycles(1);
        assertThat(sound.channelOutput(NOISE)).isEqualTo(15);

        sound.write(NR43, 0xE0);
        assertThat(outputsEveryCycle(NOISE, 5000)).containsOnly(15);
    }

    @Test
    void theFramesCarryTheChannelsRoutedByNr51WithTheVolumesOfNr50() {
        sound.write(NR50, 0x52);
        sound.write(NR51, 0x01);
        playPulseOne(2, 0x7FF);
        sound.takeFrames();

        cycles(200);
        int[] frames = sound.takeFrames();

        int frame = frames[frames.length - 1];
        assertThat(GameBoySoundFrame.routing(frame)).isEqualTo(0x01);
        assertThat(GameBoySoundFrame.leftVolume(frame)).isEqualTo(5);
        assertThat(GameBoySoundFrame.rightVolume(frame)).isEqualTo(2);
        assertThat(GameBoySoundFrame.output(frame, PULSE_ONE)).isIn(0, 15);
    }

    @Test
    void aChannelWithItsDacOffIsLeftOutOfTheRouting() {
        sound.write(NR51, 0xFF);
        sound.write(NR12, 0xF0);
        sound.write(NR14, TRIGGER);
        sound.takeFrames();

        cycles(100);
        int[] frames = sound.takeFrames();

        assertThat(GameBoySoundFrame.routing(frames[frames.length - 1])).isEqualTo(0x11);
    }

    @Test
    void aSecondPulseChannelWorksTheSameAsTheFirst() {
        sound.write(NR21, 0x80);
        sound.write(NR22, 0xA0);
        sound.write(NR23, 0xFF);
        sound.write(NR24, TRIGGER | 0x07);

        List<Integer> outputs = outputsEveryCycle(PULSE_TWO, 16);

        assertThat(outputs).contains(0, 10);
        assertThat(sound.read(NR52) & 2).isEqualTo(2);
    }

    @Test
    void oneSecondOfCyclesMakes44100SamplesAndAFractionOfItTheRoundedDownShare() {
        int taken = 0;
        for (int part = 0; part < 16; part++) {
            cycles(CYCLES_PER_SECOND / 16);
            taken += sound.takeFrames().length;
        }
        assertThat(taken).isEqualTo(SAMPLES_PER_SECOND);

        cycles(1000);
        assertThat(sound.takeFrames()).hasSize(1000 * SAMPLES_PER_SECOND / CYCLES_PER_SECOND);
    }

    @Test
    void aSilentPoweredOffChipStillMakesTheSamplesAsSilence() {
        sound.write(NR52, 0x00);
        cycles(10_000);

        int[] frames = sound.takeFrames();

        assertThat(frames).hasSize(10_000 * SAMPLES_PER_SECOND / CYCLES_PER_SECOND);
        assertThat(java.util.Arrays.stream(frames).map(GameBoySoundFrame::routing).toArray()).containsOnly(0);
    }

    @Test
    void aRestoredStateContinuesLikeTheOriginal() {
        playPulseOne(1, 0x700);
        sound.write(NR51, 0xFF);
        cycles(5000);
        GameBoySound.State saved = sound.state();
        cycles(3000);
        int[] expected = sound.takeFrames();

        sound.restore(saved);
        cycles(3000);

        int[] after = sound.takeFrames();
        assertThat(after).endsWith(java.util.Arrays.copyOfRange(expected, expected.length - 50, expected.length));
        assertThat(sound.state().scopeOf(PULSE_ONE)).hasSize(GameBoySound.SCOPE_LENGTH);
    }

    @Test
    void theScopeKeepsTheLatestOutputsOfEachChannelOldestFirst() {
        playPulseOne(2, 0x7FF);
        cycles(GameBoySound.SCOPE_LENGTH * 40);

        byte[] scope = sound.state().scopeOf(PULSE_ONE);

        assertThat(scope).hasSize(GameBoySound.SCOPE_LENGTH);
        assertThat(scope).contains((byte) 0, (byte) 15);
        assertThat(sound.state().scopeOf(NOISE)).containsOnly((byte) 0);
    }
}
