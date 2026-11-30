package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.ui.OnTheSwingThread;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.actions.KeyboardFocus;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.DocumentWindows;
import cl.almejo.vsim.ui.app.RecordingKeyDispatchers;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.session.WindowSession;
import cl.almejo.vsim.ui.session.WindowState;
import cl.almejo.vsim.ui.shortcuts.sheet.ShortcutSheetExtension;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.InspectorPanel;
import cl.almejo.vsim.ui.window.InspectorState;
import cl.almejo.vsim.ui.window.LeftColumn;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Primeros pasos» belongs to the window, not to a tab: one per window, in the right panel of the tab shown now; it
 * outlives the tab that opened it (also the untouched first tab that «Pruébalo» replaces), it points at what the window
 * shows now, and it goes with the window. Ending it gives the right panel back as it was.
 * Over the real tabs of a window and the application's rule of what a new circuit replaces ({@link HeadlessWindow}).
 */
@ExtendWith(OnTheSwingThread.class)
class TutorialInWindowTest {

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final DocumentWindows<HeadlessWindow> windows = new DocumentWindows<>();
    private final Map<EditorView, Runnable> tutorialReady = new HashMap<>();
    private final List<TutorialFakes.FakeWelcome> welcomes = new ArrayList<>();
    private final List<TutorialFakes.FakeBigPicture> bigPictures = new ArrayList<>();
    /** The pictures the tutorial shows: one plain image per page when {@link #withPictures}. */
    private boolean withPictures;
    private final List<HeadlessWindow> opened = new ArrayList<>();
    private final ManualFrameTicker ticker = new ManualFrameTicker();
    /** The views whose Lógica ▸ Tabla de verdad… was asked: the real feature is not installed in these tests. */
    private final List<EditorView> truthTableAsked = new ArrayList<>();
    private WhatsNewExtension whatsNew;
    private TutorialExtension.Seams seams;
    private TutorialExtension tutorial;
    /** A window too narrow for the toolbar's simulation buttons, and one wide enough for them. */
    private static final int NARROW = 420;
    private static final int WIDE = 1200;

    @BeforeEach
    void spanishAndExtensions() {
        Messages.initialize(Messages.SPANISH);
        whatsNew = new WhatsNewExtension(new WhatsNewExtension.Seams("0.10",
                version -> Optional.of(new NewsFile(version, List.of())), StartupNotices.NewsRule.ONCE_PER_VERSION,
                (view, ready) -> () -> { }, TutorialFakes.NO_AI, (view, news, ended) -> () -> { },
                StartupNotices.TipRule.ONCE_PER_DAY, () -> LocalDate.of(2026, 11, 28)));
        seams = new TutorialExtension.Seams(
                (view, ready) -> {
                    tutorialReady.put(view, ready);
                    return () -> tutorialReady.remove(view);
                }, TutorialFakes.NO_AI, () -> {
                    TutorialFakes.FakeWelcome welcome = new TutorialFakes.FakeWelcome();
                    welcomes.add(welcome);
                    return welcome;
                }, () -> {
                    TutorialFakes.FakeBigPicture bigPicture = new TutorialFakes.FakeBigPicture();
                    bigPictures.add(bigPicture);
                    return bigPicture;
                }, () -> page -> withPictures ? Optional.of(new BufferedImage(TutorialPictures.WIDTH,
                        TutorialPictures.HEIGHT, BufferedImage.TYPE_INT_RGB))
                        : Optional.<BufferedImage>empty(), TutorialCircuits::read, () -> ticker, ticker::now,
                candidate -> true);
        tutorial = new TutorialExtension(whatsNew, seams);
    }

    @AfterEach
    void close() {
        opened.forEach(HeadlessWindow::dispose);
    }

