package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;

import javax.swing.JMenuItem;

/**
 * Ayuda ▸ «Primeros pasos» of one editor view, and the window that comes by itself when this view is the first one
 * shown in a run whose start is the tutorial's ({@link StartupNotices}), once the window is free of presentation mode
 * and of the AI's work ({@link TourGate}). The menu item always opens it, on the first page.
 */
final class TutorialFeatures {

    private final EditorView view;
    private final TutorialExtension.Seams seams;
    private final StartupNotices notices;
    private final TutorialDisplay display;
    private final JMenuItem item;
    private final Runnable cancelReadiness;
    private TourGate gate;
    private boolean disposed;

    TutorialFeatures(EditorView view, TutorialExtension.Seams seams, StartupNotices notices) {
        this.view = view;
        this.seams = seams;
        this.notices = notices;
        this.display = seams.displays().get();
        this.item = new JMenuItem(Actions.of(Messages.text("action.tutorial"), this::open));
        item.putClientProperty(Actions.SEARCH_TERMS, Messages.text("tutorial.searchTerms"));
        HelpMenuItems.addAfter(view, item, "action.shortcutSheet");
        this.cancelReadiness = seams.readiness().whenReady(view, () -> notices.whenStartIsFree(this::windowReady));
    }

    /** This view's window shows: the first one of the run asks whether the start is the tutorial's. */
    private void windowReady() {
        if (disposed || notices.claimForWindow(view).filter(StartupNotices.Notice.TUTORIAL::equals).isEmpty()) {
            return;
        }
        gate = new TourGate(new ViewConditions(view, seams.ai()), this::openByItself);
        gate.windowReady();
    }

    private void openByItself() {
        if (open()) {
            notices.shown(StartupNotices.Notice.TUTORIAL);
        }
    }

    /** Opens the window on its first page; false when nothing was opened (it is open already). */
    private boolean open() {
        if (disposed || display.isOpen()) {
            return false;
        }
        display.open(new TutorialPanel(view, new TutorialPanel.Handlers(display::close, page -> { }, page -> { }),
                seams.pictures().get()));
        return true;
    }

    void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        cancelReadiness.run();
        if (gate != null) {
            gate.dispose();
        }
        display.close();
        view.menu(MenuId.HELP).remove(item);
    }
}
