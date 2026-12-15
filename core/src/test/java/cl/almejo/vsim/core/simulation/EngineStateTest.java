package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.simulation.history.EngineState;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The engine's restorable state («volver atrás», spec §4.3): save, run on, restore, and the same engine is back. */
class EngineStateTest {

    private final ComponentTypeRegistry registry = RestorableTestParts.registry();
    private final SimulationEngine engine = new SimulationEngine();

    private FlatComponent component(String id, String typeId, Map<String, Object> parameters) {
        return new FlatComponent(id, registry.require(typeId), parameters);
    }

    private static FlatPinRef pin(String componentId, int pinIndex) {
        return new FlatPinRef(componentId, pinIndex);
    }

    /** Clock k → counter c: nets clock and count. */
    private FlatCircuit clockAndCounter() {
        return new FlatCircuit(List.of(component("k", RestorableTestParts.CLOCK, Map.of()),
                component("c", RestorableTestParts.COUNTER, Map.of())),
                List.of(new FlatNet("clock", List.of(pin("k", 0), pin("c", 0)), 1, false),
                        new FlatNet("count", List.of(pin("c", 1)), RestorableTestParts.COUNTER_WIDTH, false)));
    }

    private FlatCircuit slowSwitch(int delay) {
        return new FlatCircuit(List.of(component("s", RestorableTestParts.SLOW_SWITCH, Map.of("delay", delay))),
                List.of(new FlatNet("out", List.of(pin("s", 0)), 1, false)));
    }

    @Test
    void aClockAndCounterRestoredAHundredUnitsLaterShowTheSameSnapshotAndState() {
        engine.update(clockAndCounter());
        engine.advance(7);
        SimulationSnapshot before = engine.snapshot();
        EngineState saved = engine.saveState();
        engine.advance(100);
        assertThat(engine.snapshot().netValue("count")).isNotEqualTo(before.netValue("count"));

        engine.restoreState(saved);

        assertThat(engine.snapshot()).isEqualTo(before);
        assertThat(engine.saveState()).isEqualTo(saved);
    }

    @Test
    void goingForwardAfterARestoreReachesTheSameStatesAsTheStraightRun() {
        engine.update(clockAndCounter());
        engine.advance(3);
        EngineState saved = engine.saveState();
        engine.advance(50);
        SimulationSnapshot straight = engine.snapshot();
        EngineState straightState = engine.saveState();

        engine.restoreState(saved);
        engine.advance(50);

        assertThat(engine.snapshot()).isEqualTo(straight);
        assertThat(engine.saveState()).isEqualTo(straightState);
    }

    @Test
    void aLaterPhotoSharesThePinAndNetPiecesThatDidNotChange() {
        FlatCircuit circuit = new FlatCircuit(List.of(component("k", RestorableTestParts.CLOCK, Map.of()),
                component("c", RestorableTestParts.COUNTER, Map.of()),
                component("s", RestorableTestParts.SLOW_SWITCH, Map.of("delay", 1))),
                List.of(new FlatNet("clock", List.of(pin("k", 0), pin("c", 0)), 1, false),
                        new FlatNet("count", List.of(pin("c", 1)), RestorableTestParts.COUNTER_WIDTH, false),
                        new FlatNet("out", List.of(pin("s", 0)), 1, false)));
        engine.update(circuit);
        engine.advance(7);
        EngineState earlier = engine.saveState();
        engine.advance(13);

        EngineState later = engine.saveState();

        int switchPin = later.pins().size() - 1;
        assertThat(later.pins().get(switchPin)).as("the idle switch's pin").isSameAs(earlier.pins().get(switchPin));
        assertThat(later.nets().get("out")).as("its net").isSameAs(earlier.nets().get("out"));
        assertThat(later.nets().get("count")).as("a net that changed").isNotSameAs(earlier.nets().get("count"));
        engine.restoreState(earlier);
        assertThat(engine.saveState()).isEqualTo(earlier);
    }

    @Test
    void aStateKnowsItsPosition() {
        engine.update(clockAndCounter());
        engine.advance(9);

        EngineState saved = engine.saveState();

        assertThat(saved.position()).isEqualTo(new Position(engine.eventsRun(), 9));
        assertThat(saved.estimatedBytes()).isPositive();
    }

