package cl.almejo.vsim.core.simulation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GameBoyBlockTest {

    @Test
    void everyProblemSaysItsBlockAndKeepsTheKeyItHadBefore() {
        List<GameBoyPartProblem> problems = List.of(
                GameBoyCoreProblem.ofInput("c1", GameBoyCoreProblem.Cause.UNDEFINED_CLOCK),
                GameBoyVideoProblem.of("c1", GameBoyVideoProblem.Cause.BLOCKED_ACCESS, 0x8000),
                GameBoySystemProblem.of("c1", GameBoySystemProblem.Cause.UNDEFINED_CLOCK),
                GameBoyCartridgeProblem.of("c1", GameBoyCartridgeProblem.Cause.NO_IMAGE),
                GameBoySoundProblem.of("c1", GameBoySoundProblem.Cause.UNDEFINED_CLOCK));

        assertThat(problems).extracting(GameBoyPartProblem::block).containsExactly(GameBoyBlock.CORE,
                GameBoyBlock.VIDEO, GameBoyBlock.SYSTEM, GameBoyBlock.CARTRIDGE, GameBoyBlock.SOUND);
        assertThat(problems).extracting(Problem::netId).containsExactly("game-boy-core:c1:UNDEFINED_CLOCK",
                "game-boy-video:c1:BLOCKED_ACCESS", "game-boy-system:c1:UNDEFINED_CLOCK",
                "game-boy-cartridge:c1:NO_IMAGE", "game-boy-sound:c1:UNDEFINED_CLOCK");
    }

    @Test
    void theSameCauseOfTwoBlocksInOnePartHasTwoKeys() {
        GameBoyPartProblem core = GameBoyCoreProblem.ofInput("chip", GameBoyCoreProblem.Cause.UNDEFINED_CLOCK);
        GameBoyPartProblem sound = GameBoySoundProblem.of("chip", GameBoySoundProblem.Cause.UNDEFINED_CLOCK);

        assertThat(core.componentId()).isEqualTo(sound.componentId());
        assertThat(core.cause().name()).isEqualTo(sound.cause().name());
        assertThat(core.netId()).isNotEqualTo(sound.netId());
    }
}
