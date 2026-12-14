package cl.almejo.vsim.core.component;

/**
 * A {@link BehaviorState} whose big parts can be shared with a later state of the same behaviour (memory pages, a
 * Terminal's scrollback), so the history's backward deltas (spec 2026-12-14-volver-atras-design §4.1, §4.7) count only
 * what an older state holds on its own.
 */
public interface SharingBehaviorState extends BehaviorState {

    /**
     * Rough bytes this state holds that {@code newer}, a later state of the same behaviour, does not share with it.
     * Zero when both are the same object; {@link #estimatedBytes()} when {@code newer} is of another kind.
     */
    long estimatedBytesNotSharedWith(BehaviorState newer);
}
