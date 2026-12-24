package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.ChangeRequest;
import cl.almejo.vsim.core.simulation.NetChangeProgress;
import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.simulation.NetChangeRequest;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A simulation thread by hand for the tests of a search: what it was asked, how far it got, how it ended. */
final class FakeSearchEngine implements WireSearchSession.Engine {

    private final List<ChangeRequest> asked = new ArrayList<>();
    private Optional<NetChangeProgress> progress = Optional.empty();
    private Optional<NetChangeReport> latest = Optional.empty();
    private long userPauses;
    private final List<ChangeRequest> stopped = new ArrayList<>();
    private long sequence;

    @Override
    public void search(ChangeRequest request) {
        asked.add(request);
    }

    @Override
    public void stop(ChangeRequest request) {
        stopped.add(request);
    }

    @Override
    public Optional<NetChangeReport> latest() {
        return latest;
    }

    @Override
    public Optional<NetChangeProgress> progress() {
        return progress;
    }

    @Override
    public long userPauses() {
        return userPauses;
    }

    /** The wire searches asked. */
    List<NetChangeRequest> asked() {
        return wires(asked);
    }

    /** Every search asked, of any kind. */
    List<ChangeRequest> askedOfAnyKind() {
        return asked;
    }

    private static List<NetChangeRequest> wires(List<ChangeRequest> requests) {
        return requests.stream().map(NetChangeRequest.class::cast).toList();
    }

    int stops() {
        return stopped.size();
    }

    /** The requests whose search was asked to stop. */
    List<NetChangeRequest> stopped() {
        return wires(stopped);
    }

    /** The search got to {@code time}. */
    void goesOn(ChangeRequest request, long time) {
        progress = Optional.of(new NetChangeProgress(request, time));
    }

    /** The search ended with a report. */
    void ends(ChangeRequest request, Outcome outcome, long time) {
        progress = Optional.empty();
        latest = Optional.of(new NetChangeReport(++sequence, request, outcome, Value.ZERO, Value.ONE, time));
    }

    /** The search ended with no report (a failure, a restart). */
    void givesUp() {
        progress = Optional.empty();
    }

    /** Somebody pressed «Pausar». */
    void pauseOnce() {
        userPauses++;
    }
}
