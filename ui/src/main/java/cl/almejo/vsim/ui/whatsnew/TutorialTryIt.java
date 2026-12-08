package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.WindowCommands;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The tab of one window's «Primeros pasos» where the user tries things: the fresh circuit the tutorial starts in, and
 * the circuits «Pruébalo con este circuito» loads, all named «Mi primer circuito» and never saved. It keeps the tab it
 * opened last and loads the next circuit there while the user left it alone (a new tab takes its place and the old one
 * closes); a tab the user changed, saved or closed is never reused, so the user's work is never lost. EDT only.
 */
final class TutorialTryIt {

    private static final Logger LOGGER = LoggerFactory.getLogger(TutorialTryIt.class);
    /** The window name the tabs opened here get: none, so the tab shows the circuit's own name. */
    private static final String WINDOW_NAME = "";

    private final TutorialCircuits.Reader scenes;
    private final Predicate<EditorView> isOpen;
    /** The tab opened or reused last: the next try loads its circuit there while the user left it alone. */
    private EditorView triedIn;

    /**
     * @param scenes reads the circuit of a page
     * @param isOpen whether a tab is still one of the window's
     */
    TutorialTryIt(TutorialCircuits.Reader scenes, Predicate<EditorView> isOpen) {
        this.scenes = Objects.requireNonNull(scenes, "scenes");
        this.isOpen = Objects.requireNonNull(isOpen, "isOpen");
    }

    /**
     * The tab the tutorial starts in, a fresh circuit as on a first launch: {@code shown} when it is an empty,
     * unmodified, untitled tab (its tab named from the bundle when the circuit has no name yet); otherwise a new
     * untitled tab, so the user's work is never touched. Either way the next try reuses it while it stays unmodified.
     */
    EditorView freshCircuit(EditorView shown) {
        OpenDocument document = shown.openDocument();
        if (document.isPristine()) {
            if (document.document().name().isBlank()) {
                // the tab's name, as a new untitled window's: the document is not changed, nothing goes to the history
                document.showUntitledAs(circuitName());
                shown.windowCommands().refreshTitles();
            }
            triedIn = shown;
            return shown;
        }
        CircuitDocument fresh = new CircuitDocument();
        fresh.setName(circuitName()); // not wrapped in an OpenDocument yet: it has no history to record it
        Optional<EditorView> opened = shown.windowCommands().showUntitled(fresh, WINDOW_NAME);
        opened.ifPresent(tab -> triedIn = tab);
        return opened.orElse(shown);
    }

    /**
     * «Pruébalo» on {@code page}, from {@code shown}: the page's circuit (a new empty one when it has none) in the tab
     * remembered, or in a new one; then the page's action, when it has one, in that tab. A circuit that cannot be read
     * is logged and nothing opens.
     *
     * @return the tab that shows the circuit now; empty when nothing opened
     */
    Optional<EditorView> tryIt(EditorView shown, TutorialPage page) {
        Optional<CircuitDocument> document = circuitOf(page);
        if (document.isEmpty()) {
            return Optional.empty();
        }
        Optional<OpenDocument> leftAlone = reusableTab();
        WindowCommands window = shown.windowCommands();
        Optional<EditorView> opened = window.showUntitled(document.get(), WINDOW_NAME);
        if (opened.isPresent()) {
            triedIn = opened.get();
            // a no-op when opening the new tab already replaced it (an empty circuit)
            leftAlone.ifPresent(window::closeGroup);
            page.thenOpens().ifPresent(actionId -> perform(triedIn, actionId));
        }
        return opened;
    }

    /** {@code view}'s tab went: it is never reused. */
    void forget(EditorView view) {
        if (triedIn == view) {
            triedIn = null;
        }
    }

    private Optional<CircuitDocument> circuitOf(TutorialPage page) {
        try {
            Optional<String> scene = page.scene();
            CircuitDocument document = scene.isPresent() ? scenes.read(scene.get()) : new CircuitDocument();
            document.setName(circuitName()); // not wrapped in an OpenDocument yet: it has no history to record it
            return Optional.of(document);
        } catch (CircuitFormatException exception) {
            LOGGER.error("Could not open the circuit of the tutorial's page {}", page.titleKey(), exception);
            return Optional.empty();
        }
    }

    /** The document of the tab tried last, when it is still open and the user changed and saved nothing in it. */
    private Optional<OpenDocument> reusableTab() {
        if (triedIn == null || !isOpen.test(triedIn)) {
            return Optional.empty();
        }
        OpenDocument document = triedIn.openDocument();
        return document.isModified() || document.path().isPresent() ? Optional.empty() : Optional.of(document);
    }

    /** Runs the action {@code actionId} (its shortcut catalog id) of {@code tab}, as its menu item would. */
    private static void perform(EditorView tab, String actionId) {
        if (!TabActions.run(tab, actionId)) {
            LOGGER.warn("No action «{}» in the tab the tutorial opened", actionId);
        }
    }

    private static String circuitName() {
        return Messages.text("tutorial.circuitName");
    }
}
