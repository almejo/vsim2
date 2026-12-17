package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.panels.HistoryNoticeDisplay;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

/**
 * Adds the configurable fixed step, the steps forward (M6.1-B), and «volver atrás» (its rewinds, history
 * switch, meter and notices) to every editor view; the fixed step's arrow and menu item first, so the steps
 * forward go right after them, and the rewinds next to those.
 */
public final class StepExtension implements EditorExtension {

    @Override
    public Runnable install(EditorView view) {
        Teardown teardown = new Teardown(); // undone last first; also what was added when a later part fails
        try {
            addTo(view, teardown);
        } catch (RuntimeException exception) {
            teardown.run();
            throw exception;
        }
        return teardown::run;
    }

    private static void addTo(EditorView view, Teardown teardown) {
        FixedStepFeatures fixedStep = new FixedStepFeatures(view, StepSizeDialog.INSTANCE);
        teardown.add(fixedStep::dispose);
        StepFeatures steps = new StepFeatures(view, System::nanoTime);
        teardown.add(steps::dispose);
        HistoryNoticeDisplay historyNotices = view.historyNotices();
        teardown.add(historyNotices::dispose);
        RewindFeatures rewinds = new RewindFeatures(view, steps, historyNotices::show);
        teardown.add(rewinds::dispose);
        WireChangeFeatures wireChange = new WireChangeFeatures(view, steps, rewinds, historyNotices::show);
        teardown.add(wireChange::dispose);
        // after the history meter, so a step moves nothing; in the status bar because the toolbar of a 1280 px window
        // has no room for it
        teardown.add(view.statusBar().addSimulationIndicator(steps.status()));
    }
}
