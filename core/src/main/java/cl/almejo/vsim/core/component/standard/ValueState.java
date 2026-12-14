package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.value.Value;

/** The saved state of a behaviour that keeps one {@link Value} (a clock, a switch, a LED, a display…). */
record ValueState(Value value) implements BehaviorState {

    /** Rough size of one {@link Value} with its record header. */
    static final long VALUE_BYTES = 48L;

    @Override
    public long estimatedBytes() {
        return VALUE_BYTES;
    }
}
