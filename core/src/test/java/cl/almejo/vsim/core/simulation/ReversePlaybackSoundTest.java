package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.standard.GameBoySoundRig;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Play hacia atrás» plays the sound reversed: what a sound chip made while the playback's pieces were re-simulated is
 * kept with each piece and handed over from its last frame to its first, so what is heard going back is what was made
 * going forward, backwards.
 */
class ReversePlaybackSoundTest {

    private static final long LIMIT = 256L * 1024 * 1024;
    private static final int EDGES = 4000;
    private static final int POWER_ON = 0x80;

    /** A chip playing a pulse note on both sides, with the history on, run for {@link #EDGES} machine cycles. */
    private static GameBoySoundRig playingRig() {
        GameBoySoundRig rig = new GameBoySoundRig();
        rig.engine().setEventsPerPhoto(300);
        rig.engine().setHistoryEnabled(true, LIMIT);
        rig.write(0xFF26, POWER_ON);
        rig.write(0xFF24, 0x77);
        rig.write(0xFF25, 0x11);
        rig.write(0xFF11, 0x80);
        rig.write(0xFF12, 0xF0);
        rig.write(0xFF13, 0x00);
        rig.write(0xFF14, 0x87);
        rig.edges(EDGES);
        return rig;
    }

    private static int[] soundOf(GameBoySoundRig rig, int[] ignored) {
        return rig.engine().takeSound().getOrDefault(GameBoySoundRig.SOUND, ignored);
    }

    private static List<Integer> boxed(int[] frames) {
        List<Integer> boxed = new ArrayList<>();
        for (int frame : frames) {
            boxed.add(frame);
        }
        return boxed;
    }

    private static List<Integer> playedBack(GameBoySoundRig rig, PlaybackBuilder.Limits limits) {
        SimulationEngine engine = rig.engine();
        ReversePlayback playback = new ReversePlayback(engine, engine.engineHistory().orElseThrow(),
                engine.snapshot(), windows -> windows, limits);
        List<Integer> heard = new ArrayList<>();
        BooleanSupplier timeLeft = () -> true;
        while (true) {
            ReversePlayback.Move move = playback.stepBack();
            if (move == ReversePlayback.Move.WAITING) {
                playback.buildAhead(timeLeft);
            } else if (move == ReversePlayback.Move.AT_THE_OLDEST) {
                break;
            }
            heard.addAll(boxed(playback.takeSound().getOrDefault(GameBoySoundRig.SOUND, new int[0])));
        }
        return heard;
    }

    @Test
    void goingBackThroughTheHistoryPlaysTheFramesMadeGoingForwardInReverse() {
        for (PlaybackBuilder.Limits limits : List.of(PlaybackBuilder.Limits.DEFAULT,
                new PlaybackBuilder.Limits(30, 1L << 20, 1L << 30), new PlaybackBuilder.Limits(200, 1, 1L << 20))) {
            GameBoySoundRig rig = playingRig();
            List<Integer> forward = boxed(soundOf(rig, new int[0]));
            assertThat(forward.size()).isGreaterThan(100);

            List<Integer> backward = playedBack(rig, limits);
            Collections.reverse(backward);

            assertThat(backward.size()).as("%s", limits).isGreaterThan(forward.size() * 9 / 10);
            assertThat(Collections.indexOfSubList(forward, backward)).as("%s", limits).isNotNegative();
            assertThat(forward.stream().distinct().count()).isGreaterThan(1);
        }
    }

    @Test
    void theSoundOfAPieceCountsInItsBytes() {
        GameBoySoundRig rig = playingRig();
        SimulationEngine engine = rig.engine();
        ReversePlayback playback = new ReversePlayback(engine, engine.engineHistory().orElseThrow(),
                engine.snapshot(), windows -> windows, PlaybackBuilder.Limits.DEFAULT);

        playback.buildAhead(() -> true);

        assertThat(playback.estimatedBytes()).isGreaterThan(0);
    }

    @Test
    void stepsAndRewindsLeaveNoSoundBehindForTheListener() {
        GameBoySoundRig rig = playingRig();

        rig.engine().discardSound();

        assertThat(rig.engine().takeSound()).isEmpty();
    }
}
