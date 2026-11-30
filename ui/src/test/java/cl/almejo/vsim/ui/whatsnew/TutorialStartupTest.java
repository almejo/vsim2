package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.library.ComponentLibrary;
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
 * «Primeros pasos» in the application: Ayuda ▸ «Primeros pasos» right after «Atajos de teclado», and the window that
 * comes by itself to a new user in the first window of a run (after the window settles and while nothing holds it).
 */
class TutorialStartupTest {

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final Map<EditorView, Runnable> newsReady = new HashMap<>();
    private final Map<EditorView, Runnable> tutorialReady = new HashMap<>();
    private final List<Runnable> aiListeners = new ArrayList<>();
    private final List<FakeDisplay> displays = new ArrayList<>();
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

    /** What the window would do: remembers its panel instead of showing anything. */
    private static final class FakeDisplay implements TutorialDisplay {

        private TutorialPanel panel;
        private final List<String> titles = new ArrayList<>();
        private boolean open;

        @Override
        public void open(TutorialPanel shown) {
            panel = shown;
            open = true;
        }

        @Override
        public void setTitle(String title) {
            titles.add(title);
        }

        @Override
        public void toFront() {
        }

        @Override
        public void close() {
            open = false;
        }

        @Override
        public boolean isOpen() {
            return open;
        }
    }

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
                    FakeDisplay display = new FakeDisplay();
                    displays.add(display);
                    return display;
                }, () -> page -> Optional.<BufferedImage>empty(), name -> {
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

    /** The tutorial windows showing now (the views here share one window: at most one). */
    private List<FakeDisplay> shown() {
        return displays.stream().filter(FakeDisplay::isOpen).toList();
    }

    private FakeDisplay onlyDisplay() {
        assertThat(shown()).hasSize(1);
        return shown().get(0);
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

        assertThat(onlyDisplay().isOpen()).isTrue();
        assertThat(onlyDisplay().panel.onWelcome()).isFalse(); // from the menu it opens at step 1, no welcome
        assertThat(onlyDisplay().panel.page()).isEqualTo(1);
        assertThat(preferences.tutorialDue()).isFalse(); // a menu opening is not the start's
    }

    @Test
    void theWindowTitleFollowsThePage() {
        EditorView view = newView();
        item(view).doClick(0);
        FakeDisplay display = onlyDisplay();

        display.panel.showPage(4);
        display.panel.showPage(2);

        assertThat(display.titles).containsExactly("Primeros pasos · 4 de 5", "Primeros pasos · 2 de 5");
        assertThat(display.panel.windowTitle()).isEqualTo("Primeros pasos · 2 de 5");
    }

    @Test
    void skippingClosesTheWindow() {
        EditorView view = newView();
        item(view).doClick(0);

        FakeDisplay display = onlyDisplay();
        display.panel.skip();

        assertThat(display.isOpen()).isFalse();
    }

    @Test
    void disposingTheViewClosesItsTutorial() {
        EditorView view = newView();
        item(view).doClick(0);
        FakeDisplay display = onlyDisplay();

        view.dispose();

        assertThat(display.isOpen()).isFalse();
    }

    // --- when it comes by itself ---

    @Test
    void aNewUsersFirstWindowShowsTheWelcomeWhenItSettlesAndItIsStillOwedUntilTheUserAnswers() {
        EditorView first = newView();
        EditorView second = newView();
        assertThat(shown()).isEmpty();

        tutorialReady.get(first).run();
        tutorialReady.get(second).run();

        assertThat(onlyDisplay().isOpen()).isTrue();
        assertThat(onlyDisplay().panel.onWelcome()).isTrue();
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

        assertThat(onlyDisplay().isOpen()).isTrue();
        assertThat(preferences.tutorialDue()).isTrue();
    }

    private FakeDisplay welcomeShown() {
        tutorialReady.get(newView()).run();
        return onlyDisplay();
    }

    @Test
    void startGoesToStepOneInTheSameWindowAndTheWelcomeIsNeverOwedAgain() {
        FakeDisplay display = welcomeShown();

        display.panel.primaryButton().doClick(0);

        assertThat(display.isOpen()).isTrue();
        assertThat(display.panel.page()).isEqualTo(1);
        assertThat(display.titles).containsExactly("Primeros pasos · 1 de 5");
        assertThat(preferences.tutorialDue()).isFalse();
    }

    @Test
    void laterClosesTheWindowAndTheWelcomeComesAtTheNextStart() {
        FakeDisplay display = welcomeShown();

        display.panel.backButton().doClick(0);

        assertThat(display.isOpen()).isFalse();
        assertThat(preferences.tutorialDue()).isTrue();
        views.forEach(EditorView::dispose);
        views.clear();
        newExtensions();
        tutorialReady.get(newView()).run();
        assertThat(onlyDisplay().panel.onWelcome()).isTrue();
    }

    @Test
    void theCloseBoxOfTheWelcomeIsLater() {
        FakeDisplay display = welcomeShown();

        display.panel.skip(); // the window's close box and Esc

        assertThat(display.isOpen()).isFalse();
        assertThat(preferences.tutorialDue()).isTrue();
    }

    @Test
    void neverAgainClosesItForGood() {
        FakeDisplay display = welcomeShown();

        display.panel.skipButton().doClick(0);

        assertThat(display.isOpen()).isFalse();
        assertThat(preferences.tutorialDue()).isFalse();
    }

    @Test
    void closingAfterStartingKeepsItSeen() {
        FakeDisplay display = welcomeShown();
        display.panel.primaryButton().doClick(0);

        display.panel.skip();

        assertThat(display.isOpen()).isFalse();
        assertThat(preferences.tutorialDue()).isFalse();
    }

    @Test
    void aTutorialOpenedFromTheMenuAlreadyCountsAsSeenWhenTheStartComes() {
        EditorView view = newView();
        item(view).doClick(0);

        tutorialReady.get(view).run();

        assertThat(onlyDisplay().panel.onWelcome()).isFalse();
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

        assertThat(onlyDisplay().isOpen()).isTrue();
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
        TutorialPanel panel = onlyDisplay().panel;
        assertThat(panel.showWhereButton().isEnabled()).isTrue();

        panel.showWhereButton().doClick(0);

        assertThat(ringShowing(view)).isTrue();
        ticker.advance(3 * 700);
        assertThat(ringShowing(view)).isFalse();
    }

    @Test
    void aHiddenPaletteDisablesShowWhereOnItsPageWithTheReasonAndNeverHidesTheButton() {
        EditorView view = newView();
        item(view).doClick(0);
        TutorialPanel panel = onlyDisplay().panel;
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
        FakeDisplay display = onlyDisplay();
        display.panel.showPage(3);

        display.panel.tryButton().doClick(0);

        assertThat(scenesRead).containsExactly("step-3.vsim");
        assertThat(openedByTrying).hasSize(1);
        assertThat(openedByTrying.get(0).name()).isEqualTo(Messages.text("tutorial.circuitName"));
        assertThat(display.isOpen()).isTrue();
    }

    @Test
    void tryItOnTheFirstPageOpensAnEmptyCircuit() {
        EditorView view = newView();
        UiTestSupport.place(view.openDocument(), StandardComponentTypes.SWITCH, 30, 30, java.util.Map.of());
        item(view).doClick(0);

        onlyDisplay().panel.tryButton().doClick(0);

        assertThat(scenesRead).isEmpty();
        assertThat(openedByTrying).hasSize(1);
        assertThat(openedByTrying.get(0).isEmpty()).isTrue();
        assertThat(openedByTrying.get(0).name()).isEqualTo(Messages.text("tutorial.circuitName"));
    }

    @Test
    void aSceneThatCannotBeReadMakesTryItDoNothing() {
        EditorView view = newView();
        item(view).doClick(0);
        FakeDisplay display = onlyDisplay();
        scenesFail = true;
        display.panel.showPage(2);

        display.panel.tryButton().doClick(0);

        assertThat(scenesRead).containsExactly("step-2.vsim");
        assertThat(openedByTrying).isEmpty();
        assertThat(display.isOpen()).isTrue();
    }
}
