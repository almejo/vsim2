package cl.almejo.vsim.core.simulation.history;

import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.SharingBehaviorState;
import cl.almejo.vsim.core.simulation.NetSnapshot;
import cl.almejo.vsim.core.simulation.PauseNotice;
import cl.almejo.vsim.core.simulation.PinSnapshot;
import cl.almejo.vsim.core.simulation.SchedulerState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What rebuilds an older {@link EngineState} from the next newer one (spec 2026-12-14-volver-atras-design §2, §4.1):
 * only the pieces of the older state that are not the very same objects in the newer one. «The same» is identity,
 * never equality: equal pieces taken at other moments hold other event objects (see {@link SchedulerState}), so an
 * unchanged piece is taken from the newer state only when it is the same object, and a rebuilt state is made of
 * exactly the objects the older state had. Both states must come from the same parts.
 */
public final class EngineDelta {

    /** Rough bytes of the delta's own object and fields. */
    private static final long FIXED_BYTES = 96;
    /** Rough bytes one kept entry of a sparse list costs besides its piece: its index and reference. */
    private static final long BYTES_PER_SPARSE_ENTRY = Integer.BYTES + Long.BYTES;
    /** Rough bytes one slot of a whole kept list costs besides its piece: its reference. */
    private static final long BYTES_PER_SLOT = Long.BYTES;

    private final Position position;
    private final SchedulerState scheduler;
    private final Optional<PauseNotice> pendingPause;
    private final Changes<BehaviorState> behaviors;
    private final Changes<Map<String, Object>> liveParameters;
    private final Changes<PinSnapshot> pins;
    /** The older nets that are not the newer ones' objects; all of them (the older map itself) when most changed. */
    private final Map<String, NetSnapshot> nets;
    private final boolean wholeNets;
    private final long estimatedBytes;

    private EngineDelta(EngineState older, EngineState newer) {
        position = older.position();
        scheduler = older.scheduler();
        pendingPause = older.pendingPause();
        behaviors = Changes.between(older.behaviors(), newer.behaviors());
        liveParameters = Changes.between(older.liveParameters(), newer.liveParameters());
        pins = Changes.between(older.pins(), newer.pins());
        Map<String, NetSnapshot> changedNets = new HashMap<>();
        older.nets().forEach((id, net) -> {
            if (newer.nets().get(id) != net) {
                changedNets.put(id, net);
            }
        });
        wholeNets = changedNets.size() * 2 > older.nets().size();
        nets = wholeNets ? older.nets() : Map.copyOf(changedNets);
        estimatedBytes = estimate(older, newer);
    }

    /**
     * The delta that rebuilds {@code older} from {@code newer}.
     *
     * @throws IllegalArgumentException when the two states come from other parts or other nets
     */
    public static EngineDelta between(EngineState older, EngineState newer) {
        Objects.requireNonNull(older, "older");
        Objects.requireNonNull(newer, "newer");
        if (!older.layout().equals(newer.layout()) || !older.nets().keySet().equals(newer.nets().keySet())) {
            throw new IllegalArgumentException("a delta needs two states of the same parts and nets");
        }
        return new EngineDelta(older, newer);
    }

    /** The older state, rebuilt from {@code newer}, the state this delta was made against. */
    public EngineState olderFrom(EngineState newer) {
        Map<String, NetSnapshot> olderNets;
        if (wholeNets) {
            olderNets = nets;
        } else if (nets.isEmpty()) {
            olderNets = newer.nets();
        } else {
            olderNets = new HashMap<>(newer.nets());
            olderNets.putAll(nets);
        }
        return new EngineState(position, newer.layout(), scheduler, behaviors.applyTo(newer.behaviors()),
                liveParameters.applyTo(newer.liveParameters()), pins.applyTo(newer.pins()), olderNets, pendingPause);
    }

    /** Rough bytes the delta holds on its own, for the history's memory limit. */
    public long estimatedBytes() {
        return estimatedBytes;
    }

    private long estimate(EngineState older, EngineState newer) {
        long bytes = FIXED_BYTES;
        if (older.scheduler() != newer.scheduler()) {
            bytes += older.scheduler().estimatedBytes();
        }
        bytes += behaviors.overheadBytes() + liveParameters.overheadBytes();
        for (int index : behaviors.indexes(older.behaviors().size())) {
            bytes += bytesNotShared(older.behaviors().get(index), newer.behaviors().get(index));
        }
        bytes += pins.overheadBytes() + (long) pins.count(older.pins().size()) * PinSnapshot.ESTIMATED_BYTES;
        long netBytes = NetSnapshot.ESTIMATED_BYTES + (wholeNets ? 0 : BYTES_PER_SLOT);
        return bytes + nets.size() * netBytes;
    }

    private static long bytesNotShared(BehaviorState older, BehaviorState newer) {
        return older instanceof SharingBehaviorState sharing
                ? sharing.estimatedBytesNotSharedWith(newer)
                : older.estimatedBytes();
    }

    /**
     * The entries of an older list that are not the newer list's objects: sparse (index and piece) when few changed,
     * the older list itself when most did.
     */
    private record Changes<T>(int[] indexes, List<T> values) {

        static <T> Changes<T> between(List<T> older, List<T> newer) {
            List<Integer> changed = new ArrayList<>();
            for (int index = 0; index < older.size(); index++) {
                if (older.get(index) != newer.get(index)) {
                    changed.add(index);
                }
            }
            if (changed.size() * 2 > older.size()) {
                return new Changes<>(null, older);
            }
            int[] indexes = changed.stream().mapToInt(Integer::intValue).toArray();
            List<T> values = changed.stream().map(older::get).toList();
            return new Changes<>(indexes, values);
        }

        boolean whole() {
            return indexes == null;
        }

        List<T> applyTo(List<T> newer) {
            if (whole()) {
                return values;
            }
            if (indexes.length == 0) {
                return newer;
            }
            List<T> older = new ArrayList<>(newer);
            for (int position = 0; position < indexes.length; position++) {
                older.set(indexes[position], values.get(position));
            }
            return older;
        }

        /** How many entries it keeps, of a list of {@code size}. */
        int count(int size) {
            return whole() ? size : indexes.length;
        }

        /** The indexes of the entries it keeps, of a list of {@code size}. */
        int[] indexes(int size) {
            if (!whole()) {
                return indexes;
            }
            int[] all = new int[size];
            for (int index = 0; index < size; index++) {
                all[index] = index;
            }
            return all;
        }

        /** What keeping the entries costs besides the pieces themselves. */
        long overheadBytes() {
            return whole() ? BYTES_PER_SLOT * values.size() : BYTES_PER_SPARSE_ENTRY * indexes.length;
        }
    }
}
