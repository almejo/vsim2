package cl.almejo.vsim.core.simulation;

import java.util.Arrays;
import java.util.Collection;

/**
 * Which part objects an {@link cl.almejo.vsim.core.simulation.history.EngineState} was taken from, in the engine's
 * order: the behaviour states and pin snapshots of the state are indexed by it. A state can be restored only into the
 * same parts (an edit that adds, removes or rebuilds one makes it invalid); two layouts are equal when they list the
 * same objects in the same order. Opaque outside the engine.
 */
public final class EngineLayout {

    private final ComponentInstance[] instances;

    EngineLayout(Collection<ComponentInstance> instances) {
        this.instances = instances.toArray(ComponentInstance[]::new);
    }

    /** Whether {@code current} lists exactly the part objects of this layout, in the same order. */
    boolean matches(Collection<ComponentInstance> current) {
        if (current.size() != instances.length) {
            return false;
        }
        int index = 0;
        for (ComponentInstance instance : current) {
            if (instances[index] != instance) {
                return false;
            }
            index++;
        }
        return true;
    }

    /** Rough bytes the layout holds (one reference per part). */
    public long estimatedBytes() {
        return (long) Long.BYTES * instances.length;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof EngineLayout layout && Arrays.equals(instances, layout.instances);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(instances);
    }
}
