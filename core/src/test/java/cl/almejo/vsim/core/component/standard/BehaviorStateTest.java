package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** «Volver atrás»: the small behaviours save their state, keep going, and restore it exactly. */
class BehaviorStateTest {

    private static BehaviorDriver driver(String typeId, Map<String, Object> parameters) {
        return new BehaviorDriver(StandardComponentTypes.registry().require(typeId), parameters);
    }

    /**
     * Saves after a random script, runs another one, restores: the state and what the user sees are the saved ones,
     * and the second script really changed them (a test that changes nothing proves nothing).
     */
    private static void assertSavesAndRestores(String typeId, Map<String, Object> parameters) {
        BehaviorDriver driver = driver(typeId, parameters);
        Behavior behavior = driver.behavior();
        driver.defineInputs().randomSteps(1, 100);
        BehaviorState saved = behavior.saveState();
        VisibleState shown = behavior.visibleState();

        boolean changed = false;
        for (int chunk = 0; chunk < 20 && !changed; chunk++) {
            driver.randomSteps(100L + chunk, 20);
            changed = !behavior.saveState().equals(saved);
        }
        assertThat(changed).as(typeId + " changed by the second script").isTrue();
        behavior.restoreState(saved);

        assertThat(behavior.saveState()).as(typeId + " state").isEqualTo(saved);
        assertThat(behavior.visibleState()).as(typeId + " visible state").isEqualTo(shown);
    }

    @Test
    void aClockRestoresItsLevel() {
        BehaviorDriver driver = driver(StandardComponentTypes.CLOCK, Map.of());
        driver.advance(1_000);
        BehaviorState saved = driver.behavior().saveState();
        VisibleState shown = driver.behavior().visibleState();

        driver.advance(5_000);
        driver.behavior().restoreState(saved);

        assertThat(driver.behavior().saveState()).isEqualTo(saved);
        assertThat(driver.behavior().visibleState()).isEqualTo(shown);
    }

    @Test
    void flipFlopsRestoreTheirOutputsAndTheirLastClock() {
        for (String typeId
                : List.of(StandardComponentTypes.FLIP_FLOP_DATA, SequentialTypes.FLIP_FLOP_JK,
                SequentialTypes.FLIP_FLOP_T, SequentialTypes.FLIP_FLOP_SR)) {
            assertSavesAndRestores(typeId, Map.of());
        }
    }

    @Test
    void aCounterRestoresItsCountItsCarryAndItsLastClock() {
        assertSavesAndRestores(StandardComponentTypes.COUNTER, Map.of(StandardComponentTypes.WIDTH, 3));
    }

    @Test
    void anEdgeRegisterAndALatchRestoreWhatTheyStore() {
        assertSavesAndRestores(StandardComponentTypes.REGISTER, Map.of());
        assertSavesAndRestores(StandardComponentTypes.REGISTER,
                Map.of(StandardComponentTypes.TRIGGER, StandardComponentTypes.TRIGGER_HIGH));
    }

    @Test
    void aSwitchRestoresItsValueAfterAClick() {
        BehaviorDriver driver = driver(StandardComponentTypes.SWITCH, Map.of());
        BehaviorState before = driver.behavior().saveState();
        VisibleState shown = driver.behavior().visibleState();

        driver.behavior().interact(driver);
        assertThat(driver.behavior().saveState()).isNotEqualTo(before);
        driver.behavior().restoreState(before);

        assertThat(driver.behavior().saveState()).isEqualTo(before);
        assertThat(driver.behavior().visibleState()).isEqualTo(shown);
    }

    @Test
    void aPushButtonRestoresItsValueAfterAPress() {
        BehaviorDriver driver = driver(StandardComponentTypes.PUSH_BUTTON, Map.of());
        BehaviorState released = driver.behavior().saveState();

        driver.behavior().setValue(driver, Value.ONE);
        BehaviorState held = driver.behavior().saveState();
        driver.behavior().restoreState(released);

        assertThat(held).isNotEqualTo(released);
        assertThat(driver.behavior().visibleState()).isEqualTo(new VisibleState.SwitchState(Value.ZERO));
    }

    @Test
    void ledsAndDisplaysRestoreWhatTheyShow() {
        assertSavesAndRestores(StandardComponentTypes.LED, Map.of());
        assertSavesAndRestores(StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY, Map.of());
        assertSavesAndRestores(StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY_DOUBLE, Map.of());
    }

    @Test
    void aLedMatrixRestoresItsRowsAndItsScanState() {
        assertSavesAndRestores(StandardComponentTypes.LED_MATRIX, Map.of());
        assertSavesAndRestores(StandardComponentTypes.LED_MATRIX, Map.of(LedMatrixTypes.INPUT, LedMatrixTypes.SCAN));
    }

    @Test
    void aBreakpointRestoresTheLastValueItRead() {
        assertSavesAndRestores(BreakpointTypes.BREAKPOINT, Map.of());
    }

    @Test
    void aTimeDiagramRestoresItsSamplesAndTheSavedStateIsACopy() {
        BehaviorDriver driver = driver(StandardComponentTypes.TIME_DIAGRAM, Map.of("history", 10));
        driver.randomSteps(3, 30);
        BehaviorState saved = driver.behavior().saveState();
        String whenSaved = saved.toString();
        VisibleState shown = driver.behavior().visibleState();

        driver.advance(10_000);
        assertThat(saved.toString()).as("a copy, not the live deque").isEqualTo(whenSaved);
        driver.behavior().restoreState(saved);

        assertThat(driver.behavior().visibleState()).isEqualTo(shown);
        assertThat(driver.behavior().saveState()).isEqualTo(saved);
    }

    @Test
    void aClockEdgeDetectorSavesAndRestoresItsLastClock() {
        ClockEdgeDetector detector = ClockEdgeDetector.forEdge(StandardParameters.RISING);
        detector.start(Value.ZERO);
        Value saved = detector.previousClock();

        assertThat(detector.step(Value.ONE)).isTrue();
        detector.restorePreviousClock(saved);

        assertThat(detector.previousClock()).isEqualTo(Value.ZERO);
        assertThat(detector.step(Value.ONE)).as("the edge is seen again after the restore").isTrue();
    }
}
