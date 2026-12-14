package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.simulation.history.EngineState;

import java.util.Arrays;
import java.util.Objects;

/**
 * Compares two engine states that may come from two engines simulating the same circuit (whose part objects differ,
 * so {@link EngineState#equals} cannot be used: it compares the events' owners by identity): the events are compared
 * by kind and owner id instead. Says where the states first differ, or "none".
 */
final class StateDifference {

    private StateDifference() {
    }

    static String between(EngineState expected, EngineState actual) {
        if (!expected.position().equals(actual.position())) {
            return "position " + expected.position() + " / " + actual.position();
        }
        if (!sameQueue(expected.scheduler(), actual.scheduler())) {
            return "scheduler " + describe(expected.scheduler()) + " / " + describe(actual.scheduler());
        }
        for (int index = 0; index < expected.behaviors().size(); index++) {
            if (!expected.behaviors().get(index).equals(actual.behaviors().get(index))) {
                return "behavior " + index + ": " + expected.behaviors().get(index) + " / "
                        + actual.behaviors().get(index);
            }
            if (!expected.liveParameters().get(index).equals(actual.liveParameters().get(index))) {
                return "parameters " + index + ": " + expected.liveParameters().get(index) + " / "
                        + actual.liveParameters().get(index);
            }
        }
        for (int index = 0; index < expected.pins().size(); index++) {
            if (!expected.pins().get(index).equals(actual.pins().get(index))) {
                return "pin " + index;
            }
        }
        for (String net : expected.nets().keySet()) {
            if (!Objects.equals(expected.nets().get(net), actual.nets().get(net))) {
                return "net " + net + ": " + expected.nets().get(net) + " / " + actual.nets().get(net);
            }
        }
        return expected.pendingPause().equals(actual.pendingPause()) ? "none"
                : "pause " + expected.pendingPause() + " / " + actual.pendingPause();
    }

    private static boolean sameQueue(SchedulerState expected, SchedulerState actual) {
        return describe(expected).equals(describe(actual));
    }

    private static String describe(SchedulerState state) {
        return "[now " + state.now + ", run " + state.eventsRun + ", times " + state.timesRun + ", limit "
                + state.eventLimit + ", halt " + state.haltRequested + ", moments " + Arrays.toString(state.momentTimes)
                + " " + Arrays.toString(state.momentSizes) + ", drives " + Arrays.toString(state.driveValues)
                + ", work " + Arrays.stream(state.events).map(StateDifference::work).toList() + "]";
    }

    private static String work(Scheduler.Event event) {
        return event.getClass().getSimpleName() + "@" + (event.owner == null ? "" : event.owner.id);
    }
}
