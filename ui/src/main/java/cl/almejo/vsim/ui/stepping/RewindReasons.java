package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.Optional;

/**
 * Why a «retroceder» cannot go back now, as its tooltip says it (spec 2026-12-14-volver-atras-design §1): like the ▶
 * steps, only in «Paso a paso»; then the history must be on and keep something earlier, and the clock ones need a
 * clock. Empty text when it can. Pure, so the rules are tested without a view.
 */
final class RewindReasons {

    private RewindReasons() {
    }

    /** «Retroceder al evento anterior». */
    static String ofEventRewind(HistorySummary history, boolean stepMode) {
        return reason(history, stepMode).orElse("");
    }

    /** «Retroceder al flanco anterior» and «… un ciclo de reloj», which also need a clock. */
    static String ofClockRewind(HistorySummary history, boolean stepMode, boolean hasClock) {
        return reason(history, stepMode).orElseGet(() -> hasClock ? "" : Messages.text("history.reason.noClock"));
    }

    private static Optional<String> reason(HistorySummary history, boolean stepMode) {
        if (!stepMode) {
            return Optional.of(Messages.text("step.button.off"));
        }
        if (!history.enabled()) {
            return Optional.of(Messages.text("history.reason.off"));
        }
        if (!history.canRewind()) {
            return Optional.of(Messages.text("history.reason.oldest"));
        }
        return Optional.empty();
    }
}
