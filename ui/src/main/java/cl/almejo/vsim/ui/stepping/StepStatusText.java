package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.ClockEdge;
import cl.almejo.vsim.core.simulation.StepResult;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.waveform.TimeAxis;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;

/** The text after a step or a rewind: where it left the simulation, what comes next (M6.1-B, spec §4.1). Pure. */
final class StepStatusText {

    /** The typographic minus sign, as a time going back reads in «(−10)». */
    private static final char MINUS = '\u2212';
    private static final String SEPARATOR = " · ";

    private StepStatusText() {
    }

    /**
     * «próximo: 1 235», short so it fits the status bar of a 1280 px window; «(+1 000) · …» right after a step that
     * jumped (the latest step ended at {@code time} and moved time; «(−1 000)» when a rewind moved it back), «(+10) ·
     * flanco de subida · …» right after an edge step; the stable text when nothing is pending. The time itself is not
     * repeated: the status bar says it.
     */
    static String of(long time, StepResult latestStep, OptionalLong nextEventTime) {
        return of(time, latestStep, nextEventTime, "step.next");
    }

    /** As {@link #of}, in full («próximo evento: t = 1 235»): the tooltip. */
    static String inFull(long time, StepResult latestStep, OptionalLong nextEventTime) {
        return of(time, latestStep, nextEventTime, "step.nextEvent");
    }

    private static String of(long time, StepResult latestStep, OptionalLong nextEventTime, String nextKey) {
        if (nextEventTime.isEmpty()) {
            return Messages.text("step.stable");
        }
        List<String> parts = new ArrayList<>();
        if (latestStep.time() == time) {
            if (latestStep.time() != latestStep.fromTime()) {
                parts.add(jump(latestStep.time() - latestStep.fromTime()));
            }
            latestStep.edge().map(StepStatusText::edgeText).ifPresent(parts::add);
        }
        parts.add(Messages.format(nextKey, TimeAxis.format(nextEventTime.getAsLong())));
        return String.join(SEPARATOR, parts);
    }

    /** «(+1 000)» after a step forward, «(−1 000)» after a rewind («volver atrás»). */
    private static String jump(long units) {
        return units > 0 ? "(+" + TimeAxis.format(units) + ")" : "(" + MINUS + TimeAxis.format(-units) + ")";
    }

    private static String edgeText(ClockEdge edge) {
        return switch (edge) {
            case RISING -> Messages.text("step.edge.rising");
            case FALLING -> Messages.text("step.edge.falling");
            case BOTH -> Messages.text("step.edge.both");
        };
    }
}
