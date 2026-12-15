package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.ui.app.Teardown;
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
        FixedStepFeatures fixedStep = new FixedStepFeatures(view, StepSizeDialog.INSTANCE);
        StepFeatures features;
        RewindFeatures rewinds;
        HistoryNoticeDisplay historyNotices = HistoryNoticeDisplay.of(view);
        try {
            features = new StepFeatures(view, System::nanoTime);
        } catch (RuntimeException exception) {
            fixedStep.dispose();
            throw exception;
        }
        try {
            rewinds = new RewindFeatures(view, features, historyNotices::show);
        } catch (RuntimeException exception) {
            features.dispose();
            fixedStep.dispose();
            throw exception;
        }
        // undone last first: the step text, the rewinds, their notices, the steps, the arrow
        Teardown teardown = new Teardown();
        teardown.add(fixedStep::dispose);
        teardown.add(features::dispose);
        teardown.add(historyNotices::dispose);
        teardown.add(rewinds::dispose);
        // after the history meter, so a step moves nothing; in the status bar because the toolbar of a 1280 px window
        // has no room for it
        teardown.add(view.statusBar().addSimulationIndicator(features.status()));
        return teardown::run;
    }
}
