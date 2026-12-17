package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.value.Value;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * A part for the tests that look for a net's changes: its output goes through the values it is told at the times it is
 * told, and at some of them it may also ask for a pause. Everything is scheduled from the start, so it keeps no state.
 */
final class ScriptedSource implements Behavior {

    /** At {@code time} the output takes {@code value}. */
    record Drive(long time, Value value) {
    }

    private final List<Drive> drives;
    private final List<Long> pauses;

    private ScriptedSource(List<Drive> drives, List<Long> pauses) {
        this.drives = drives;
        this.pauses = pauses;
    }

    static FlatComponent of(String id, Value start, List<Long> pauses, Drive... drives) {
        return new FlatComponent(id, new ComponentType("test-scripted", ComponentCategory.DEBUG, new GridSize(2, 2),
                List.of(PinSpec.output("out", 2, 1, start.width())), List.of(), parameters -> new ScriptedSource(
                        Stream.concat(Stream.of(new Drive(0, start)),
                                Arrays.stream(drives)).toList(), pauses)), Map.of());
    }

    @Override
    public void initialize(BehaviorContext context) {
        drives.forEach(drive -> context.schedule(drive.time(), () -> context.drive(0, drive.value(), 0)));
        pauses.forEach(time -> context.schedule(time, () -> context.requestPause("test.pause", List.of())));
    }

    @Override
    public void inputChanged(BehaviorContext context, int pinIndex) {
        // it has no inputs
    }
}
