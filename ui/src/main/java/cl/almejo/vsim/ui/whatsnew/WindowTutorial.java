package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.WindowCommands;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * «Primeros pasos» of one editor window: at most one per window, shared by its tabs. It outlives the tab that opened
 * it (also the untouched first tab that «Pruébalo» replaces) and goes with the window's last tab. «Muéstrame dónde»,
 * the reason why it is off and «Pruébalo» work on the tab the window shows now. EDT only.
 */
final class WindowTutorial {

    private static final Logger LOGGER = LoggerFactory.getLogger(WindowTutorial.class);
    /** The window name «Pruébalo» gives its tab: none, so the tab shows the circuit's own name. */
    private static final String CIRCUIT_NAME = "";

    private final TutorialExtension.Seams seams;
    private final Runnable forget;
    private final TutorialDisplay display;
    private final TutorialTargets targets;
    private final List<EditorView> views = new ArrayList<>();
    private EditorView active;
    private TutorialPanel panel;
    /** The tab «Pruébalo» opened last: the next click loads its circuit there while the user left it alone. */
    private EditorView triedIn;

    /**
     * @param forget what the extension does when the window's last tab goes: it forgets this window
     */
    WindowTutorial(TutorialExtension.Seams seams, Runnable forget) {
        this.seams = Objects.requireNonNull(seams, "seams");
        this.forget = Objects.requireNonNull(forget, "forget");
        this.display = seams.displays().get();
        this.targets = new TutorialTargets(this::activeView, seams.tickers().get(), seams.clock(),
                () -> seams.animations().test(activeView().services().preferences()));
    }

    /** {@code view} is a tab of this window now; the first one is the one shown until the window says otherwise. */
    void add(EditorView view) {
        views.add(Objects.requireNonNull(view, "view"));
        if (active == null) {
            active = view;
        }
    }

    /** The window brought {@code view}'s tab to the front: what the tutorial points at is there now. */
    void shows(EditorView view) {
        active = view;
        refreshShowWhere();
        SwingUtilities.invokeLater(this::refreshShowWhere); // a new tab is laid out only after it shows
    }

    /** {@code view}'s tab went; with the window's last one the tutorial closes and the window is forgotten. */
    void remove(EditorView view) {
        views.remove(view);
        if (active == view) {
            active = views.isEmpty() ? null : views.get(views.size() - 1);
        }
        if (views.isEmpty()) {
            targets.dispose();
            display.close();
            panel = null;
            forget.run();
        } else {
            refreshShowWhere();
        }
        if (triedIn == view) {
            triedIn = null;
        }
    }

    /** The tab the window shows now (the last one added when the window never said). */
    EditorView activeView() {
        return active;
    }

    /** Opens the tutorial on its first page; when it is open already it comes to the front, on the page it shows. */
    void open() {
        open(false, () -> { });
    }

    /**
     * Opens the tutorial on its welcome (the start's way in); {@code seen} runs when the user starts or asks not to see
     * it again. When the window is open already (from the menu) it comes to the front and counts as seen.
     */
    void openWithWelcome(Runnable seen) {
        open(true, seen);
    }

    private void open(boolean withWelcome, Runnable seen) {
        if (active == null) {
            return;
        }
        if (display.isOpen()) {
            display.toFront();
            if (withWelcome) {
                seen.run();
            }
            return;
        }
        panel = new TutorialPanel(this::activeView,
                new TutorialPanel.Handlers(display::close, this::showWhere, this::tryIt, seen),
                seams.pictures().get(), withWelcome);
        panel.whenPageShown(page -> {
            refreshShowWhere();
            display.setTitle(panel.windowTitle());
        });
        refreshShowWhere();
        display.open(panel);
    }

    /** «Muéstrame dónde» is on when the current page's target shows; else off, with the reason as its tooltip. */
    void refreshShowWhere() {
        if (panel == null || active == null || panel.onWelcome()) {
            return;
        }
        Optional<String> reason = targets.reasonWhyNot(TutorialPages.of(panel.page()));
        panel.setShowWhereState(reason.isEmpty(), reason.orElse(null));
        refreshTry();
    }

