package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.ui.actions.KeyboardFocus;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.InspectorPanel;
import cl.almejo.vsim.ui.window.InspectorState;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.WindowCommands;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.JComponent;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.SwingUtilities;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntFunction;

/**
 * «Primeros pasos» of one editor window: at most one per window, shared by its tabs. It lives in the right panel
 * ({@link InspectorPanel}) as a section of its own, «Primeros pasos», while it lasts: one {@link TutorialPanel} that
 * moves into the right panel of the tab the window shows (only that tab has its icon; the others are not on screen).
 * It opens the right panel on it, widened to {@link TutorialPanel#preferredPanelWidth()}; when it ends («Saltar»,
 * «Empezar» on the last page, the header's ×) its icon goes and the right panel is given back as it was: open or
 * hidden, its section and its width. Before it starts by itself, a small welcome dialog asks ({@link WelcomeDisplay}).
 * It outlives the tab that opened it (also the untouched first tab that «Pruébalo» replaces) and goes with the
 * window's last tab. «Muéstrame dónde», the reason why it is off and «Pruébalo» work on the tab the window shows now.
 * In presentation mode it stays in the right panel, which hides behind the screen's edge with it. EDT only.
 */
final class WindowTutorial {

    private static final Logger LOGGER = LoggerFactory.getLogger(WindowTutorial.class);
    /** The window name «Pruébalo» gives its tab: none, so the tab shows the circuit's own name. */
    private static final String CIRCUIT_NAME = "";

    private final TutorialExtension.Seams seams;
    private final Runnable forget;
    private final WelcomeDisplay welcome;
    private final BigPictureDisplay bigPicture;
    private final TutorialTargets targets;
    private final List<EditorView> views = new ArrayList<>();
    private EditorView active;
    /** What the welcome's «Empezar ›» and «No volver a mostrar» tell (the user saw the tutorial). */
    private Runnable welcomeSeen = () -> { };
    /** The tutorial while it lasts, else null; with its scroll pane, the section's content. */
    private TutorialPanel panel;
    private JComponent section;
    private IntFunction<Optional<BufferedImage>> pictures;
    /** The tab whose right panel holds the section now. */
    private EditorView holder;
    /** The right panel as it was before the tutorial: what ending gives back. */
    private InspectorState before;
    /** The tab «Pruébalo» opened last: the next click loads its circuit there while the user left it alone. */
    private EditorView triedIn;

