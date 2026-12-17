package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.Optional;

/**
 * Why a step forward («Avanzar…»), one backward («Retroceder…») or «Reproducir hacia atrás» (spec
 * 2026-12-14-volver-atras-design §1) cannot run now, as its tooltip says it: the steps all need a paused simulation;
 * then the event one needs something pending, the clock ones a clock, and what goes back a history that is on and keeps
 * something earlier. Empty when it can. Pure, so the rules are tested without a view.
 */
public final class StepReasons {

    private StepReasons() {
    }

    /** «Avanzar N t». */
    public static Optional<String> ofFixedStep(boolean running) {
        return whileRunning(running);
    }

    /** «Avanzar al próximo evento». */
    public static Optional<String> ofEventStep(boolean running, boolean somethingPending) {
        return whileRunning(running).or(() -> reasonUnless(somethingPending, "step.stable"));
    }

    /** «Avanzar al próximo flanco de reloj» and «Avanzar un ciclo de reloj». */
    public static Optional<String> ofClockStep(boolean running, boolean hasClock) {
        return whileRunning(running).or(() -> withoutClock(hasClock));
    }

    /** «Retroceder al evento anterior». */
    public static Optional<String> ofEventRewind(boolean running, HistorySummary history) {
        return whileRunning(running).or(() -> ofPlayBackward(history));
    }

    /** «Retroceder al flanco anterior» and «… un ciclo de reloj», which also need a clock. */
    public static Optional<String> ofClockRewind(boolean running, HistorySummary history, boolean hasClock) {
        return ofEventRewind(running, history).or(() -> withoutClock(hasClock));
    }

    /** «Reproducir hacia atrás», which a running simulation does not stop: only the past is missing. */
    public static Optional<String> ofPlayBackward(HistorySummary history) {
        return ofTravel(history)
                .or(() -> reasonUnless(history.canRewind(), "history.reason.oldest"));
    }

    /**
     * Dragging the waveforms' now, forward too: only a history that is on. A running simulation is no reason, the drag
     * pauses it, and neither is being at the oldest step, from where it goes forward.
     */
    public static Optional<String> ofTravel(HistorySummary history) {
        return reasonUnless(history.enabled(), "history.reason.off");
    }

    /** What the wire to watch is, as far as a step is concerned ({@code WatchedWire} says which it is). */
    public enum WireChoice {
        CHOSEN, NO_WIRE, DIFFERENT_NETS,
        /** A body tab showing no instance: nothing is simulated there. */
        NO_VALUES
    }

    /**
     * «Avanzar hasta que cambie» (spec 2026-12-16-hasta-que-cambie-un-cable §3.5), the first row that applies: a
     * running simulation, the wire (none, several nets, an instance to choose), nothing that drives it, no events left.
     */
    public static Optional<String> ofWireAdvance(boolean running, WireChoice wire, boolean driven,
                                                 boolean somethingPending) {
        return whileRunning(running).or(() -> ofWire(wire))
                .or(() -> reasonUnless(driven, "wireChange.reason.undriven"))
                .or(() -> reasonUnless(somethingPending, "step.stable"));
    }

    /**
     * «Retroceder hasta que cambie»: a running simulation, a history that is off, the oldest saved instant, then the
     * wire. Nothing drives it is no reason here: what the history saved may have changed.
     */
    public static Optional<String> ofWireRewind(boolean running, HistorySummary history, WireChoice wire) {
        return whileRunning(running).or(() -> ofPlayBackward(history)).or(() -> ofWire(wire));
    }

    /** «Avanzar» and «Retroceder hasta que cambie» while the simulation runs: the same reason, whatever the wire. */
    public static Optional<String> ofWireStepWhileRunning() {
        return whileRunning(true);
    }

    private static Optional<String> ofWire(WireChoice wire) {
        return switch (wire) {
            case CHOSEN -> Optional.empty();
            case NO_WIRE -> Optional.of(Messages.text("wireChange.reason.noWire"));
            case DIFFERENT_NETS -> Optional.of(Messages.text("wireChange.reason.severalNets"));
            case NO_VALUES -> Optional.of(Messages.text("inside.noValuesHint"));
        };
    }

    private static Optional<String> whileRunning(boolean running) {
        return reasonUnless(!running, "step.reason.running");
    }

    private static Optional<String> withoutClock(boolean hasClock) {
        return reasonUnless(hasClock, "step.reason.noClock");
    }

    private static Optional<String> reasonUnless(boolean possible, String reasonKey) {
        return possible ? Optional.empty() : Optional.of(Messages.text(reasonKey));
    }
}
