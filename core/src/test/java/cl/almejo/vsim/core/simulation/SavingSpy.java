package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.geometry.GridSize;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** A part that counts how many times the engine saved its state (the history off must save nothing). */
final class SavingSpy {

    static final String TYPE = "test-saving-spy";

    private final AtomicInteger saves = new AtomicInteger();

    ComponentType type() {
        return new ComponentType(TYPE, ComponentCategory.DEBUG, new GridSize(2, 2),
                List.of(PinSpec.input("in", 0, 1)), List.of(), parameters -> new SpyPart(saves));
    }

    int saves() {
        return saves.get();
    }

    private record SpyPart(AtomicInteger saves) implements Behavior {

        @Override
        public void initialize(BehaviorContext context) {
            // nothing to drive
        }

        @Override
        public void inputChanged(BehaviorContext context, int pinIndex) {
            // it only watches
        }

        @Override
        public BehaviorState saveState() {
            saves.incrementAndGet();
            return BehaviorState.NONE;
        }
    }
}
