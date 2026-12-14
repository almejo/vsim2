package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.standard.MemoryBehavior;
import cl.almejo.vsim.core.simulation.history.HistoryClearReason;

import java.util.Map;
import java.util.Optional;

/**
 * What an update did to the simulated parts, judged for the history of «volver atrás» (spec
 * 2026-12-14-volver-atras-design §4.6): the parts before and after it (by id), whether every net still joins the same
 * pins, and whether it ran events or handed a Switch a new value (work no input log holds).
 */
record CircuitChange(Map<String, ComponentInstance> before, Map<String, ComponentInstance> after, boolean sameWiring,
                     boolean ranEvents) {

    /**
     * Why the history must be cleared: none when the simulation saw nothing (the same part objects, wiring and no
     * work done), a memory edit when the only parts built again are memories of the same kind (new contents, a linked
     * file reloaded), an edit otherwise.
     */
    Optional<HistoryClearReason> clearReason() {
        if (!sameWiring || !before.keySet().equals(after.keySet())) {
            return Optional.of(HistoryClearReason.EDIT);
        }
        boolean rebuilt = false;
        for (Map.Entry<String, ComponentInstance> entry : after.entrySet()) {
            ComponentInstance previous = before.get(entry.getKey());
            if (previous == entry.getValue()) {
                continue;
            }
            if (!isMemoryRebuilt(previous, entry.getValue())) {
                return Optional.of(HistoryClearReason.EDIT);
            }
            rebuilt = true;
        }
        if (rebuilt) {
            return Optional.of(HistoryClearReason.MEMORY_EDIT);
        }
        return ranEvents ? Optional.of(HistoryClearReason.EDIT) : Optional.empty();
    }

    private static boolean isMemoryRebuilt(ComponentInstance previous, ComponentInstance current) {
        return previous.behavior instanceof MemoryBehavior && current.behavior instanceof MemoryBehavior
                && previous.type.id().equals(current.type.id());
    }
}
