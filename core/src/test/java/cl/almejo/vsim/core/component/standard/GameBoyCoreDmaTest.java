package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Problem;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The DMA pin, the BOOT pin and «RAM alta interna» on the part (spec 2026-12-21 §3 and §7). The video raises DMA after
 * an edge: the core lets go of A, DO, RD and WR in that very settle (delay 0), so no cycle has two drivers, and takes
 * them back when DMA drops. The cycle the next edge runs is the one announced under the DMA seen when it was announced.
 */
class GameBoyCoreDmaTest {

    private static final Map<String, Object> INSIDE = Map.of(GameBoyCoreTypes.INTERNAL_HIGH_RAM,
            GameBoyCoreTypes.YES);
    /** LD A,3C · LDH (80),A · LDH (81),A · JP FF80: the high RAM then holds INC A, INC A and NOPs. */
    private static final String CODE_IN_HIGH_RAM = "3E 3C E0 80 E0 81 C3 80 FF";
    /** NOP · NOP · NOP · …: the fetches go outside. */
    private static final String NOPS = "00 00 00 00 00 00 00 00";

    private static boolean allZ(GameBoyRig rig, String... nets) {
        for (String net : nets) {
            if (!rig.net(net).equals(Value.highImpedance(rig.net(net).width()))) {
                return false;
            }
        }
        return true;
    }

    private static List<GameBoyCoreProblem> problems(GameBoyRig rig) {
        return rig.engine().snapshot().problems().stream().filter(GameBoyCoreProblem.class::isInstance)
                .map(GameBoyCoreProblem.class::cast).toList();
    }

    @Test
    void theBusIsReleasedInTheSameSettleDmaGoesHigh() {
        GameBoyRig rig = new GameBoyRig(Map.of(), NOPS, true);
        rig.edges(2);
        assertThat(rig.net("address")).isEqualTo(Value.of(16, 0x0002));

        rig.engine().setInput("dma", Value.ONE);
        rig.engine().advance(1);

        assertThat(allZ(rig, "address", "read", "write", "dataOut")).as("A, RD, WR and DO in Z").isTrue();
    }

    @Test
    void theVideoTakingAAndTheCoreLettingGoNeverMakeAConflictOnA() {
        GameBoyRig rig = new GameBoyRig(Map.of(), NOPS, true);
        rig.engine().setInput("clk", Value.ONE);
        rig.engine().advance(1); // the core's outputs of the next cycle are on the pins
        rig.engine().setInput("clk", Value.ZERO);

        rig.engine().setInput("dma", Value.ONE); // the video: DMA up and A driven in the same instant
        rig.engine().setInput("videoA", Value.of(16, 0xC000));
        rig.engine().advance(1);

        assertThat(rig.net("address")).isEqualTo(Value.of(16, 0xC000));
        assertThat(rig.net("address").conflict()).isFalse();

        rig.engine().setInput("videoA", Value.highImpedance(16)); // the video lets go and lowers DMA
        rig.engine().setInput("dma", Value.ZERO);
        rig.engine().advance(1);

        assertThat(rig.net("address")).isEqualTo(Value.of(16, rig.shown().next().address()));
    }

    @Test
    void theBusComesBackWithTheAnnouncedAccessWhenDmaDrops() {
        GameBoyRig rig = new GameBoyRig(Map.of(GameBoyCoreTypes.UNANSWERED_READ, GameBoyCoreTypes.READ_FF), NOPS,
                true);
        rig.edges(2);
        rig.set("dma", Value.ONE);
        rig.edges(2);

        rig.engine().setInput("dma", Value.ZERO);
        rig.engine().advance(1);

        assertThat(rig.net("address")).isEqualTo(Value.of(16, rig.shown().next().address()));
        Sm83Access next = rig.shown().next();
        assertThat(rig.net("read")).isEqualTo(Value.of(next.kind() == Sm83Access.Kind.READ && !next.inside()));
        assertThat(rig.net("write")).isEqualTo(Value.of(next.kind() == Sm83Access.Kind.WRITE && !next.inside()));
    }

