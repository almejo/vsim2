package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.waveform.TimeAxis;

/** The history label of «Paso a paso» (spec 2026-12-14-volver-atras-design §1, §4.10). Pure. */
final class HistoryStatusText {

    private static final double BYTES_PER_MEGABYTE = 1024.0 * 1024;

    private HistoryStatusText() {
    }

    /**
     * «Historia: 1 234 pasos · 12 MB de 64 MB»; «Historia: vacía» when it keeps no step (just switched on, or cleared);
     * nothing with the history off.
     */
    static String of(HistorySummary summary) {
        if (!summary.enabled()) {
            return "";
        }
        if (summary.steps() == 0) {
            return Messages.text("history.status.empty");
        }
        return Messages.format("history.status", summary.steps(), TimeAxis.format(summary.steps()),
                megabytes(summary.bytes()), megabytes(summary.limitBytes()));
    }

    private static String megabytes(long bytes) {
        return Messages.format("history.megabytes", bytes / BYTES_PER_MEGABYTE);
    }
}
