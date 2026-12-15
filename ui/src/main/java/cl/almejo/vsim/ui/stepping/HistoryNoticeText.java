package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.HistoryNotice;
import cl.almejo.vsim.core.simulation.history.HistoryClearReason;
import cl.almejo.vsim.ui.i18n.Messages;

/** The status-bar sentence of a clearing of the history or a discarding of its future (spec §4.6). Pure. */
final class HistoryNoticeText {

    private HistoryNoticeText() {
    }

    static String of(HistoryNotice notice) {
        return notice.clearReason().map(HistoryNoticeText::cleared)
                .orElseGet(() -> Messages.text("history.futureDiscarded"));
    }

    private static String cleared(HistoryClearReason reason) {
        return switch (reason) {
            case EDIT -> Messages.text("history.cleared.edit");
            case RESTART -> Messages.text("history.cleared.restart");
            case MEMORY_EDIT -> Messages.text("history.cleared.memoryEdit");
            case TURNED_OFF -> Messages.text("history.cleared.turnedOff");
        };
    }
}
