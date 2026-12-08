package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.actions.KeyboardFocus;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.InspectorPanel;
import cl.almejo.vsim.ui.window.InspectorState;

import javax.swing.JComponent;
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
 * window's last tab. «Muéstrame dónde», the reason why it is off and «Pruébalo» work on the tab the window shows now;
 * the tabs the tutorial starts in and tries in are {@link TutorialTryIt}'s.
 * In presentation mode it stays in the right panel, which hides behind the screen's edge with it. EDT only.
 */
final class WindowTutorial {

    private final TutorialExtension.Seams seams;
    private final Runnable forget;
    private final WelcomeDisplay welcome;
    private final BigPictureDisplay bigPicture;
    private final TutorialTargets targets;
    private final TutorialTryIt tryIt;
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
        this.tryIt = new TutorialTryIt(seams.scenes(), views::contains);
    }

    /** {@code view} is a tab of this window now; the first one is the one shown until the window says otherwise. */
    void add(EditorView view) {
        views.add(Objects.requireNonNull(view, "view"));
        if (active == null) {
            active = view;
        }
    }

    /**
     * The window brought {@code view}'s tab to the front: the tutorial and what it points at are there now, and the
     * big picture goes.
     */
    void shows(EditorView view) {
        bigPicture.close(); // over the tab the window showed before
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
        tryIt.forget(view);
    }

    /** The tab the window shows now (the last one added when the window never said). */
    private EditorView activeView() {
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
     *
     * @return whether something showed: the welcome or the tutorial's page; false when the window has no tab yet or
     *         the welcome shows already
     */
    boolean openWithWelcome(Runnable seen) {
        if (active == null || welcome.isOpen()) {
            return false;
        }
        if (panel != null) {
            open();
            seen.run();
            return true;
        }
        welcomeSeen = Objects.requireNonNull(seen, "seen");
        welcome.open(new TutorialWelcome(this::activeView, new TutorialWelcome.Handlers(this::startFromTheWelcome,
                welcome::close, () -> {
                    welcome.close();
                    seen.run();
                })), active);
        return true;
    }

    /** «Empezar ›» on the welcome: it closes, the tutorial is seen, and it starts in the right panel. */
    private void startFromTheWelcome() {
        welcome.close();
        welcomeSeen.run();
        start();
    }

    /** The tutorial on its first page, in the right panel of the tab shown, opened and widened for it. */
    private void start() {
        active = tryIt.freshCircuit(active);
        pictures = seams.pictures().get();
        panel = new TutorialPanel(this::activeView,
                new TutorialPanel.Handlers(this::end, this::showWhere, this::tryPage, this::enlarge, this::pageShown,
                        bigPicture::close), pictures); // another look: the big picture is of the look before
        section = panel.inScrollPane();
        section.putClientProperty(KeyboardFocus.TARGET_PROPERTY, panel.primaryButton());
        InspectorPanel inspector = active.inspector();
        before = inspector.state();
        follow();
        inspector.restore(new InspectorState(before.open(), before.selectedTab(),
                Math.max(before.width(), TutorialPanel.preferredPanelWidth())));
        inspector.showTab(TutorialExtension.SECTION);
        refreshShowWhere();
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

    /** Another page shows: the big picture of the page before goes, and what depends on the page follows. */
    private void pageShown() {
        bigPicture.close();
        refreshShowWhere();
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
    private void refreshShowWhere() {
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
     * «Pruébalo con este circuito» ({@link TutorialTryIt}): the tutorial stays open and goes to the tab that shows the
     * page's circuit, and the parts that loaded blink in the orange ring.
     */
    private void tryPage(int page) {
        if (active != null) {
            tryIt.tryIt(active, TutorialPages.of(page)).ifPresent(this::showWhatLoaded);
        }
    }

    private void showWhatLoaded(EditorView shown) {
        active = shown;
        follow();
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
}
