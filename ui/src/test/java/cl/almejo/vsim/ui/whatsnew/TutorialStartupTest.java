package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.ui.OnTheSwingThread;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.app.RecordingKeyDispatchers;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.shortcuts.sheet.ShortcutSheetExtension;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.LeftColumn;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.WindowCommands;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JMenu;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.JMenuItem;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Primeros pasos» in the application: Ayuda ▸ «Primeros pasos» right after «Atajos de teclado», which opens it in the
 * right panel, and the welcome that comes by itself to a new user in the first window of a run (after the window
 * settles and while nothing holds it).
 */
@ExtendWith(OnTheSwingThread.class)
class TutorialStartupTest {

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final Map<EditorView, Runnable> newsReady = new HashMap<>();
    private final Map<EditorView, Runnable> tutorialReady = new HashMap<>();
    private final List<Runnable> aiListeners = new ArrayList<>();
    private final List<TutorialFakes.FakeWelcome> welcomes = new ArrayList<>();
    private final List<EditorView> views = new ArrayList<>();
    private final List<OpenDocument> documents = new ArrayList<>();
    private final List<String> scenesRead = new ArrayList<>();
    private final List<CircuitDocument> openedByTrying = new ArrayList<>();
    private final ManualFrameTicker ticker = new ManualFrameTicker();
    private boolean scenesFail;
    private boolean aiWorking;
    private String running = "0.10";
    private WhatsNewExtension whatsNew;
    private TutorialExtension tutorial;

    private final WhatsNewExtension.AiActivity ai = new WhatsNewExtension.AiActivity() {
        @Override
        public boolean working() {
            return aiWorking;
        }

        @Override
        public Runnable addListener(Runnable listener) {
            aiListeners.add(listener);
            return () -> aiListeners.remove(listener);
        }
    };

    @BeforeEach
    void spanishAndExtensions() {
        Messages.initialize(Messages.SPANISH);
        newExtensions();
    }

    @AfterEach
    void close() {
        views.forEach(EditorView::dispose);
        documents.forEach(OpenDocument::close);
    }

    /** A new application run: its own startup notices over the same preferences. */
    private void newExtensions() {
        whatsNew = new WhatsNewExtension(new WhatsNewExtension.Seams(running,
                version -> Optional.of(new NewsFile(version, List.of())), StartupNotices.NewsRule.ONCE_PER_VERSION,
                (view, ready) -> {
                    newsReady.put(view, ready);
                    return () -> newsReady.remove(view);
                }, ai, (view, news, ended) -> () -> { }, StartupNotices.TipRule.ONCE_PER_DAY,
                () -> LocalDate.of(2026, 11, 28)));
        tutorial = new TutorialExtension(whatsNew, new TutorialExtension.Seams(
                (view, ready) -> {
                    tutorialReady.put(view, ready);
                    return () -> tutorialReady.remove(view);
                }, ai, () -> {
                    TutorialFakes.FakeWelcome welcome = new TutorialFakes.FakeWelcome();
                    welcomes.add(welcome);
                    return welcome;
                }, TutorialFakes.FakeBigPicture::new, () -> page -> Optional.<BufferedImage>empty(), name -> {
                    scenesRead.add(name);
                    if (scenesFail) {
                        throw new CircuitFormatException(CircuitFormatException.Reason.READ_ERROR, name);
                    }
                    return new CircuitDocument();
                }, () -> ticker, ticker::now, candidate -> true));
    }

    /** «Pruébalo» opens the circuit in a new tab: remembered here. */
    private final WindowCommands window = new WindowCommands() {
        @Override public void newDocument() { }
        @Override public void open() { }
        @Override public void save() { }
        @Override public void saveAs() { }
        @Override public void closeWindow() { }
        @Override public void exit() { }

        @Override
        public Optional<EditorView> showUntitled(CircuitDocument opened, String windowName) {
            openedByTrying.add(opened);
            return Optional.empty();
        }
    };

