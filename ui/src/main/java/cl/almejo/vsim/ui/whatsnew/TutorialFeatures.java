package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.ComponentEvents;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;

import javax.swing.JMenuItem;
import java.awt.event.ComponentListener;
import java.util.Objects;

/**
 * Ayuda ▸ «Primeros pasos» of one editor view, which opens its window's {@link WindowTutorial}, and the welcome that
 * comes by itself when this view is the first one shown in a run whose start is the tutorial's
 * ({@link StartupNotices}), once the window is free of presentation mode and of the AI's work ({@link TourGate}). The
 * view tells its window's tutorial when it shows and when what it shows changes (folds, presentation mode, the
 * window's size, the interface size).
 */
final class TutorialFeatures {

    private final EditorView view;
    private final TutorialExtension.Seams seams;
    private final StartupNotices notices;
    private final WindowTutorial tutorial;
    private final Teardown teardown = new Teardown();
    private boolean disposed;

    TutorialFeatures(EditorView view, TutorialExtension.Seams seams, StartupNotices notices, WindowTutorial tutorial) {
        this.view = Objects.requireNonNull(view, "view");
        this.seams = Objects.requireNonNull(seams, "seams");
        this.notices = Objects.requireNonNull(notices, "notices");
        this.tutorial = Objects.requireNonNull(tutorial, "tutorial");
        tutorial.add(view);
        teardown.add(() -> tutorial.remove(view));
        // the palette folds, presentation mode hides panels, another tab comes to the front: «Muéstrame dónde» follows
        teardown.add(view.leftColumn().addFoldListener(tutorial::refreshShowWhereNowAndAfterLayout));
        teardown.add(view.addFullScreenLayoutListener(tutorial::refreshShowWhereNowAndAfterLayout));
        // the window or the interface size changes: the toolbar's buttons that fit are others now
        ComponentListener resized = ComponentEvents.onResized(tutorial::refreshShowWhereNowAndAfterLayout);
        view.addComponentListener(resized);
        teardown.add(() -> view.removeComponentListener(resized));
        Runnable zoomed = tutorial::refreshShowWhereNowAndAfterLayout;
        view.services().appearance().addZoomListener(zoomed);
        teardown.add(() -> view.services().appearance().removeZoomListener(zoomed));
        // a part placed or removed in this tab: «Pruébalo» on the first page depends on the circuit being empty
        Runnable refreshTry = tutorial::refreshTry;
        view.openDocument().addChangeListener(refreshTry);
        teardown.add(() -> view.openDocument().removeChangeListener(refreshTry));
        teardown.add(view.addTabShownListener(() -> tutorial.shows(view)));
        JMenuItem item = new JMenuItem(Actions.of(Messages.text("action.tutorial"), this::openFromTheMenu));
        item.putClientProperty(Actions.SEARCH_TERMS, Messages.text("tutorial.searchTerms"));
        HelpMenuItems.addAfter(view, item, "action.shortcutSheet");
        teardown.add(() -> view.menu(MenuId.HELP).remove(item));
        teardown.add(seams.readiness().whenReady(view, () -> notices.whenStartIsFree(this::windowReady)));
    }

    /** Ayuda ▸ «Primeros pasos»: the tutorial opens and, as with the welcome's «Empezar ›», it is no longer owed. */
    private void openFromTheMenu() {
        tutorial.open();
        notices.tutorialSeen();
    }

    /** This view's window shows: the first one of the run asks whether the start is the tutorial's. */
    private void windowReady() {
        if (disposed || notices.claimForWindow(view).filter(StartupNotices.Notice.TUTORIAL::equals).isEmpty()) {
            return;
        }
        TourGate gate = new TourGate(new ViewConditions(view, seams.ai()), this::openByItself);
        teardown.add(gate::dispose); // a step added after the teardown was built runs with it
        gate.windowReady();
    }

    /**
     * The start's turn: the tutorial opens on its welcome (or, opened from the menu already, comes to the front and
     * counts as seen); the welcome is owed until the user starts or asks not to see it again. Only what showed counts
     * as shown.
     */
    private void openByItself() {
        if (tutorial.openWithWelcome(notices::tutorialSeen)) {
            notices.shown(StartupNotices.Notice.TUTORIAL);
        }
    }

    void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        teardown.run();
    }
}