    @Test
    void theCycleAtTheNextEdgeRunsWithTheDmaSeenWhenItWasAnnounced() {
        GameBoyRig rig = new GameBoyRig(Map.of(), NOPS, true);
        rig.edges(2);

        rig.set("dma", Value.ONE);
        rig.edge();

        assertThat(rig.shown().state().problem()).isEqualTo(new Sm83Problem(Sm83Problem.Kind.BUS_DURING_DMA, 0x0002));
        assertThat(problems(rig)).containsExactly(GameBoyCoreProblem.of(GameBoyRig.CPU,
                GameBoyCoreProblem.Cause.BUS_DURING_DMA, 0x0002));
        assertThat(problems(rig).getFirst().isWarning()).isFalse();
    }

    @Test
    void withReadFfAnAccessDuringDmaIsFfAndOnlyAWarning() {
        GameBoyRig rig = new GameBoyRig(Map.of(GameBoyCoreTypes.UNANSWERED_READ, GameBoyCoreTypes.READ_FF), NOPS,
                true);
        rig.edges(2);

        rig.set("dma", Value.ONE);
        rig.edge();

        Sm83State state = rig.shown().state();
        assertThat(state.problem()).isNull();
        assertThat(state.busDuringDmaAddress()).isEqualTo(0x0002);
        assertThat(rig.shown().access()).isEqualTo(new Sm83Access(0x0002, 0xFF, Sm83Access.Kind.READ));
        List<GameBoyCoreProblem> found = problems(rig);
        assertThat(found).containsExactly(GameBoyCoreProblem.of(GameBoyRig.CPU,
                GameBoyCoreProblem.Cause.BUS_DURING_DMA_LOST, 0x0002));
        assertThat(found.getFirst().isWarning()).isTrue();
    }

    @Test
    void anInnerAccessShowsItsAddressButNeitherReadsNorWritesOutside() {
        GameBoyRig rig = new GameBoyRig(INSIDE, "3E 3C E0 85 F0 85 00", true);
        rig.edges(4);

        assertThat(rig.net("address")).as("LDH (85),A announced").isEqualTo(Value.of(16, 0xFF85));
        assertThat(rig.net("write")).isEqualTo(Value.ZERO);
        assertThat(rig.net("read")).isEqualTo(Value.ZERO);
        assertThat(rig.net("dataOut")).isEqualTo(Value.of(8, 0x3C));
        assertThat(rig.shown().next()).isEqualTo(new Sm83Access(0xFF85, 0x3C, Sm83Access.Kind.WRITE, true));
        assertThat(rig.ramWord(0xFF85)).isZero();
    }

    @Test
    void codeRunningFromHighRamKeepsExecutingWhileDmaHoldsTheBus() {
        GameBoyRig rig = new GameBoyRig(INSIDE, CODE_IN_HIGH_RAM, true);
        rig.edges(12);
        assertThat(rig.shown().state().registers().pc()).isEqualTo(0xFF80);
        int accumulator = rig.shown().state().registers().a();

        rig.set("dma", Value.ONE);
        rig.edges(2);

        assertThat(rig.shown().state().problem()).isNull();
        assertThat(rig.shown().state().registers().a()).isEqualTo(accumulator + 2);
        assertThat(allZ(rig, "address", "read", "write", "dataOut")).isTrue();
    }

    @Test
    void bootFollowsArranque() {
        assertThat(new GameBoyRig(Map.of(), NOPS, true).net("boot")).isEqualTo(Value.ONE);
        assertThat(new GameBoyRig(Map.of(GameBoyCoreTypes.BOOT, GameBoyCoreTypes.BOOT_AFTER_BIOS), NOPS, true)
                .net("boot")).isEqualTo(Value.ZERO);
    }

    @Test
    void anUndefinedDmaIsAWarningAndCountsAsZero() {
        GameBoyRig rig = new GameBoyRig(Map.of(), NOPS, true);
        rig.edges(2);

        rig.set("dma", Value.HIGH_IMPEDANCE);

        assertThat(problems(rig)).extracting(GameBoyCoreProblem::cause)
                .containsExactly(GameBoyCoreProblem.Cause.UNDEFINED_DMA);
        assertThat(allZ(rig, "address")).as("it keeps driving").isFalse();
    }
}
