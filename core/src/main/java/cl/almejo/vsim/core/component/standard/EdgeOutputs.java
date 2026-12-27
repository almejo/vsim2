package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.value.Value;

import java.util.Arrays;
import java.util.List;

/**
 * What a clocked part has put on its pins, for the part that takes its place while the simulation goes on. The outputs
 * move a little after the edge. A part replaced at the very instant of an edge leaves them on their way, and the new
 * one must not put them out early: a memory that answers at that edge would see them too soon. So this remembers what
 * the pins had before the last edge, and {@link #putBackAtTheEdge} (or {@link #putBack}, for a part whose outputs move
 * at different times) shows it again.
 *
 * <p>Belongs to the simulation thread.
 */
final class EdgeOutputs {

    /** A time long before any edge. */
    static final long NEVER = Long.MIN_VALUE / 2;

    /** What the pins were last given, by pin index; null for a pin that was given nothing (an input). */
    private Value[] given;
    /** The same just before the last edge, and what was put out at once after it: what they have until it arrives. */
    private Value[] beforeEdge;
    private long edgeTime = NEVER;

    EdgeOutputs(int pinCount) {
        given = new Value[pinCount];
        beforeEdge = new Value[pinCount];
    }

    /** An edge begins now: what the pins have is what they had before it. */
    void beginEdge(BehaviorContext context) {
        edgeTime = context.now();
        System.arraycopy(given, 0, beforeEdge, 0, given.length);
    }

    void drive(BehaviorContext context, int pinIndex, Value value, long delay) {
        given[pinIndex] = value;
        if (delay == 0) {
            beforeEdge[pinIndex] = value;
        }
        context.drive(pinIndex, value, delay);
    }

    /**
     * When the last edge is right now, puts on the pins, at once, what they had before it. Whether it was: then what
     * the edge changes is still to be put out, with its delay.
     */
    boolean putBackAtTheEdge(BehaviorContext context) {
        return putBackAtTheEdge(context, beforeEdge.length);
    }

    /** {@link #putBackAtTheEdge(BehaviorContext)} for a part that has only the first {@code pinCount} pins now. */
    boolean putBackAtTheEdge(BehaviorContext context, int pinCount) {
        if (context.now() != edgeTime) {
            return false;
        }
        for (int pinIndex = 0; pinIndex < pinCount; pinIndex++) {
            putBack(context, pinIndex);
        }
        return true;
    }

    /** How long ago the last edge was; a very long time when there was none. */
    long sinceEdge(BehaviorContext context) {
        return context.now() - edgeTime;
    }

    /** Puts on {@code pinIndex}, at once, what it had before the last edge; nothing for a pin never given anything. */
    void putBack(BehaviorContext context, int pinIndex) {
        if (beforeEdge[pinIndex] != null) {
            context.drive(pinIndex, beforeEdge[pinIndex], 0);
        }
    }

    /** Everything it remembers; the lists may hold nulls, for the inputs. */
    record Snapshot(List<Value> given, List<Value> beforeEdge, long edgeTime) {
    }

    Snapshot save() {
        return new Snapshot(Arrays.asList(given.clone()), Arrays.asList(beforeEdge.clone()), edgeTime);
    }

    void restore(Snapshot saved) {
        given = saved.given().toArray(Value[]::new);
        beforeEdge = saved.beforeEdge().toArray(Value[]::new);
        edgeTime = saved.edgeTime();
    }
}