    private EditorView newView() {
        RecordingKeyDispatchers keyHooks = new RecordingKeyDispatchers();
        ShortcutSheetExtension sheet = new ShortcutSheetExtension(new ShortcutSheetExtension.Seams(keyHooks,
                ManualFrameTicker::new, () -> 0L, candidate -> false, Runnable::run));
        List<EditorExtension> extensions = List.of(sheet, whatsNew, tutorial);
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                preferences, new ComponentLibrary(), extensions);
        OpenDocument openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        documents.add(openDocument);
        EditorView view = new EditorView(openDocument, services, window);
        views.add(view);
        JRootPane root = new JRootPane();
        root.setJMenuBar(view.menuBar());
        JPanel content = new JPanel(new BorderLayout());
        content.add(view.toolBar(), BorderLayout.NORTH);
        content.add(view, BorderLayout.CENTER);
        root.setContentPane(content);
        root.setSize(1200, 800);
        UiTestSupport.layOut(root);
        return view;
    }

    private static JMenuItem item(EditorView view) {
        JMenu help = view.menu(MenuId.HELP);
        for (int index = 0; index < help.getItemCount(); index++) {
            JMenuItem candidate = help.getItem(index);
            if (candidate != null && Messages.text("action.tutorial").equals(candidate.getText())) {
                return candidate;
            }
        }
        throw new AssertionError("no «Primeros pasos» in Ayuda: " + UiTestSupport.texts(help));
    }

    /** The welcomes showing now (the views here share one window: at most one). */
    private List<TutorialFakes.FakeWelcome> shown() {
        return welcomes.stream().filter(TutorialFakes.FakeWelcome::isOpen).toList();
    }

    private TutorialFakes.FakeWelcome onlyWelcome() {
        assertThat(shown()).hasSize(1);
        return shown().get(0);
    }

    /** Whether any of the views has the tutorial in its right panel. */
    private boolean tutorialRunning() {
        return views.stream().anyMatch(view -> TutorialFakes.tutorialIn(view).isPresent());
    }

    // --- Ayuda ▸ «Primeros pasos» ---

    @Test
    void ayudaListsItRightAfterTheShortcutsAndBeforeWhatsNewAndThePaletteFindsItByOtherWords() {
        EditorView view = newView();

        List<String> help = UiTestSupport.texts(view.menu(MenuId.HELP));
        int sheet = help.indexOf(Messages.text("action.shortcutSheet"));
        assertThat(sheet).isNotNegative();
        assertThat(help.get(sheet + 1)).isEqualTo(Messages.text("action.tutorial"));
        assertThat(help.get(sheet + 2)).isEqualTo(Messages.text("action.whatsNew"));
        assertThat(item(view).getClientProperty(Actions.SEARCH_TERMS)).isEqualTo(Messages.text("tutorial.searchTerms"));
        assertThat((String) item(view).getClientProperty(Actions.SEARCH_TERMS)).contains("tutorial");
    }

    @Test
    void theMenuItemOpensItEvenWhenNothingIsDueAndOnlyOnce() {
        preferences.setNewsShownVersion("0.10");
        EditorView view = newView();

        item(view).doClick(0);
        item(view).doClick(0);

        assertThat(shown()).isEmpty(); // from the menu it opens at step 1, no welcome
        assertThat(TutorialFakes.shownIn(view).page()).isEqualTo(1);
        assertThat(TutorialFakes.findAll(view.inspector(), TutorialPanel.class)).hasSize(1);
        assertThat(preferences.tutorialDue()).isFalse(); // a menu opening is not the start's
    }

    @Test
    void theRightPanelsHeaderFollowsThePage() {
        EditorView view = newView();
        item(view).doClick(0);
        TutorialPanel panel = TutorialFakes.shownIn(view);

        panel.showPage(4);
        assertThat(headerTexts(view)).contains("Primeros pasos · 4 de 5");
        panel.showPage(2);

        assertThat(headerTexts(view)).contains("Primeros pasos · 2 de 5").doesNotContain("Primeros pasos · 4 de 5");
    }

    private static List<String> headerTexts(EditorView view) {
        return TutorialFakes.findAll(view.inspector(), javax.swing.JLabel.class).stream()
                .map(javax.swing.JLabel::getText).toList();
    }

    @Test
    void skippingEndsIt() {
        EditorView view = newView();
        item(view).doClick(0);

        TutorialFakes.shownIn(view).skipButton().doClick(0);

        assertThat(tutorialRunning()).isFalse();
    }

    @Test
    void disposingTheViewClosesItsWelcome() {
        EditorView view = newView();
        tutorialReady.get(view).run();
        TutorialFakes.FakeWelcome welcome = onlyWelcome();

        view.dispose();

        assertThat(welcome.isOpen()).isFalse();
    }

    // --- when it comes by itself ---

    @Test
    void aNewUsersFirstWindowShowsTheWelcomeWhenItSettlesAndItIsStillOwedUntilTheUserAnswers() {
        EditorView first = newView();
        EditorView second = newView();
        assertThat(shown()).isEmpty();

        tutorialReady.get(first).run();
        tutorialReady.get(second).run();

        assertThat(onlyWelcome().isOpen()).isTrue();
        assertThat(tutorialRunning()).as("only the welcome, before the user answers").isFalse();
        assertThat(preferences.tutorialDue()).isTrue();
        assertThat(preferences.newsShownVersion()).contains("0.10");
        assertThat(preferences.tipShownDay()).contains(LocalDate.of(2026, 11, 28));
    }

    @Test
    void itWaitsForTheAiToFinishAndIsNotSeenBeforeItShows() {
        aiWorking = true;
        EditorView view = newView();

        tutorialReady.get(view).run();
        assertThat(shown()).isEmpty();
        assertThat(preferences.tutorialDue()).isTrue();

        aiWorking = false;
        List.copyOf(aiListeners).forEach(Runnable::run);

        assertThat(onlyWelcome().isOpen()).isTrue();
        assertThat(preferences.tutorialDue()).isTrue();
    }

    private TutorialFakes.FakeWelcome welcomeShown() {
        tutorialReady.get(newView()).run();
        return onlyWelcome();
    }

    @Test
    void startClosesTheWelcomeOpensStepOneInTheRightPanelAndTheWelcomeIsNeverOwedAgain() {
        TutorialFakes.FakeWelcome welcome = welcomeShown();

        welcome.welcome.startButton().doClick(0);

        assertThat(welcome.isOpen()).isFalse();
        EditorView view = views.get(0);
        assertThat(TutorialFakes.shownIn(view).page()).isEqualTo(1);
        assertThat(view.inspector().selectedTab()).contains(TutorialExtension.SECTION);
        assertThat(preferences.tutorialDue()).isFalse();
    }

    @Test
    void laterClosesTheWindowAndTheWelcomeComesAtTheNextStart() {
        TutorialFakes.FakeWelcome welcome = welcomeShown();

        welcome.welcome.laterButton().doClick(0);

        assertThat(welcome.isOpen()).isFalse();
        assertThat(tutorialRunning()).isFalse();
        assertThat(preferences.tutorialDue()).isTrue();
        views.forEach(EditorView::dispose);
        views.clear();
        newExtensions();
        tutorialReady.get(newView()).run();
        assertThat(onlyWelcome().isOpen()).isTrue();
    }

    @Test
    void theCloseBoxOfTheWelcomeIsLater() {
        TutorialFakes.FakeWelcome welcome = welcomeShown();

        welcome.welcome.later(); // the dialog's close box and Esc

        assertThat(welcome.isOpen()).isFalse();
        assertThat(tutorialRunning()).isFalse();
        assertThat(preferences.tutorialDue()).isTrue();
    }

    @Test
    void neverAgainClosesItForGood() {
        TutorialFakes.FakeWelcome welcome = welcomeShown();

        welcome.welcome.neverButton().doClick(0);

        assertThat(welcome.isOpen()).isFalse();
        assertThat(tutorialRunning()).isFalse();
        assertThat(preferences.tutorialDue()).isFalse();
    }

    @Test
    void closingAfterStartingKeepsItSeen() {
        TutorialFakes.FakeWelcome welcome = welcomeShown();
        welcome.welcome.startButton().doClick(0);

        TutorialFakes.shownIn(views.get(0)).skipButton().doClick(0);

        assertThat(tutorialRunning()).isFalse();
        assertThat(preferences.tutorialDue()).isFalse();
    }

    @Test
    void aTutorialOpenedFromTheMenuAlreadyCountsAsSeenWhenTheStartComes() {
        EditorView view = newView();
        item(view).doClick(0);

        tutorialReady.get(view).run();

        assertThat(shown()).isEmpty();
        assertThat(TutorialFakes.shownIn(view).page()).isEqualTo(1);
        assertThat(preferences.tutorialDue()).isFalse();
    }

    @Test
    void anUpgradedUserNeverGetsItByItself() {
        preferences.setNewsShownVersion("0.9");
        EditorView view = newView();

        tutorialReady.get(view).run();

        assertThat(shown()).isEmpty();
        assertThat(preferences.tutorialDue()).isFalse();
    }

    @Test
    void closedBeforeItShowedItComesAtTheNextStart() {
        aiWorking = true;
        tutorialReady.get(newView()).run();
        views.forEach(EditorView::dispose);
        views.clear();

        aiWorking = false;
        newExtensions();
        EditorView next = newView();
        tutorialReady.get(next).run();

        assertThat(onlyWelcome().isOpen()).isTrue();
    }

    @Test
    void startedWithFilesItWaitsForTheNextStart() {
        whatsNew.startHold().openedFiles();
        EditorView view = newView();

        tutorialReady.get(view).run();

        assertThat(shown()).isEmpty();
        assertThat(preferences.tutorialDue()).isTrue();
    }

    // --- «Muéstrame dónde» and «Pruébalo con este circuito» ---

    private static boolean ringShowing(EditorView view) {
        for (Component child : SwingUtilities.getRootPane(view).getLayeredPane().getComponents()) {
            if (child instanceof TutorialRing) {
                return true;
            }
        }
        return false;
    }

    @Test
    void showWhereBlinksThePagesTargetInTheWindowThatOwnsTheTutorial() {
        EditorView view = newView();
        item(view).doClick(0);
        TutorialPanel panel = TutorialFakes.shownIn(view);
        assertThat(panel.showWhereButton().isEnabled()).isTrue();

        panel.showWhereButton().doClick(0);

        assertThat(ringShowing(view)).isTrue();
        ticker.advance(3 * 700);
        assertThat(ringShowing(view)).isFalse();
    }

    @Test
    void unfoldingThePaletteTurnsShowWhereOnAgainOnceTheColumnIsLaidOutWithoutChangingThePage() throws Exception {
        EditorView view = newView();
        item(view).doClick(0);
        TutorialPanel panel = TutorialFakes.shownIn(view);
        view.leftColumn().addAbovePalette("Circuito", new JPanel()); // the accordion: the palette can fold
        JRootPane root = SwingUtilities.getRootPane(view);
        UiTestSupport.layOut(root);
        view.leftColumn().setFolded(LeftColumn.Section.PALETTE, true);
        UiTestSupport.layOut(root); // as the running app does while it stays folded
        assertThat(panel.showWhereButton().isEnabled()).isFalse();

        view.leftColumn().setFolded(LeftColumn.Section.PALETTE, false); // Ver ▸ Paneles ▸ Paleta, same page
        UiTestSupport.layOut(root); // Swing lays the column out on its next turn, before the tutorial looks again
        UiTestSupport.settle();

        assertThat(panel.showWhereButton().isEnabled()).as("the hand test of 2026-11-30: it stayed off").isTrue();
        assertThat(panel.showWhereButton().getToolTipText()).isNull();
    }

    @Test
    void aHiddenPaletteDisablesShowWhereOnItsPageWithTheReasonAndNeverHidesTheButton() {
        EditorView view = newView();
        item(view).doClick(0);
        TutorialPanel panel = TutorialFakes.shownIn(view);
        view.leftColumn().addAbovePalette("Circuito", new JPanel()); // the accordion: the palette can fold
        view.leftColumn().setFolded(LeftColumn.Section.PALETTE, true);

        assertThat(panel.showWhereButton().isEnabled()).isFalse();
        assertThat(panel.showWhereButton().isVisible()).isTrue();
        assertThat(panel.showWhereButton().getToolTipText()).isEqualTo(Messages.text("tutorial.where.palette"));
        panel.showPage(2);
        assertThat(panel.showWhereButton().isEnabled()).isTrue();
        assertThat(panel.showWhereButton().getToolTipText()).isNull();
        view.leftColumn().setFolded(LeftColumn.Section.PALETTE, false);
        UiTestSupport.layOut(SwingUtilities.getRootPane(view));
        panel.showPage(1);
        assertThat(panel.showWhereButton().isEnabled()).isTrue();
    }

    @Test
    void tryItOpensTheScenesCircuitNamedFromTheBundleAndTheTutorialStaysOpen() {
        EditorView view = newView();
        item(view).doClick(0);
        TutorialPanel panel = TutorialFakes.shownIn(view);
        panel.showPage(3);

        panel.tryButton().doClick(0);

        assertThat(scenesRead).containsExactly("step-3.vsim");
        assertThat(openedByTrying).hasSize(1);
        assertThat(openedByTrying.get(0).name()).isEqualTo(Messages.text("tutorial.circuitName"));
        assertThat(TutorialFakes.shownIn(view)).isSameAs(panel);
    }

    @Test
    void tryItOnTheFirstPageOpensAnEmptyCircuit() {
        EditorView view = newView();
        UiTestSupport.place(view.openDocument(), StandardComponentTypes.SWITCH, 30, 30, java.util.Map.of());
        item(view).doClick(0);

        TutorialFakes.shownIn(view).tryButton().doClick(0);

        assertThat(scenesRead).isEmpty();
        // the start opened the fresh circuit first (the user's tab is not empty), then the click another one
        assertThat(openedByTrying).hasSize(2).allMatch(CircuitDocument::isEmpty);
        assertThat(openedByTrying.get(1).name()).isEqualTo(Messages.text("tutorial.circuitName"));
    }

    @Test
    void aSceneThatCannotBeReadMakesTryItDoNothing() {
        EditorView view = newView();
        item(view).doClick(0);
        TutorialPanel panel = TutorialFakes.shownIn(view);
        scenesFail = true;
        panel.showPage(2);

        panel.tryButton().doClick(0);

        assertThat(scenesRead).containsExactly("step-2.vsim");
        assertThat(openedByTrying).isEmpty();
        assertThat(TutorialFakes.shownIn(view)).isSameAs(panel);
    }
}
