package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.NetChangeProgress;
import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.Optional;

/**
 * What a search for a wire's change says (spec 2026-12-16-hasta-que-cambie-un-cable §3.3 and §3.4): the strip while it
 * goes on, the notice of each way it can end without a change, and the names of the two actions. The wire is always
 * the one the request carried ({@code label}), even when the circuit was edited meanwhile. Times are grouped as the
 * status bar groups them. Pure.
 */
final class NetChangeText {

    private NetChangeText() {
    }

    /** «Buscando el próximo cambio de «Lleno»… t = 12.345» (the strip), or the previous change backward. */
    static String searching(NetChangeProgress progress) {
        String key = progress.request().backward() ? "wireChange.searching.backward" : "wireChange.searching.forward";
        return Messages.format(key, progress.request().label(), progress.time());
    }

    /**
     * The notice of a search that did not end on a change, said once. Empty for {@code FOUND} (the status text says
     * it, {@link StepStatusText#ofChange}) and for {@code PAUSED} (the part that paused says it, as always).
     */
    static Optional<String> of(NetChangeReport report) {
        String label = report.request().label();
        return switch (report.outcome()) {
            case FOUND, PAUSED -> Optional.empty();
            case STABLE -> Optional.of(Messages.format("wireChange.notice.stable", label));
            case LIMIT -> Optional.of(Messages.format("wireChange.notice.limit", label, report.time()));
            case STOPPED -> Optional.of(report.request().backward()
                    ? Messages.format("wireChange.notice.stoppedBack", label)
                    : Messages.format("wireChange.notice.stopped", label, report.time()));
            case NOTHING_EARLIER -> Optional.of(Messages.format("wireChange.notice.nothingEarlier", label,
                    report.time()));
        };
    }

    /** «Avanzar hasta que cambie «Lleno»» for the tooltip and the menu; without a wire, the plain name. */
    static String actionName(boolean backward, Optional<String> wireName) {
        String plain = backward ? "action.rewindToWireChange" : "action.advanceToWireChange";
        return wireName.map(name -> Messages.format(plain + ".named", name)).orElseGet(() -> Messages.text(plain));
    }
}
