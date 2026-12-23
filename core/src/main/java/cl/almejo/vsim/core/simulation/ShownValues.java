package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.GameBoyCartridgeBehavior;
import cl.almejo.vsim.core.component.standard.GameBoyCoreBehavior;
import cl.almejo.vsim.core.component.standard.GameBoySoundBehavior;
import cl.almejo.vsim.core.component.standard.GameBoySystemBehavior;
import cl.almejo.vsim.core.component.standard.GameBoyVideoBehavior;
import cl.almejo.vsim.core.value.Value;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * What the window shows of an engine's nets and parts, read at one instant after another: each {@link #read()} says
 * only what differs from the reading before it. «Play hacia atrás» takes one per instant, so a big circuit costs a pass
 * over its nets and parts and what changed, never a whole {@link SimulationSnapshot} each time. The circuit must stay
 * the same between readings. Simulation thread only.
 */
final class ShownValues {

    /**
     * The nets and the parts (by index) that changed since the reading before, with what each one had then. Arrays on
     * purpose, not copied: there is one per instant of the history, read in one pass. Nobody changes them once
     * {@link #read()} gave them, and differences are never compared.
     */
    record Difference(int[] nets, Value[] valuesBefore, int[] parts, VisibleState[] statesBefore) {
    }

    private final SimulationEngine engine;
    private final RuntimeNet[] nets;
    private final ComponentInstance[] parts;
    private final Value[] values;
    private final VisibleState[] states;
    private List<Problem> problems;
    private boolean conflict;
    private boolean conflictBefore;
    /** A part whose problems follow the simulation, not the wiring, changed what it shows in this reading. */
    private boolean coreChanged;
    /** The live values after {@link #liveValuesSequence} inputs; only an input changes them. */
    private Map<String, Map<String, Object>> liveValues = Map.of();
    private long liveValuesSequence = -1;
    // what the reading in progress found changed, filled from the start
    private final int[] changedNets;
    private final Value[] valuesBefore;
    private final int[] changedParts;
    private final VisibleState[] statesBefore;

    ShownValues(SimulationEngine engine) {
        this.engine = engine;
        this.nets = engine.runtimeNets().toArray(RuntimeNet[]::new);
        this.parts = engine.parts().toArray(ComponentInstance[]::new);
        this.values = new Value[nets.length];
        this.states = new VisibleState[parts.length];
        this.problems = engine.problems();
        this.conflict = true; // the first reading looks at them again
        this.changedNets = new int[nets.length];
        this.valuesBefore = new Value[nets.length];
        this.changedParts = new int[parts.length];
        this.statesBefore = new VisibleState[parts.length];
        for (int index = 0; index < nets.length; index++) {
            values[index] = nets[index].value;
        }
        for (int index = 0; index < parts.length; index++) {
            states[index] = parts[index].behavior.visibleState();
        }
    }

    /** The sound the parts made since the last call (see {@link SimulationEngine#takeSound}). */
    Map<String, int[]> takeSound() {
        return engine.takeSound();
    }

    /** Throws away the sound made since the last call: what a walk without frames made. */
    void discardSound() {
        engine.discardSound();
    }

    /** Reads the engine as it is now and says what changed since the last reading. */
    Difference read() {
        int netCount = readNets();
        int partCount = readParts();
        if (conflict || conflictBefore || coreChanged) {
            readProblems();
        }
        return new Difference(Arrays.copyOf(changedNets, netCount), Arrays.copyOf(valuesBefore, netCount),
                Arrays.copyOf(changedParts, partCount), Arrays.copyOf(statesBefore, partCount));
    }

    private int readNets() {
        int count = 0;
        conflictBefore = conflict;
        conflict = false;
        for (int index = 0; index < nets.length; index++) {
            Value value = nets[index].value;
            conflict |= value.conflict();
            if (value != values[index] && !value.equals(values[index])) {
                changedNets[count] = index;
                valuesBefore[count] = values[index];
                values[index] = value;
                count++;
            }
        }
        return count;
    }

    /**
     * Only a conflict or a Game Boy core, video or system moves the problems: the others are of the wiring, which
     * stays.
     */
    private void readProblems() {
        List<Problem> now = engine.problems();
        problems = now.equals(problems) ? problems : now;
    }

    private int readParts() {
        int count = 0;
        coreChanged = false;
        for (int index = 0; index < parts.length; index++) {
            VisibleState state = parts[index].behavior.visibleState();
            if (state != states[index] && !state.equals(states[index])) {
                coreChanged |= parts[index].behavior instanceof GameBoyCoreBehavior
                        || parts[index].behavior instanceof GameBoyVideoBehavior
                        || parts[index].behavior instanceof GameBoySystemBehavior
                        || parts[index].behavior instanceof GameBoyCartridgeBehavior
                        || parts[index].behavior instanceof GameBoySoundBehavior;
                changedParts[count] = index;
                statesBefore[count] = states[index];
                states[index] = state;
                count++;
            }
        }
        return count;
    }

    /**
     * The raw parameters of the parts with a live value ({@link SimulationEngine#liveValueParameters()}) where the
     * engine stands, with {@code inputSequence} inputs applied: the same map while no input changes them.
     */
    Map<String, Map<String, Object>> liveValues(long inputSequence) {
        if (inputSequence != liveValuesSequence) {
            Map<String, Map<String, Object>> now = engine.liveValueParameters();
            liveValues = now.equals(liveValues) ? liveValues : Collections.unmodifiableMap(now);
            liveValuesSequence = inputSequence;
        }
        return liveValues;
    }

    /** The problems at the last reading: the same list while they stay equal. */
    List<Problem> problems() {
        return problems;
    }

    /** Every net's value at the last reading, by index. */
    Value[] values() {
        return values.clone();
    }

    /** Every part's visible state at the last reading, by index. */
    VisibleState[] states() {
        return states.clone();
    }

    /** The visible state part {@code index} had at the last reading. */
    VisibleState state(int index) {
        return states[index];
    }

    int netCount() {
        return nets.length;
    }

    int partCount() {
        return parts.length;
    }

    /** The id of net {@code index}. */
    String netId(int index) {
        return nets[index].id;
    }

    /** The other ids a snapshot publishes net {@code index} under. */
    List<String> netAliases(int index) {
        return nets[index].aliases;
    }

    String partId(int index) {
        return parts[index].id;
    }
}