    private HeadlessWindow newWindow() {
        RecordingKeyDispatchers keyHooks = new RecordingKeyDispatchers();
        ShortcutSheetExtension sheet = new ShortcutSheetExtension(new ShortcutSheetExtension.Seams(keyHooks,
                ManualFrameTicker::new, () -> 0L, candidate -> false, Runnable::run));
        // known by its shortcut id, as the real one; its menu text does not matter
        EditorExtension truthTable = view -> view.registerShortcutAction("simulation.truthTable",
                Actions.of("Tabla", () -> truthTableAsked.add(view)));
        List<EditorExtension> extensions = List.of(sheet, truthTable, whatsNew, tutorial);
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                preferences, new ComponentLibrary(), extensions);
        HeadlessWindow window = new HeadlessWindow(windows, services, preferences);
        opened.add(window);
        return window;
    }


    /** The tutorial the window shows now, in its active tab's right panel. */
    private static TutorialPanel tutorialOf(HeadlessWindow window) {
        return TutorialFakes.shownIn(window.tabs().activeView());
    }

    // --- in the right panel ---

    @Test
    void theMenuOpensItInTheRightPanelAtStepOneWithItsIconAndHeader() {
        HeadlessWindow window = newWindow();
        EditorView view = window.openUntouched();

        TutorialFakes.helpItem(view, "action.tutorial").doClick(0);

        TutorialPanel panel = tutorialOf(window);
        assertThat(panel.page()).isEqualTo(1);
        assertThat(view.inspector().title(TutorialExtension.SECTION)).contains("Primeros pasos");
        assertThat(view.inspector().state().width()).isGreaterThanOrEqualTo(TutorialPanel.preferredPanelWidth());
        assertThat(welcomes.stream().filter(TutorialFakes.FakeWelcome::isOpen)).isEmpty();
        panel.showPage(2);
        assertThat(TutorialFakes.headerClose(view).isVisible()).isTrue();
    }

    @Test
    void theMenuASecondTimeSelectsItAgainOnItsPage() {
        HeadlessWindow window = newWindow();
        EditorView view = window.openUntouched();
        TutorialFakes.helpItem(view, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        panel.showPage(3);
        view.inspector().showTab(InspectorPanel.PROPERTIES); // the user looks at Propiedades

        TutorialFakes.helpItem(view, "action.tutorial").doClick(0);

        assertThat(tutorialOf(window)).isSameAs(panel);
        assertThat(panel.page()).isEqualTo(3);
        assertThat(TutorialFakes.findAll(view.inspector(), TutorialPanel.class)).hasSize(1);
    }

    @Test
    void endingTakesItsIconAwayAndRestoresThePageAndTheWidthTheUserHad() {
        HeadlessWindow window = newWindow();
        EditorView view = window.openUntouched();
        InspectorState before = new InspectorState(true, InspectorPanel.PROBLEMS,
                com.formdev.flatlaf.util.UIScale.scale(200));
        view.inspector().restore(before);
        TutorialFakes.helpItem(view, "action.tutorial").doClick(0);
        assertThat(view.inspector().state().width()).isGreaterThan(before.width());

        tutorialOf(window).skipButton().doClick(0);

        assertThat(view.inspector().state()).isEqualTo(before);
        assertThat(view.inspector().title(TutorialExtension.SECTION)).isEmpty();
        assertThat(TutorialFakes.tutorialIn(view)).isEmpty();
    }

    @Test
    void aSessionSavedWhileItShowsKeepsTheRightPanelAsItWasBefore(@TempDir Path folder) {
        HeadlessWindow window = newWindow();
        EditorView saved = window.openSaved(folder.resolve("mine.vsim"));
        InspectorState before = new InspectorState(false, InspectorPanel.NOTES,
                com.formdev.flatlaf.util.UIScale.scale(200));
        saved.inspector().restore(before);
        TutorialFakes.helpItem(saved, "action.tutorial").doClick(0);
        assertThat(window.tabs().activeView().inspector().isOpen()).isTrue();

        WindowSession session = window.tabs().session(WindowState.of(new Rectangle(0, 0, 1200, 800), false,
                saved.canvas().viewState())).orElseThrow();

        assertThat(session.inspector()).contains(before);
    }

    @Test
    void everyWayOfEndingItGivesTheFocusBackToTheCanvas() {
        for (int way = 0; way < 3; way++) {
            HeadlessWindow window = newWindow();
            EditorView view = window.openUntouched();
            List<Component> asked = new ArrayList<>();
            view.useKeyboardFocus(new KeyboardFocus() {
                @Override
                public Optional<Component> owner() {
                    return Optional.empty();
                }

                @Override
                public void request(Component target) {
                    asked.add(target);
                }
            });
            TutorialFakes.helpItem(view, "action.tutorial").doClick(0);
            TutorialPanel panel = tutorialOf(window);
            switch (way) {
                case 0 -> panel.skipButton().doClick(0);
                case 1 -> {
                    panel.showPage(TutorialPages.ALL.size());
                    panel.primaryButton().doClick(0);
                }
                default -> TutorialFakes.headerClose(view).doClick(0);
            }

            assertThat(asked).as("way %d", way).isNotEmpty();
            assertThat(asked.get(asked.size() - 1)).as("way %d", way).isSameAs(view.focusTarget());
        }
    }

    @Test
    void aHiddenRightPanelOpensForItAndIsHiddenAgainWhenItEnds() {
        HeadlessWindow window = newWindow();
        EditorView view = window.openUntouched();
        InspectorState hidden = new InspectorState(false, InspectorPanel.NOTES,
                com.formdev.flatlaf.util.UIScale.scale(300));
        view.inspector().restore(hidden);

        TutorialFakes.helpItem(view, "action.tutorial").doClick(0);
        assertThat(view.inspector().isOpen()).isTrue();
        TutorialFakes.headerClose(view).doClick(0); // the header's ×: the tutorial ends

        assertThat(view.inspector().state()).isEqualTo(hidden);
        assertThat(view.inspector().isOpen()).isFalse();
        assertThat(view.inspector().title(TutorialExtension.SECTION)).isEmpty();
    }

    @Test
    void startOnTheLastPageEndsItToo() {
        HeadlessWindow window = newWindow();
        EditorView view = window.openUntouched();
        TutorialFakes.helpItem(view, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        panel.showPage(5);

        panel.primaryButton().doClick(0);

        assertThat(view.inspector().selectedTab()).contains(InspectorPanel.PROPERTIES);
        assertThat(TutorialFakes.tutorialIn(view)).isEmpty();
    }

    @Test
    void switchingTabsKeepsItShownOnItsStep() {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first);
        TutorialFakes.helpItem(first, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        panel.showPage(2);
        panel.tryButton().doClick(0);
        EditorView second = window.tabs().activeView();
        assertThat(second).isNotSameAs(first);
        panel.showPage(4);

        window.tabs().activate(first);
        window.layOut();

        assertThat(TutorialFakes.shownIn(first)).isSameAs(panel);
        assertThat(panel.page()).isEqualTo(4);
        assertThat(TutorialFakes.tutorialIn(second)).as("one page, in the tab shown").isEmpty();
        assertThat(second.inspector().title(TutorialExtension.SECTION)).isEmpty();
        window.tabs().activate(second);
        assertThat(TutorialFakes.shownIn(second)).isSameAs(panel);
    }

    @Test
    void tryItKeepsItShownInTheNewTab() {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first);
        TutorialFakes.helpItem(first, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        panel.showPage(3);

        panel.tryButton().doClick(0);

        EditorView tried = window.tabs().activeView();
        assertThat(tried).isNotSameAs(first);
        assertThat(TutorialFakes.shownIn(tried)).isSameAs(panel);
        assertThat(panel.page()).isEqualTo(3);
    }

    @Test
    void aClickOnThePictureShowsItLarge() {
        withPictures = true;
        HeadlessWindow window = newWindow();
        EditorView view = window.openUntouched();
        TutorialFakes.helpItem(view, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        panel.showPage(2);

        panel.enlarge();

        assertThat(bigPictures).hasSize(1);
        assertThat(bigPictures.get(0).shown).containsExactly(Messages.format("tutorial.picture", 2));
        assertThat(bigPictures.get(0).pictures.get(0).getWidth()).isEqualTo(TutorialPictures.WIDTH);
        panel.skipButton().doClick(0);
        assertThat(bigPictures.get(0).closed).as("it goes with the tutorial").isPositive();
    }

    @Test
    void theBigPictureGoesWhenThePageTheTabOrTheLookChanges() {
        withPictures = true;
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first);
        TutorialFakes.helpItem(first, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        TutorialFakes.FakeBigPicture bigPicture = bigPictures.get(0);
        int closedBefore = bigPicture.closed;

        panel.enlarge();
        panel.showPage(2);
        assertThat(bigPicture.closed).as("another page").isEqualTo(closedBefore + 1);

        panel.enlarge();
        window.tabs().activate(first);
        assertThat(bigPicture.closed).as("another tab").isEqualTo(closedBefore + 2);

        panel.enlarge();
        panel.updateUI(); // what a theme change does to every component
        assertThat(bigPicture.closed).as("another look").isEqualTo(closedBefore + 3);
    }

    // --- «Pruébalo» on a first launch: one untouched tab ---

    @Test
    void tryingAPageReplacesTheUntouchedTabKeepsTheWindowAndTheTutorial() {
        HeadlessWindow window = newWindow();
        EditorView untouched = window.openUntouched();
        TutorialFakes.helpItem(untouched, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        panel.showPage(3);

        panel.tryButton().doClick(0);

        assertThat(window.emptiedCount()).as("the window never closes (VSim would quit)").isZero();
        assertThat(window.tabs().views()).hasSize(1).doesNotContain(untouched);
        CircuitDocument tried = window.tabs().activeView().openDocument().document();
        assertThat(tried.name()).isEqualTo(Messages.text("tutorial.circuitName"));
        assertThat(tutorialOf(window)).isSameAs(panel);
    }

    @Test
    void tryingTheSecondPageOpensItsSceneAndTheTutorialStaysOpen() {
        HeadlessWindow window = newWindow();
        EditorView untouched = window.openUntouched();
        TutorialFakes.helpItem(untouched, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        panel.showPage(2);

        panel.tryButton().doClick(0);

        assertThat(window.emptiedCount()).isZero();
        assertThat(window.tabs().views()).hasSize(1).doesNotContain(untouched);
        assertThat(window.tabs().activeView().openDocument().document().components()).isNotEmpty();
        assertThat(tutorialOf(window)).isSameAs(panel);
        assertThat(panel.page()).isEqualTo(2);
    }

    // --- one per window, about what the window shows now ---

    @Test
    void showWhereFollowsTheTabTheWindowShowsNow() {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first); // «Pruébalo» keeps it
        TutorialFakes.helpItem(first, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        panel.showPage(2);
        panel.tryButton().doClick(0);
        EditorView second = window.tabs().activeView();
        assertThat(second).isNotSameAs(first);
        assertThat(window.tabs().views()).contains(first);

        panel.showPage(1);

        assertThat(panel.showWhereButton().isEnabled()).as("the palette of the tab shown now").isTrue();
        panel.showWhereButton().doClick(0);
        Rectangle ring = ring(second).orElseThrow();
        JComponent palette = NewsTargets.findAll(second, NewsTargets.PALETTE).get(0);
        Rectangle paletteBounds = SwingUtilities.convertRectangle(palette, palette.getVisibleRect(),
                SwingUtilities.getRootPane(second).getLayeredPane());
        assertThat(ring.intersects(paletteBounds)).isTrue();
    }

    @Test
    void switchingTabsRefreshesShowWhere() {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first);
        TutorialFakes.helpItem(first, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        EditorView second = window.tabs().activeView(); // the fresh circuit the start opened
        assertThat(second).isNotSameAs(first);
        second.leftColumn().addAbovePalette("Circuito", new JPanel());
        second.leftColumn().setFolded(LeftColumn.Section.PALETTE, true);
        window.layOut();
        assertThat(panel.showWhereButton().isEnabled()).isFalse();

        window.tabs().activate(first);
        window.layOut();

        assertThat(panel.showWhereButton().isEnabled()).as("the first tab shows its palette").isTrue();
    }

    @Test
    void wideningTheWindowTurnsShowWhereOn() throws Exception {
        HeadlessWindow window = newWindow();
        EditorView view = window.openUntouched();
        window.resize(NARROW);
        TutorialFakes.helpItem(view, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        panel.showPage(3);
        UiTestSupport.settle();
        assertThat(panel.showWhereButton().isEnabled()).as("the simulation buttons do not fit").isFalse();

        window.resize(WIDE);
        UiTestSupport.settle();

        assertThat(panel.showWhereButton().isEnabled()).as("the wider window shows them").isTrue();
    }

    @Test
    void narrowingTheWindowTurnsShowWhereOff() throws Exception {
        HeadlessWindow window = newWindow();
        EditorView view = window.openUntouched();
        TutorialFakes.helpItem(view, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        panel.showPage(3);
        UiTestSupport.settle();
        assertThat(panel.showWhereButton().isEnabled()).isTrue();

        window.resize(NARROW);
        UiTestSupport.settle();

        assertThat(panel.showWhereButton().isEnabled()).as("the simulation buttons do not fit").isFalse();
        assertThat(panel.showWhereButton().getToolTipText()).isEqualTo(Messages.text("tutorial.where.toolbar"));
    }

    @Test
    void anotherInterfaceSizeRefreshesShowWhere() throws Exception {
        HeadlessWindow window = newWindow();
        EditorView view = window.openUntouched();
        TutorialFakes.helpItem(view, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        panel.showPage(3);
        UiTestSupport.settle();
        view.toolBar().setVisible(false); // what a larger interface does to buttons that no longer fit
        view.services().appearance().setInterfaceZoom(150);
        UiTestSupport.settle();

        assertThat(panel.showWhereButton().isEnabled()).isFalse();
    }

    // --- «Pruébalo» reuses its tab ---

    private EditorView tryFromAnotherTab(HeadlessWindow window, TutorialPanel panel, int page) {
        panel.showPage(page);
        panel.tryButton().doClick(0);
        return window.tabs().activeView();
    }

    @Test
    void tryingTwiceLoadsTheSecondSceneInTheSameTab() {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first);
        TutorialFakes.helpItem(first, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);

        EditorView firstTry = tryFromAnotherTab(window, panel, 2);
        int tabs = window.tabs().views().size();
        EditorView secondTry = tryFromAnotherTab(window, panel, 3);

        assertThat(window.tabs().views()).hasSize(tabs);
        assertThat(window.tabs().views()).doesNotContain(firstTry);
        assertThat(window.tabs().activeView()).isSameAs(secondTry);
        assertThat(secondTry.openDocument().document().name()).isEqualTo(Messages.text("tutorial.circuitName"));
        assertThat(secondTry.openDocument().isModified()).isFalse();
        assertThat(window.emptiedCount()).isZero();
    }

    @Test
    void anEditedTutorialTabIsKeptAndTheNextTryOpensAnotherOne() {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first);
        TutorialFakes.helpItem(first, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        EditorView firstTry = tryFromAnotherTab(window, panel, 2);
        int tabs = window.tabs().views().size();
        UiTestSupport.place(firstTry.openDocument(), StandardComponentTypes.SWITCH, 30, 30, Map.of());

        EditorView secondTry = tryFromAnotherTab(window, panel, 2);

        assertThat(window.tabs().views()).hasSize(tabs + 1).contains(firstTry, secondTry);
        assertThat(secondTry).isNotSameAs(firstTry);
    }

    @Test
    void aClosedTutorialTabMakesTheNextTryOpenANewOne() {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first);
        TutorialFakes.helpItem(first, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        EditorView firstTry = tryFromAnotherTab(window, panel, 2);
        window.tabs().closeGroup(firstTry.openDocument());
        int tabs = window.tabs().views().size();

        EditorView secondTry = tryFromAnotherTab(window, panel, 2);

        assertThat(window.tabs().views()).hasSize(tabs + 1).contains(secondTry).doesNotContain(firstTry);
    }

    @Test
    void theLoadedPartsBlinkInTheRing() throws Exception {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first);
        TutorialFakes.helpItem(first, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);

        EditorView tried = tryFromAnotherTab(window, panel, 3);
        UiTestSupport.settle();

        assertThat(ring(tried)).as("the ring around the parts that were loaded").isPresent();
        assertThat(ticker.isRunning()).isTrue();
        ticker.finish();
        assertThat(ring(tried)).isEmpty();
    }

    // --- page 1 and page 4 ---

    @Test
    void pageOneTryIsOffWithItsReasonWhileTheActiveCircuitIsEmpty() {
        HeadlessWindow window = newWindow();
        EditorView view = window.openUntouched();
        TutorialFakes.helpItem(view, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);

        assertThat(panel.tryButton().isEnabled()).isFalse();
        assertThat(panel.tryButton().isVisible()).isTrue();
        assertThat(panel.tryButton().getToolTipText()).isEqualTo(Messages.text("tutorial.try.alreadyEmpty"));

        UiTestSupport.place(view.openDocument(), StandardComponentTypes.SWITCH, 30, 30, Map.of());

        assertThat(panel.tryButton().isEnabled()).as("a part was placed").isTrue();
        assertThat(panel.tryButton().getToolTipText()).isNull();
        panel.showPage(2);
        assertThat(panel.tryButton().isEnabled()).isTrue();
    }

    @Test
    void pageFourTryLoadsTheSceneAndAsksTheNewTabForItsTruthTable() {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first);
        TutorialFakes.helpItem(first, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        panel.showPage(4);

        panel.tryButton().doClick(0);

        EditorView tried = window.tabs().activeView();
        assertThat(tried).isNotSameAs(first);
        assertThat(tried.openDocument().document().components()).isNotEmpty();
        assertThat(truthTableAsked).containsExactly(tried);
    }

    // --- it goes with the window ---

    @Test
    void closingTheTabThatOpenedItKeepsItAndClosingTheWindowClosesIt() {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first);
        TutorialFakes.helpItem(first, "action.tutorial").doClick(0);
        TutorialPanel panel = tutorialOf(window);
        EditorView fresh = window.tabs().activeView(); // the start opened it: «Pruébalo» is off on page 1 there
        window.tabs().activate(first); // the tutorial follows the user back to the tab that opened it
        assertThat(TutorialFakes.shownIn(first)).isSameAs(panel);

        window.tabs().closeGroup(first.openDocument());
        assertThat(TutorialFakes.shownIn(fresh)).as("it moved to the tab that remains").isSameAs(panel);

        EditorView last = window.tabs().activeView();
        window.tabs().closeGroup(window.tabs().activeDocument());
        assertThat(window.emptiedCount()).isEqualTo(1);
        assertThat(TutorialFakes.tutorialIn(last)).isEmpty();
    }

    @Test
    void eachWindowHasItsOwnTutorial() {
        EditorView inFirst = newWindow().openUntouched();
        EditorView inSecond = newWindow().openUntouched();

        TutorialFakes.helpItem(inFirst, "action.tutorial").doClick(0);
        TutorialFakes.helpItem(inSecond, "action.tutorial").doClick(0);

        assertThat(TutorialFakes.shownIn(inFirst)).isNotSameAs(TutorialFakes.shownIn(inSecond));
    }

    // --- the start works in a fresh circuit ---

    @Test
    void theMenuWithTheUsersCircuitInFrontOpensANewEmptyTabAndLeavesTheirsAlone() {
        HeadlessWindow window = newWindow();
        EditorView users = window.openUntouched();
        touch(users);

        TutorialFakes.helpItem(users, "action.tutorial").doClick(0);

        assertThat(window.tabs().views()).hasSize(2).contains(users);
        EditorView fresh = window.tabs().activeView();
        assertThat(fresh).isNotSameAs(users);
        assertThat(fresh.openDocument().document().isEmpty()).isTrue();
        assertThat(fresh.openDocument().displayName()).isEqualTo(Messages.text("tutorial.circuitName"));
        assertThat(fresh.openDocument().isModified()).isFalse();
        assertThat(fresh.openDocument().path()).isEmpty();
        assertThat(users.openDocument().document().isEmpty()).isFalse();
        assertThat(users.openDocument().isModified()).isFalse();
        assertThat(TutorialFakes.shownIn(fresh)).isNotNull();
    }

    @Test
    void theMenuWithAnEmptyUntitledTabInFrontReusesItAndNamesIt() {
        HeadlessWindow window = newWindow();
        EditorView untouched = window.openUntouched();

        TutorialFakes.helpItem(untouched, "action.tutorial").doClick(0);

        assertThat(window.tabs().views()).containsExactly(untouched);
        assertThat(window.tabs().activeView()).isSameAs(untouched);
        assertThat(untouched.openDocument().displayName()).isEqualTo(Messages.text("tutorial.circuitName"));
        assertThat(untouched.openDocument().document().name()).as("the tab is named, the document is not changed")
                .isBlank();
        assertThat(untouched.openDocument().isModified()).isFalse();
        assertThat(untouched.openDocument().isPristine()).isTrue();
    }

    @Test
    void startOnTheWelcomeDoesTheSame() {
        HeadlessWindow window = newWindow();
        EditorView untouched = window.openUntouched();
        tutorialReady.get(untouched).run();

        welcomes.get(0).welcome.startButton().doClick(0);

        assertThat(window.tabs().views()).containsExactly(untouched);
        assertThat(untouched.openDocument().displayName()).isEqualTo(Messages.text("tutorial.circuitName"));
        assertThat(untouched.openDocument().isModified()).isFalse();
    }

    @Test
    void startOnTheWelcomeOverTheUsersCircuitOpensAFreshTab() {
        HeadlessWindow window = newWindow();
        EditorView users = window.openUntouched();
        touch(users);
        tutorialReady.get(users).run();

        welcomes.get(0).welcome.startButton().doClick(0);

        assertThat(window.tabs().views()).hasSize(2).contains(users);
        assertThat(window.tabs().activeView().openDocument().displayName())
                .isEqualTo(Messages.text("tutorial.circuitName"));
    }

    @Test
    void theMenuWhenTheTutorialIsOpenAlreadyOpensNothing() {
        HeadlessWindow window = newWindow();
        EditorView users = window.openUntouched();
        touch(users);
        TutorialFakes.helpItem(users, "action.tutorial").doClick(0);
        int tabs = window.tabs().views().size();
        EditorView fresh = window.tabs().activeView();

        TutorialFakes.helpItem(fresh, "action.tutorial").doClick(0);

        assertThat(window.tabs().views()).hasSize(tabs);
        assertThat(window.tabs().activeView()).isSameAs(fresh);
    }

    @Test
    void tryingPageTwoAfterTheMenuStartReusesThatTab() {
        HeadlessWindow window = newWindow();
        EditorView users = window.openUntouched();
        touch(users);
        TutorialFakes.helpItem(users, "action.tutorial").doClick(0);
        EditorView started = window.tabs().activeView();
        TutorialPanel panel = tutorialOf(window);

        EditorView tried = tryFromAnotherTab(window, panel, 2);

        assertThat(window.tabs().views()).hasSize(2).contains(users).doesNotContain(started);
        assertThat(tried).isNotSameAs(users);
    }

    // --- the start ---

    @Test
    void aWindowWithoutTabsOpensNoWelcomeAndSaysSo() {
        WindowTutorial empty = new WindowTutorial(seams, () -> { });

        assertThat(empty.openWithWelcome(() -> { })).isFalse();
        assertThat(welcomes.stream().filter(TutorialFakes.FakeWelcome::isOpen)).isEmpty();
    }

    @Test
    void startingFromTheMenuCountsAsSeenForTheNextStarts() {
        HeadlessWindow window = newWindow();
        EditorView view = window.openUntouched();
        assertThat(preferences.tutorialDue()).isTrue();

        TutorialFakes.helpItem(view, "action.tutorial").doClick(0);

        assertThat(preferences.tutorialDue()).as("the welcome does not ask again").isFalse();
    }

    @Test
    void openFromTheMenuBeforeTheStartsTurnLeavesTheStartNothingToShow() {
        HeadlessWindow window = newWindow();
        EditorView view = window.openUntouched();
        assertThat(preferences.tutorialDue()).isTrue();
        TutorialFakes.helpItem(view, "action.tutorial").doClick(0);

        TutorialPanel panel = TutorialFakes.shownIn(view);
        view.inspector().showTab(InspectorPanel.PROPERTIES);

        tutorialReady.get(view).run();

        assertThat(welcomes.stream().filter(TutorialFakes.FakeWelcome::isOpen)).isEmpty();
        assertThat(TutorialFakes.tutorialIn(view)).contains(panel);
        assertThat(view.inspector().selectedTab()).as("left where the user put it").contains(InspectorPanel.PROPERTIES);
        assertThat(preferences.tutorialDue()).isFalse();
    }

    private static Optional<Rectangle> ring(EditorView view) {
        for (Component child : SwingUtilities.getRootPane(view).getLayeredPane().getComponents()) {
            if (child instanceof TutorialRing ring && !ring.rings().isEmpty()) {
                return Optional.of(ring.rings().get(0));
            }
        }
        return Optional.empty();
    }

    /** The user placed a part: the tab is not untouched any more, so a new circuit does not replace it. */
    private static void touch(EditorView view) {
        CircuitDocument document = view.openDocument().document();
        document.add(StandardComponentTypes.registry().require(StandardComponentTypes.SWITCH)
                .newComponent(document.newComponentId(), new GridPoint(2, 4), Rotation.R0, Map.of(), "A"));
    }
}
