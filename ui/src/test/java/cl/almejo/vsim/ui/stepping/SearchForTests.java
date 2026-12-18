package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.simulation.NetChangeRequest;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import cl.almejo.vsim.ui.window.EditorView;

import static cl.almejo.vsim.ui.UiTestSupport.perform;

/**
 * «Avanzar hasta que cambie» in a view for the tests of other packages, with a simulation thread by hand: the view's
 * circuit is paused and one of its wires is selected.
 */
public final class SearchForTests {

    private final FakeSearchEngine engine = new FakeSearchEngine();
    private final ManualFrameTicker ticker;
    private final StepFeatures steps;
    private final RewindFeatures rewinds;
    private final WireChangeFeatures features;

    public SearchForTests(EditorView view, ManualFrameTicker ticker) {
        this.ticker = ticker;
        this.steps = new StepFeatures(view, () -> 0L);
        this.rewinds = new RewindFeatures(view, steps, notice -> { });
        this.features = new WireChangeFeatures(view, steps, rewinds, notice -> { }, engine, ticker, ticker::now);
        SimulationSnapshot snapshot = view.openDocument().latestSnapshot();
        steps.snapshotPublished(snapshot);
        rewinds.snapshotPublished(snapshot);
        features.snapshotPublished(snapshot);
    }

    /** Asks for the search, which goes on until {@link #endsStopped()}. */
    public void start() {
        perform(features.advanceAction());
        engine.goesOn(request(), 50);
        ticker.advance(100);
    }

    /** The simulation thread stopped it, and the view has seen it. */
    public void endsStopped() {
        engine.ends(request(), Outcome.STOPPED, 80);
        ticker.advance(100);
    }

    /** How many times the search was asked to stop. */
    public int stops() {
        return engine.stops();
    }

    private NetChangeRequest request() {
        return engine.asked().getLast();
    }

    public void dispose() {
        features.dispose();
        rewinds.dispose();
        steps.dispose();
    }
}
