package cl.almejo.vsim.core.component;

/**
 * Immutable copy of a behaviour's internal state at one instant, taken for «volver atrás» (spec
 * 2026-12-14-volver-atras-design §4.2). Unchanged parts may be shared with the live behaviour or with other states
 * (memory pages by reference) as long as neither side mutates them. Value equality: two states are equal when
 * restoring either gives the same behaviour.
 */
public interface BehaviorState {

    /** The state of a behaviour that keeps nothing between events. */
    BehaviorState NONE = () -> 0L;

    /** Rough number of bytes this state holds that it does not share, for the history's memory limit. */
    long estimatedBytes();
}
