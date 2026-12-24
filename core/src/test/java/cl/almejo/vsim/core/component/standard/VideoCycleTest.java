package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.computer.gameboy.GameBoyVideo;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoEvent;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoOutput;
import cl.almejo.vsim.core.simulation.GameBoyVideoProblem;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The video's bus logic on its own, without pins. */
class VideoCycleTest {

    private static final int BACKGROUND_PALETTE = 0xFF47;
    private static final int DMA_REGISTER = 0xFF46;
    private static final int DMA_PAGE = 0xC0;
    private static final int NONE = GameBoyVideoOutput.NONE;

    private static void idle(VideoCycle cycle, int dmaByte) {
        cycle.edge(NONE, false, false, 0, dmaByte);
    }

    /** Writes FF46 and runs until the DMA asks for its first byte. */
    private static VideoCycle startedDma() {
        VideoCycle cycle = new VideoCycle();
        cycle.edge(DMA_REGISTER, false, true, DMA_PAGE, 0);
        for (int edge = 0; edge < 5 && !cycle.wantsDmaByte(); edge++) {
            idle(cycle, 0);
        }
        assertThat(cycle.wantsDmaByte()).isTrue();
        return cycle;
    }

    @Test
    void theProcessorsWriteAndReadAreItsLastEvents() {
        VideoCycle cycle = new VideoCycle();

        cycle.edge(BACKGROUND_PALETTE, false, true, 0xE4, 0);

        assertThat(cycle.last()).isEqualTo(GameBoyVideoEvent.of(GameBoyVideoEvent.Kind.WRITE, BACKGROUND_PALETTE,
                0xE4));
        assertThat(cycle.read(BACKGROUND_PALETTE)).isEqualTo(0xE4);

        cycle.edge(BACKGROUND_PALETTE, true, false, 0, 0);

        assertThat(cycle.last().kind()).isEqualTo(GameBoyVideoEvent.Kind.READ);
        assertThat(cycle.last().value()).isEqualTo(0xE4);
    }

    @Test
    void anAddressThatIsNotTheVideosIsNoAccess() {
        VideoCycle cycle = new VideoCycle();

        cycle.edge(0xC000, false, true, 1, 0);

        assertThat(cycle.last()).isEqualTo(GameBoyVideoEvent.NONE);
    }

    @Test
    void aDmaByteNobodyAnsweredIsStoredAsFfAndWarnedOnce() {
        VideoCycle cycle = startedDma();
        assertThat(cycle.output().dmaAddress()).isEqualTo(DMA_PAGE << 8);

        idle(cycle, VideoCycle.DMA_UNANSWERED);
        idle(cycle, VideoCycle.DMA_UNANSWERED);
        idle(cycle, VideoCycle.DMA_UNDEFINED);

        assertThat(cycle.videoState().oam().get(0)).isEqualTo(0xFF);
        assertThat(cycle.videoState().oam().get(2)).isEqualTo(0xFF);
        assertThat(cycle.problems("part")).containsExactly(
                GameBoyVideoProblem.of("part", GameBoyVideoProblem.Cause.DMA_UNANSWERED, DMA_PAGE << 8),
                GameBoyVideoProblem.of("part", GameBoyVideoProblem.Cause.DMA_UNDEFINED, (DMA_PAGE << 8) + 2));
    }

    @Test
    void savingAndRestoringInTheMiddleOfADmaCopiesTheSameBytes() {
        VideoCycle cycle = startedDma();
        for (int copy = 0; copy < 10; copy++) {
            idle(cycle, copy);
        }
        VideoCycle.Snapshot saved = cycle.save();
        List<Object> first = runOn(cycle);

        cycle.restore(saved);

        assertThat(cycle.output()).isEqualTo(saved.output());
        assertThat(cycle.videoState().oam().get(9)).isEqualTo(9);
        assertThat(runOn(cycle)).isEqualTo(first);
    }

    private static List<Object> runOn(VideoCycle cycle) {
        List<Object> seen = new ArrayList<>();
        for (int edge = 0; edge < GameBoyVideo.OAM_SIZE; edge++) {
            idle(cycle, edge);
            seen.add(cycle.output());
            seen.add(cycle.last());
        }
        seen.add(cycle.videoState().oam().get(20));
        return seen;
    }

    @Test
    void resetStartsAgainWithoutWarnings() {
        VideoCycle cycle = startedDma();
        idle(cycle, VideoCycle.DMA_UNANSWERED);

        cycle.reset();

        assertThat(cycle.problems("part")).isEmpty();
        assertThat(cycle.last()).isEqualTo(GameBoyVideoEvent.NONE);
        assertThat(cycle.output().dmaActive()).isFalse();
        assertThat(cycle.wantsDmaByte()).isFalse();
    }
}
