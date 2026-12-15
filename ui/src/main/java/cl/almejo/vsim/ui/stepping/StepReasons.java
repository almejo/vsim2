package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.Optional;

/**
 * Why a step forward («Avanzar…») or backward («Retroceder…», spec 2026-12-14-volver-atras-design §1) cannot run now,
 * as its tooltip says it: they all need a paused simulation; then the event one needs something pending, the clock
 * ones a clock, and the rewinds a history that is on and keeps something earlier. Empty text when it can. Pure, so the
 * rules are tested without a view.
 */
final class StepReasons {

    private StepReasons() {
    }

    /** «Avanzar al próximo evento». */
    static String ofEventStep(boolean running, boolean somethingPending) {
        return whileRunning(running).orElseGet(() -> somethingPending ? "" : Messages.text("step.stable"));
    }

    /** «Avanzar al próximo flanco de reloj» and «Avanzar un ciclo de reloj». */
    static String ofClockStep(boolean running, boolean hasClock) {
        return whileRunning(running).orElseGet(() -> withoutClock(hasClock));
    }

    /** «Retroceder al evento anterior». */
    static String ofEventRewind(boolean running, HistorySummary history) {
        return whileRunning(running).or(() -> withoutPast(history)).orElse("");
    }

    /** «Retroceder al flanco anterior» and «… un ciclo de reloj», which also need a clock. */
    static String ofClockRewind(boolean running, HistorySummary history, boolean hasClock) {
        return whileRunning(running).or(() -> withoutPast(history)).orElseGet(() -> withoutClock(hasClock));
    }

    private static Optional<String> whileRunning(boolean running) {
        return running ? Optional.of(Messages.text("step.reason.running")) : Optional.empty();
    }

    private static Optional<String> withoutPast(HistorySummary history) {
        if (!history.enabled()) {
            return Optional.of(Messages.text("history.reason.off"));
        }
        return history.canRewind() ? Optional.empty() : Optional.of(Messages.text("history.reason.oldest"));
    }

    private static String withoutClock(boolean hasClock) {
        return hasClock ? "" : Messages.text("step.reason.noClock");
    }
}
