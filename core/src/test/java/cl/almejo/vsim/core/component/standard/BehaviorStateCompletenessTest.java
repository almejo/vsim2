package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A behaviour with state cannot forget the «volver atrás» contract: every registered component type is driven through
 * random events, saved, driven on and restored, and then it must show what it showed and save what it saved. A type
 * that keeps something it does not put in its {@link Behavior#saveState} fails here.
 */
class BehaviorStateCompletenessTest {

    /**
     * Behaviours whose state is saved in another task of the same feature (the state machine, the memories and the
     * terminals); T2b and T3 remove their entries. Same list as the exceptions of {@code SourceRulesTest}.
     */
    private static final Set<String> NOT_YET = Set.of("MemoryBehavior", "KeyboardBehavior", "TerminalBehavior",
            "Uart16550Behavior", "StateMachineBehavior");

    @Test
    void everyRegisteredTypeRestoresWhatItSaved() {
        List<String> checked = new ArrayList<>();
        List<String> forgotten = new ArrayList<>();
        for (ComponentType type : StandardComponentTypes.registry().all()) {
            if (!canBeBuiltWithDefaults(type) || NOT_YET.contains(behaviorOf(type).getClass().getSimpleName())) {
                continue;
            }
            checked.add(type.id());
            if (!restoresWhatItSaved(type)) {
                forgotten.add(type.id());
            }
        }

        assertThat(forgotten).as("types whose restore does not bring back what they saved").isEmpty();
        assertThat(checked).as("the walk really reached the stateful types").contains(StandardComponentTypes.CLOCK,
                StandardComponentTypes.COUNTER, StandardComponentTypes.REGISTER, StandardComponentTypes.LED,
                StandardComponentTypes.TIME_DIAGRAM, StandardComponentTypes.AND);
    }

    private static boolean canBeBuiltWithDefaults(ComponentType type) {
        try {
            behaviorOf(type);
            return true;
        } catch (RuntimeException exception) {
            // A type that needs parameters nobody gave (a library part): the engine tests cover those.
            return false;
        }
    }

    private static Behavior behaviorOf(ComponentType type) {
        return type.createBehavior(Map.of());
    }

    private static boolean restoresWhatItSaved(ComponentType type) {
        BehaviorDriver driver = new BehaviorDriver(type, Map.of());
        Behavior behavior = driver.behavior();
        driver.defineInputs().randomSteps(11, 80);
        BehaviorState saved = behavior.saveState();
        VisibleState shown = behavior.visibleState();

        driver.randomSteps(12, 80);
        behavior.restoreState(saved);

        return behavior.saveState().equals(saved) && behavior.visibleState().equals(shown);
    }
}
