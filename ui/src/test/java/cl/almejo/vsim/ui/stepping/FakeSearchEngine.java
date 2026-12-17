package cl.almejo.vsim.ui.stepping;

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

    private final List<NetChangeRequest> asked = new ArrayList<>();
    private Optional<NetChangeProgress> progress = Optional.empty();
    private Optional<NetChangeReport> latest = Optional.empty();
    private long userPauses;
    private final List<NetChangeRequest> stopped = new ArrayList<>();
    private long sequence;

    @Override
    public void search(NetChangeRequest request) {
        asked.add(request);
    }

    @Override
    public void stop(NetChangeRequest request) {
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

    List<NetChangeRequest> asked() {
        return asked;
    }

    int stops() {
        return stopped.size();
    }

    /** The requests whose search was asked to stop. */
    List<NetChangeRequest> stopped() {
        return stopped;
    }

    /** The search got to {@code time}. */
    void goesOn(NetChangeRequest request, long time) {
        progress = Optional.of(new NetChangeProgress(request, time));
    }

    /** The search ended with a report. */
    void ends(NetChangeRequest request, Outcome outcome, long time) {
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