    @Test
    void aDriveTakenOverAfterTheSaveBringsTheSavedValueAfterTheRestore() {
        engine.update(slowSwitch(1));
        engine.interact("s");
        EngineState saved = engine.saveState();
        // a second click at the same time takes over the drive in flight: it would bring 0 instead of 1
        engine.interact("s");

        engine.restoreState(saved);
        engine.advance(RestorableTestParts.SLOW_DELAY);

        assertThat(engine.netValue("out")).isEqualTo(Value.ONE);
    }

    @Test
    void theStandardClockKeepsTickingAfterARestore() {
        ComponentTypeRegistry standard = StandardComponentTypes.registry();
        engine.update(new FlatCircuit(List.of(new FlatComponent("k", standard.require(StandardComponentTypes.CLOCK),
                Map.of("time-up", 3, "time-down", 2))),
                List.of(new FlatNet("clock", List.of(pin("k", 0)), 1, false))));
        engine.advance(1);
        EngineState saved = engine.saveState();
        engine.advance(40);

        engine.restoreState(saved);

        assertThat(engine.nextEventTime()).hasValue(2);
        for (int step = 0; step < 6; step++) {
            assertThat(engine.advanceToNextEvent().isIdle()).isFalse();
        }
        assertThat(engine.nextEventTime()).isPresent();
    }

    @Test
    void aStateSurvivesAnUpdateThatKeepsEveryPartAndRebuildsTheNets() {
        engine.update(clockAndCounter());
        engine.advance(5);
        SimulationSnapshot before = engine.snapshot();
        EngineState saved = engine.saveState();
        engine.advance(20);
        engine.update(clockAndCounter());
        engine.advance(20);

        engine.restoreState(saved);

        SimulationSnapshot after = engine.snapshot();
        assertThat(after.time()).isEqualTo(before.time());
        assertThat(after.netValues()).isEqualTo(before.netValues());
        assertThat(after.componentStates()).isEqualTo(before.componentStates());
        engine.advance(30);
        assertThat(engine.saveState().position().time()).isEqualTo(35);
    }

    @Test
    void aStateTakenBeforeAPartWasRebuiltIsRefused() {
        engine.update(slowSwitch(1));
        EngineState saved = engine.saveState();
        engine.update(slowSwitch(2));

        assertThatThrownBy(() -> engine.restoreState(saved)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aStateTakenWithOtherNetsIsRefused() {
        engine.update(clockAndCounter());
        EngineState saved = engine.saveState();
        engine.update(new FlatCircuit(clockAndCounter().components(),
                List.of(new FlatNet("renamed", List.of(pin("k", 0), pin("c", 0)), 1, false),
                        new FlatNet("count", List.of(pin("c", 1)), RestorableTestParts.COUNTER_WIDTH, false))));

        assertThatThrownBy(() -> engine.restoreState(saved)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aPauseWaitingAtTheSaveWaitsAgainAfterTheRestore() {
        engine.update(new FlatCircuit(List.of(component("p", RestorableTestParts.PAUSER, Map.of()),
                component("k", RestorableTestParts.CLOCK, Map.of())),
                List.of(new FlatNet("clock", List.of(pin("k", 0), pin("p", 0)), 1, false))));
        assertThat(engine.advanceUntilPause(20)).isTrue();
        EngineState saved = engine.saveState();
        assertThat(engine.takePauseRequest()).isPresent();
        engine.advance(20);

        engine.restoreState(saved);

        assertThat(engine.pendingPause()).isPresent();
        assertThat(engine.advanceUntilPause(20)).isTrue();
        assertThat(engine.now()).isEqualTo(RestorableTestParts.PAUSE_TIME);
    }

    @Test
    void liveValuesHandedAfterTheSaveAreTakenBackByTheRestore() {
        ComponentTypeRegistry standard = StandardComponentTypes.registry();
        FlatCircuit circuit = new FlatCircuit(List.of(new FlatComponent("s",
                standard.require(StandardComponentTypes.SWITCH), Map.of(StandardComponentTypes.VALUE, "1"))),
                List.of(new FlatNet("n", List.of(pin("s", 0)), 1, false)));
        engine.update(circuit);
        EngineState saved = engine.saveState();
        engine.takeLiveValues(Map.of("s", Map.of(StandardComponentTypes.VALUE, "0")));

        engine.restoreState(saved);

        assertThat(engine.saveState()).isEqualTo(saved);
        assertThat(engine.netValue("n")).isEqualTo(Value.ONE);
    }
}