    /**
     * @param forget what the extension does when the window's last tab goes: it forgets this window
     */
    WindowTutorial(TutorialExtension.Seams seams, Runnable forget) {
        this.seams = Objects.requireNonNull(seams, "seams");
        this.forget = Objects.requireNonNull(forget, "forget");
        this.welcome = seams.welcomes().get();
        this.bigPicture = seams.bigPictures().get();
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

    /** The window brought {@code view}'s tab to the front: the tutorial and what it points at are there now. */
    void shows(EditorView view) {
        active = view;
        follow();
        refreshShowWhereNowAndAfterLayout();
    }

    /** {@code view}'s tab went; with the window's last one the tutorial closes and the window is forgotten. */
    void remove(EditorView view) {
        views.remove(view);
        if (holder == view) {
            view.inspector().removeTab(TutorialExtension.SECTION);
            holder = null;
        }
        if (active == view) {
            active = views.isEmpty() ? null : views.get(views.size() - 1);
        }
        if (views.isEmpty()) {
            targets.dispose();
            welcome.close();
            bigPicture.close();
            panel = null;
            forget.run();
        } else {
            follow();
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

    /**
     * Ayuda ▸ «Primeros pasos»: the tutorial in the right panel on its first page; when it is there already its page is
     * selected again, on the step it shows. With the welcome showing it counts as «Empezar ›».
     */
    void open() {
        if (active == null) {
            return;
        }
        if (panel != null) {
            follow();
            active.inspector().showTab(TutorialExtension.SECTION);
        } else if (welcome.isOpen()) {
            startFromTheWelcome();
        } else {
            start();
        }
    }

    /**
     * The start's way in: the welcome asks first; {@code seen} runs when the user starts or asks not to see it again.
     * When the tutorial is in the right panel already (from the menu) its page is selected and it counts as seen.
     */
    void openWithWelcome(Runnable seen) {
        if (active == null || welcome.isOpen()) {
            return;
        }
        if (panel != null) {
            open();
            seen.run();
            return;
        }
        welcomeSeen = Objects.requireNonNull(seen, "seen");
        welcome.open(new TutorialWelcome(this::activeView, new TutorialWelcome.Handlers(this::startFromTheWelcome,
                welcome::close, () -> {
                    welcome.close();
                    seen.run();
                })), active);
    }

    /** «Empezar ›» on the welcome: it closes, the tutorial is seen, and it starts in the right panel. */
    private void startFromTheWelcome() {
        welcome.close();
        welcomeSeen.run();
        start();
    }

    /** The tutorial on its first page, in the right panel of the tab shown, opened and widened for it. */
    private void start() {
        useAFreshCircuit();
        pictures = seams.pictures().get();
        panel = new TutorialPanel(this::activeView,
                new TutorialPanel.Handlers(this::end, this::showWhere, this::tryIt, this::enlarge), pictures);
        section = panel.inScrollPane();
        section.putClientProperty(KeyboardFocus.TARGET_PROPERTY, panel.primaryButton());
        panel.whenPageShown(page -> {
            refreshShowWhere();
            showTheStep();
        });
        InspectorPanel inspector = active.inspector();
        before = inspector.state();
        follow();
        inspector.restore(new InspectorState(before.open(), before.selectedTab(),
                Math.max(before.width(), TutorialPanel.preferredPanelWidth())));
        inspector.showTab(TutorialExtension.SECTION);
        refreshShowWhere();
    }

    /**
     * The tutorial starts in a fresh circuit, as on a first launch: an empty, unmodified, untitled tab in front is
     * reused (its tab named from the bundle when the circuit has no name yet); otherwise a new untitled tab opens, so the user's work is
     * never touched. Either way it is the tab the next «Pruébalo» reuses while it stays unmodified.
     */
    private void useAFreshCircuit() {
        OpenDocument shown = active.openDocument();
        if (shown.isPristine()) {
            if (shown.document().name().isBlank()) {
                // the tab's name, as a new untitled window's: the document is not changed, nothing goes to the history
                shown.showUntitledAs(Messages.text("tutorial.circuitName"));
                active.windowCommands().refreshTitles();
            }
            triedIn = active;
            return;
        }
        CircuitDocument fresh = new CircuitDocument();
        fresh.setName(Messages.text("tutorial.circuitName"));
        active.windowCommands().showUntitled(fresh, CIRCUIT_NAME).ifPresent(opened -> {
            triedIn = opened;
            active = opened;
        });
    }

    /** The section goes to the right panel of the tab shown now (nothing while there is no tutorial). */
    private void follow() {
        if (panel == null || active == null || holder == active) {
            return;
        }
        if (holder != null) {
            holder.inspector().removeTab(TutorialExtension.SECTION);
        }
        holder = active;
        holder.inspector().addTab(TutorialExtension.SECTION, Messages.text("action.tutorial"), TutorialExtension.ICON,
                section, new InspectorPanel.Closing(Messages.text("tutorial.close"), this::end, before));
        showTheStep();
    }

    /** The right panel's header says the step: «Primeros pasos · 2 de 5». */
    private void showTheStep() {
        if (holder != null) {
            holder.inspector().setHeaderTitle(TutorialExtension.SECTION, panel.headerTitle());
        }
    }

    /**
     * «Saltar», «Empezar» on the last page or the header's ×: the ring and the big picture go, the right panel is given
     * back as it was before (open or hidden, its section, its width) and the section leaves it. The canvas gets the
     * focus, as when the panel closes: the button pressed is gone.
     */
    private void end() {
        if (panel == null) {
            return;
        }
        targets.dispose();
        bigPicture.close();
        EditorView ended = holder;
        InspectorPanel inspector = ended.inspector();
        inspector.restore(before);
        inspector.removeTab(TutorialExtension.SECTION);
        panel = null;
        section = null;
        holder = null;
        ended.keyboardFocus().request(ended.focusTarget());
    }

    /** A click on the page's picture: the picture large, over the editor (nothing when the page has none). */
    private void enlarge(int page) {
        pictures.apply(page).ifPresent(picture -> bigPicture.show(picture, Messages.format("tutorial.picture", page),
                active));
    }

    /**
     * {@link #refreshShowWhere()} now and once more on Swing's next turn, after the layout that a new tab, an unfolded
     * palette or presentation mode asked for: until then what just appeared still has no room and reads as hidden.
     */
    void refreshShowWhereNowAndAfterLayout() {
        refreshShowWhere();
        SwingUtilities.invokeLater(this::refreshShowWhere);
    }

    /** «Muéstrame dónde» is on when the current page's target shows; else off, with the reason as its tooltip. */
    void refreshShowWhere() {
        if (panel == null || active == null) {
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
        if (panel == null || active == null) {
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
        follow();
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
