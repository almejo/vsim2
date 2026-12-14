package cl.almejo.vsim.core.simulation.history;

import cl.almejo.vsim.core.bundled.BundledCircuits;
import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A backward delta keeps only what the older state does not share with the newer one, and rebuilds it exactly. */
class EngineDeltaTest {

    private static SimulationEngine ramFill() {
        return new ExampleSimulation(BundledCircuits.builders().get("ram-fill").get(), Map.of()).engine();
    }

    @Test
    void theOlderStateIsRebuiltFromTheNewerOneWithItsOwnPieces() {
        SimulationEngine engine = ramFill();
        engine.advance(1_200);
        EngineState older = engine.saveState();
        engine.advance(3_000);
        EngineState newer = engine.saveState();

        EngineState rebuilt = EngineDelta.between(older, newer).olderFrom(newer);

        assertThat(rebuilt).isEqualTo(older);
        assertThat(rebuilt.position()).isEqualTo(older.position());
        for (int index = 0; index < older.behaviors().size(); index++) {
            assertThat(rebuilt.behaviors().get(index)).as("part %d", index).isSameAs(older.behaviors().get(index));
            assertThat(rebuilt.liveParameters().get(index)).isSameAs(older.liveParameters().get(index));
        }
        for (int index = 0; index < older.pins().size(); index++) {
            assertThat(rebuilt.pins().get(index)).isSameAs(older.pins().get(index));
        }
        older.nets().forEach((id, net) -> assertThat(rebuilt.nets().get(id)).isSameAs(net));
        assertThat(rebuilt.scheduler()).isSameAs(older.scheduler());
    }

    @Test
    void aDeltaBetweenAStateAndItselfKeepsAlmostNothing() {
        SimulationEngine engine = ramFill();
        engine.advance(1_200);
        EngineState state = engine.saveState();

        EngineDelta delta = EngineDelta.between(state, state);

        assertThat(delta.olderFrom(state)).isEqualTo(state);
        assertThat(delta.estimatedBytes()).isLessThan(state.estimatedBytes() / 4);
    }

    @Test
    void piecesTheNewerStateSharesAreNotCounted() {
        SimulationEngine engine = ramFill();
        engine.advance(1_200);
        EngineState older = engine.saveState();
        engine.advance(1);
        EngineState newer = engine.saveState();

        assertThat(EngineDelta.between(older, newer).estimatedBytes()).isLessThan(older.estimatedBytes());
    }

    @Test
    void statesOfOtherPartsHaveNoDelta() {
        EngineState one = ramFill().saveState();
        EngineState other = ramFill().saveState();

        assertThatThrownBy(() -> EngineDelta.between(one, other)).isInstanceOf(IllegalArgumentException.class);
    }
}
