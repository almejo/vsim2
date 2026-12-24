package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The «Sonido Game Boy» on the bus: it answers its own addresses only, takes writes at the edge and ticks on DIV. */
class GameBoySoundBehaviorTest {

    private static final int NR12 = 0xFF12;
    private static final int NR14 = 0xFF14;
    private static final int NR52 = 0xFF26;
    private static final int WAVE_RAM = 0xFF30;

    private final GameBoySoundRig rig = new GameBoySoundRig();

    @Test
    void diIsZOutsideItsAddressesAndWhileRdIsLow() {
        rig.write(NR52, 0x80);
        rig.set("A", NR52);
        assertThat(rig.net("DI").isFullyHighImpedance()).isTrue();

        rig.present(0xFF0F);
        assertThat(rig.net("DI").isFullyHighImpedance()).isTrue();
        rig.present(0xFF40);
        assertThat(rig.net("DI").isFullyHighImpedance()).isTrue();
        rig.present(0x9FFF);
        assertThat(rig.net("DI").isFullyHighImpedance()).isTrue();
    }

    @Test
    void itAnswersFf10ToFf3fWhenReadAndTakesTheWriteAtTheEdge() {
        rig.write(NR52, 0x80);
        rig.present(NR52);
        assertThat(rig.net("DI")).isEqualTo(Value.of(8, 0xF0));

        rig.set("RD", 0);
        rig.write(WAVE_RAM + 3, 0x5A);
        rig.present(WAVE_RAM + 3);
        assertThat(rig.net("DI")).isEqualTo(Value.of(8, 0x5A));
        rig.present(0xFF10);
        assertThat(rig.net("DI")).isEqualTo(Value.of(8, 0x80));
    }

    @Test
    void aWriteWithoutTheEdgeIsNotTakenAndAWriteOutsideItsAddressesIsIgnored() {
        rig.set("A", NR52);
        rig.set("DO", 0x80);
        rig.set("WR", 1);
        rig.present(NR52);
        assertThat(rig.net("DI")).isEqualTo(Value.of(8, 0x70));

        rig.set("WR", 0);
        rig.write(0xFF40, 0x80);
        rig.present(NR52);
        assertThat(rig.net("DI")).isEqualTo(Value.of(8, 0x70));
    }

    @Test
    void aFallingEdgeOfDivTicksTheFrameSequencerAndTheEnvelopeSteps() {
        rig.write(NR52, 0x80);
        rig.write(NR12, 0xF1);
        rig.write(NR14, 0x80);
        assertThat(rig.shown().sound().volumes()[0]).isEqualTo(15);

        for (int tick = 0; tick < 8; tick++) {
            rig.dividerFalls();
        }

        assertThat(rig.shown().sound().volumes()[0]).isEqualTo(14);
    }

    @Test
    void resetPutsTheChipBackOff() {
        rig.write(NR52, 0x80);
        rig.set("RST", 1);
        rig.edge();

        rig.present(NR52);
        assertThat(rig.net("DI")).isEqualTo(Value.of(8, 0x70));
    }

    @Test
    void itMakesSoundFramesOnSimulatedTimeAndHandsThemOverOnce() {
        rig.write(NR52, 0x80);
        rig.engine().takeSound();
        rig.edges(1000);

        int[] frames = rig.engine().takeSound().get(GameBoySoundRig.SOUND);

        assertThat(frames).hasSize(1000 * 44_100 / 1_048_576);
        assertThat(rig.engine().takeSound()).isEmpty();
    }
}