    /**
     * «Pruébalo» is off, with the reason, on the page that tries an empty circuit while the tab shown already is one;
     * on at every other time.
     */
    void refreshTry() {
        if (panel == null || active == null || panel.onWelcome()) {
            return;
        }
        boolean alreadyEmpty = TutorialPages.of(panel.page()).scene().isEmpty()
                && active.openDocument().document().isEmpty();
        panel.setTryState(!alreadyEmpty, alreadyEmpty ? Messages.text("tutorial.try.alreadyEmpty") : null);
    }

    private void showWhere(int page) {
        targets.blink(TutorialPages.of(page));
        refreshShowWhere();
    }

    /**
     * «Pruébalo con este circuito»: the page's scene (a new empty circuit on the first page) in the window's tutorial
     * tab, named from the bundle, never saved; the tutorial stays open. The tab the last click opened is reused while
     * it is still there and its user changed nothing (the circuit loads in a new tab, which takes its place, and the
     * old one closes); otherwise a new tab opens and is the one remembered, so the user's work is never lost. The
     * parts that loaded blink in the orange ring, and the page that says so opens its menu action there. A scene that
     * cannot be read is logged and nothing opens.
     */
    private void tryIt(int page) {
        if (active == null) {
            return;
        }
        TutorialPage tried = TutorialPages.of(page);
        CircuitDocument document;
        try {
            document = documentOf(tried);
        } catch (CircuitFormatException exception) {
            LOGGER.error("Could not open the circuit of the tutorial's page {}", page, exception);
            return;
        }
        // Not a user edit: the document is not wrapped in an OpenDocument yet, so it has no history to record it.
        document.setName(Messages.text("tutorial.circuitName"));
        OpenDocument leftAlone = reusableTab();
        WindowCommands window = active.windowCommands();
        Optional<EditorView> opened = window.showUntitled(document, CIRCUIT_NAME);
        opened.ifPresent(shown -> triedIn = shown);
        if (leftAlone != null && opened.isPresent()) {
            window.closeGroup(leftAlone); // a no-op when opening the new tab already replaced it (an empty circuit)
        }
        if (opened.isPresent()) {
            showWhatLoaded(opened.get(), tried);
        }
    }

    /** The document of the tab the last click opened, when it is still open and nothing was changed in it. */
    private OpenDocument reusableTab() {
        if (triedIn == null || !views.contains(triedIn)) {
            return null;
        }
        OpenDocument shown = triedIn.openDocument();
        return shown.isModified() || shown.path().isPresent() ? null : shown;
    }

    private void showWhatLoaded(EditorView shown, TutorialPage tried) {
        active = shown;
        tried.thenOpens().ifPresent(actionKey -> performMenuAction(shown, actionKey));
        refreshShowWhere();
        if (!shown.openDocument().document().isEmpty()) {
            // the new tab is laid out only after it shows
            SwingUtilities.invokeLater(() -> {
                if (active == shown) {
                    targets.blinkParts();
                }
            });
        }
    }

    /** Presses the Lógica menu's item whose text is the bundle's {@code actionKey} in {@code shown}'s menus. */
    private static void performMenuAction(EditorView shown, String actionKey) {
        String text = Messages.text(actionKey);
        JMenu logic = shown.menu(MenuId.LOGIC);
        for (int index = 0; index < logic.getMenuComponentCount(); index++) {
            if (logic.getMenuComponent(index) instanceof JMenuItem item && text.equals(item.getText())) {
                item.doClick(0);
                return;
            }
        }
        LOGGER.warn("No «{}» in the Lógica menu", text);
    }

    private CircuitDocument documentOf(TutorialPage page) throws CircuitFormatException {
        Optional<String> scene = page.scene();
        return scene.isPresent() ? seams.scenes().read(scene.get()) : new CircuitDocument();
    }
}
