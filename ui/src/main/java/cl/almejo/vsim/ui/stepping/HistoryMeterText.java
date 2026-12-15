package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.waveform.TimeAxis;

/**
 * What the history meter of the status bar says (spec 2026-12-14-volver-atras-design §1, §4.10): the memory the
 * circuit's history keeps against its limit («12 / 64 MB»), how full it is, and in its tooltip the steps kept and the
 * oldest time. Pure, so it is tested without a view.
 */
final class HistoryMeterText {

    private static final double BYTES_PER_MEGABYTE = 1024.0 * 1024;

    private HistoryMeterText() {
    }

    /** «12 / 64 MB». */
    static String amount(HistorySummary summary) {
        return Messages.format("history.meter.amount", summary.bytes() / BYTES_PER_MEGABYTE,
                summary.limitBytes() / BYTES_PER_MEGABYTE);
    }

    /** The bytes kept over the limit, 0 to 1 (an estimate may pass the limit for a moment: then 1). */
    static double fraction(HistorySummary summary) {
        if (summary.limitBytes() <= 0) {
            return 0;
        }
        return Math.min(1.0, (double) summary.bytes() / summary.limitBytes());
    }

    /**
     * «Historia para volver atrás: 1 234 pasos guardados, el más antiguo en t = 40»; «…: nada guardado todavía» when
     * nothing earlier can be gone back to.
     */
    static String tooltip(HistorySummary summary) {
        if (summary.steps() == 0 && !summary.canRewind()) {
            return Messages.text("history.meter.tooltip.empty");
        }
        long oldest = summary.oldest().map(Position::time).orElse(0L);
        return Messages.format("history.meter.tooltip", summary.steps(), TimeAxis.format(summary.steps()),
                TimeAxis.format(oldest));
    }
}
