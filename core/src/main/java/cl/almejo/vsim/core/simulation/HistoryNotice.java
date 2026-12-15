package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.simulation.history.HistoryClearReason;

import java.util.Objects;
import java.util.Optional;

/**
 * What happened to the history of «volver atrás» that the status bar says once (spec 2026-12-14-volver-atras-design
 * §4.5, §4.6): it was cleared, and why ({@code clearReason}), or, when empty, an input after a rewind discarded the
 * saved future. Only said when something was lost: clearing a history that kept nothing is not news. A newer notice
 * has a greater {@code sequence}.
 */
public record HistoryNotice(long sequence, Optional<HistoryClearReason> clearReason) {

    public HistoryNotice {
        Objects.requireNonNull(clearReason, "clearReason");
    }

    /** Whether it says that an input discarded the saved future (and not that the history was cleared). */
    public boolean futureDiscarded() {
        return clearReason.isEmpty();
    }
}
