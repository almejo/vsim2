package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.JMenuItem;
import java.util.Optional;

/**
 * Ayuda ▸ «Primeros pasos» of one editor view, and the window that comes by itself when this view is the first one
 * shown in a run whose start is the tutorial's ({@link StartupNotices}), once the window is free of presentation mode
 * and of the AI's work ({@link TourGate}). The menu item always opens it, on the first page.
 */
final class TutorialFeatures {

    private static final Logger LOGGER = LoggerFactory.getLogger(TutorialFeatures.class);

    private final EditorView view;
    private final TutorialExtension.Seams seams;
    private final StartupNotices notices;
    private final TutorialDisplay display;
    private final TutorialTargets targets;
    private final Runnable stopListeningToLayout;
    private final JMenuItem item;
    private final Runnable cancelReadiness;
    private TourGate gate;
    private TutorialPanel panel;
    private boolean disposed;

    TutorialFeatures(EditorView view, TutorialExtension.Seams seams, StartupNotices notices) {
        this.view = view;
        this.seams = seams;
        this.notices = notices;
        this.display = seams.displays().get();
        this.targets = new TutorialTargets(view, seams.tickers().get(), seams.clock(),
                () -> seams.animations().test(view.services().preferences()));
        // the palette folds and presentation mode hides panels: «Muéstrame dónde» follows what shows
        Runnable stopFolds = view.leftColumn().addFoldListener(this::refreshShowWhere);
        Runnable stopLayout = view.addFullScreenLayoutListener(this::refreshShowWhere);
        this.stopListeningToLayout = () -> {
            stopFolds.run();
            stopLayout.run();
        };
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
        panel = new TutorialPanel(view, new TutorialPanel.Handlers(display::close, this::showWhere, this::tryIt),
                seams.pictures().get());
        panel.whenPageShown(page -> refreshShowWhere());
        refreshShowWhere();
        display.open(panel);
        return true;
    }

    private static TutorialPage pageOf(int number) {
        return TutorialPages.ALL.get(number - 1);
    }

    /** «Muéstrame dónde» is on when the current page's target shows; else off, with the reason as its tooltip. */
    private void refreshShowWhere() {
        if (panel == null) {
            return;
        }
        Optional<String> reason = targets.reasonWhyNot(pageOf(panel.page()));
        panel.setShowWhereState(reason.isEmpty(), reason.orElse(null));
    }

    private void showWhere(int page) {
        targets.blink(pageOf(page));
        refreshShowWhere();
    }

    /**
     * «Pruébalo con este circuito»: the page's scene (a new empty circuit on the first page) in a new tab named from the
     * bundle, never saved; the tutorial stays open. A scene that cannot be read is logged and nothing opens.
     */
    private void tryIt(int page) {
        TutorialPage shown = pageOf(page);
        CircuitDocument document;
        try {
            document = shown.scene().isPresent() ? seams.scenes().read(shown.scene().get()) : new CircuitDocument();
        } catch (CircuitFormatException exception) {
            LOGGER.error("Could not open the circuit of the tutorial's page {}", page, exception);
            return;
        }
        // Not a user edit: the document is not wrapped in an OpenDocument yet, so it has no history to record it.
        document.setName(Messages.text("tutorial.circuitName"));
        view.windowCommands().showUntitled(document, "");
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
        stopListeningToLayout.run();
        targets.dispose();
        display.close();
        view.menu(MenuId.HELP).remove(item);
    }
}
