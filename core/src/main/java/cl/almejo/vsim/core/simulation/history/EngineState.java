package cl.almejo.vsim.core.simulation.history;

import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.simulation.EngineLayout;
import cl.almejo.vsim.core.simulation.NetSnapshot;
import cl.almejo.vsim.core.simulation.PauseNotice;
import cl.almejo.vsim.core.simulation.PinSnapshot;
import cl.almejo.vsim.core.simulation.SchedulerState;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A restorable photo of the whole engine at one {@link Position} («volver atrás», spec
 * 2026-12-14-volver-atras-design §4.1, §4.3): taken by {@code SimulationEngine.saveState()} and put back by
 * {@code SimulationEngine.restoreState(EngineState)}, after which the engine runs exactly as it did from that
 * position. Immutable; its parts are immutable too and are shared freely (with other states, and the events and
 * values with the live engine), so a backward delta can keep only the entries that differ.
 *
 * @param position      where the engine was: events run and time
 * @param layout        the part objects it was taken from; {@code behaviors}, {@code liveParameters} and
 *                      {@code pins} are indexed by its order (pins part after part, each part's in pin order)
 * @param scheduler     the event queue
 * @param behaviors     each part's {@link BehaviorState}, by part index
 * @param liveParameters each part's parameters as last handed to it (a Switch's «Valor» changes them), by part index
 * @param pins          every pin's drive state
 * @param nets          every net's state by net id (also the private nets of unconnected pins)
 * @param pendingPause  the pause a part asked for that nobody took yet
 */
public record EngineState(Position position, EngineLayout layout, SchedulerState scheduler,
                          List<BehaviorState> behaviors, List<Map<String, Object>> liveParameters,
                          List<PinSnapshot> pins, Map<String, NetSnapshot> nets, Optional<PauseNotice> pendingPause) {

    /** Rough bytes of the state's own object and its lists' headers. */
    private static final long FIXED_BYTES = 128;
    /** Rough bytes per part for its slots in {@code behaviors} and {@code liveParameters} (the maps are shared). */
    private static final long BYTES_PER_PART = 2L * Long.BYTES;

    public EngineState {
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(layout, "layout");
        Objects.requireNonNull(scheduler, "scheduler");
        Objects.requireNonNull(pendingPause, "pendingPause");
        behaviors = List.copyOf(behaviors);
        liveParameters = List.copyOf(liveParameters);
        pins = List.copyOf(pins);
        nets = Map.copyOf(nets);
        if (behaviors.size() != liveParameters.size()) {
            throw new IllegalArgumentException(behaviors.size() + " behaviour states but " + liveParameters.size()
                    + " parameter maps");
        }
    }

    /** Rough number of bytes this state holds, for the history's memory limit. */
    public long estimatedBytes() {
        long bytes = FIXED_BYTES + layout.estimatedBytes() + scheduler.estimatedBytes()
                + BYTES_PER_PART * behaviors.size()
                + PinSnapshot.ESTIMATED_BYTES * pins.size()
                + NetSnapshot.ESTIMATED_BYTES * nets.size();
        for (BehaviorState behavior : behaviors) {
            bytes += behavior.estimatedBytes();
        }
        return bytes;
    }
}
