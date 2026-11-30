package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.DocumentWindows;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Primeros pasos» belongs to the window, not to a tab: one per window, it outlives the tab that opened it (also the
 * untouched first tab that «Pruébalo» replaces), it points at what the window shows now, and it goes with the window.
 * Over the real tabs of a window and the application's rule of what a new circuit replaces ({@link HeadlessWindow}).
 */
class TutorialInWindowTest {

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final DocumentWindows<HeadlessWindow> windows = new DocumentWindows<>();
    private final Map<EditorView, Runnable> tutorialReady = new HashMap<>();
    private final List<FakeDisplay> displays = new ArrayList<>();
    private final List<HeadlessWindow> opened = new ArrayList<>();
    private final ManualFrameTicker ticker = new ManualFrameTicker();
    /** The views whose Lógica ▸ Tabla de verdad… was asked: the real feature is not installed in these tests. */
    private final List<EditorView> truthTableAsked = new ArrayList<>();
    private WhatsNewExtension whatsNew;
    private TutorialExtension tutorial;

    /** What the window would do: remembers its panel and how often it was brought to the front. */
    private static final class FakeDisplay implements TutorialDisplay {

        private TutorialPanel panel;
        private final List<String> titles = new ArrayList<>();
        private boolean open;
        private int broughtToFront;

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
            broughtToFront++;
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

    @BeforeEach
    void spanishAndExtensions() {
        Messages.initialize(Messages.SPANISH);
        WhatsNewExtension.AiActivity noAi = new WhatsNewExtension.AiActivity() {
            @Override
            public boolean working() {
                return false;
            }

            @Override
            public Runnable addListener(Runnable listener) {
                return () -> { };
            }
        };
        whatsNew = new WhatsNewExtension(new WhatsNewExtension.Seams("0.10",
                version -> Optional.of(new NewsFile(version, List.of())), StartupNotices.NewsRule.ONCE_PER_VERSION,
                (view, ready) -> () -> { }, noAi, (view, news, ended) -> () -> { },
                StartupNotices.TipRule.ONCE_PER_DAY, () -> LocalDate.of(2026, 11, 28)));
        tutorial = new TutorialExtension(whatsNew, new TutorialExtension.Seams(
                (view, ready) -> {
                    tutorialReady.put(view, ready);
                    return () -> tutorialReady.remove(view);
                }, noAi, () -> {
                    FakeDisplay display = new FakeDisplay();
                    displays.add(display);
                    return display;
                }, () -> page -> Optional.<BufferedImage>empty(), TutorialCircuits::read, () -> ticker, ticker::now,
                candidate -> true));
    }

    @AfterEach
    void close() {
        opened.forEach(HeadlessWindow::dispose);
    }

    private HeadlessWindow newWindow() {
        RecordingKeyDispatchers keyHooks = new RecordingKeyDispatchers();
        ShortcutSheetExtension sheet = new ShortcutSheetExtension(new ShortcutSheetExtension.Seams(keyHooks,
                ManualFrameTicker::new, () -> 0L, candidate -> false, Runnable::run));
        EditorExtension truthTable = view -> {
            JMenuItem entry = new JMenuItem(Actions.of(Messages.text("action.truthTable"),
                    () -> truthTableAsked.add(view)));
            view.menu(MenuId.LOGIC).add(entry);
            return () -> view.menu(MenuId.LOGIC).remove(entry);
        };
        List<EditorExtension> extensions = List.of(sheet, truthTable, whatsNew, tutorial);
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                preferences, new ComponentLibrary(), extensions);
        HeadlessWindow window = new HeadlessWindow(windows, services, preferences);
        opened.add(window);
        return window;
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

    private List<FakeDisplay> shown() {
        return displays.stream().filter(FakeDisplay::isOpen).toList();
    }

    private FakeDisplay onlyDisplay() {
        assertThat(shown()).hasSize(1);
        return shown().get(0);
    }

    // --- «Pruébalo» on a first launch: one untouched tab ---

    @Test
    void tryingAPageReplacesTheUntouchedTabKeepsTheWindowAndTheTutorial() {
        HeadlessWindow window = newWindow();
        EditorView untouched = window.openUntouched();
        item(untouched).doClick(0);
        FakeDisplay display = onlyDisplay();
        display.panel.showPage(3);

        display.panel.tryButton().doClick(0);

        assertThat(window.emptiedCount()).as("the window never closes (VSim would quit)").isZero();
        assertThat(window.tabs().views()).hasSize(1).doesNotContain(untouched);
        CircuitDocument tried = window.tabs().activeView().openDocument().document();
        assertThat(tried.name()).isEqualTo(Messages.text("tutorial.circuitName"));
        assertThat(display.isOpen()).isTrue();
        assertThat(shown()).hasSize(1);
    }

    @Test
    void tryingTheSecondPageOpensItsSceneAndTheTutorialStaysOpen() {
        HeadlessWindow window = newWindow();
        EditorView untouched = window.openUntouched();
        item(untouched).doClick(0);
        FakeDisplay display = onlyDisplay();
        display.panel.showPage(2);

        display.panel.tryButton().doClick(0);

        assertThat(window.emptiedCount()).isZero();
        assertThat(window.tabs().views()).hasSize(1).doesNotContain(untouched);
        assertThat(window.tabs().activeView().openDocument().document().components()).isNotEmpty();
        assertThat(display.isOpen()).isTrue();
        assertThat(display.panel.page()).isEqualTo(2);
    }

    // --- one per window, about what the window shows now ---

    @Test
    void theMenuOfAnotherTabBringsTheSameTutorialToTheFrontOnItsPage() {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        item(first).doClick(0);
        FakeDisplay display = onlyDisplay();
        display.panel.showPage(3);
        display.panel.tryButton().doClick(0); // a second tab, «Mi primer circuito»
        EditorView second = window.tabs().activeView();

        item(second).doClick(0);

        assertThat(displays).hasSize(1);
        assertThat(display.isOpen()).isTrue();
        assertThat(display.broughtToFront).isEqualTo(1);
        assertThat(display.panel.page()).isEqualTo(3);
    }

    @Test
    void showWhereFollowsTheTabTheWindowShowsNow() {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first); // «Pruébalo» keeps it
        item(first).doClick(0);
        FakeDisplay display = onlyDisplay();
        display.panel.showPage(2);
        display.panel.tryButton().doClick(0);
        EditorView second = window.tabs().activeView();
        assertThat(second).isNotSameAs(first);
        assertThat(window.tabs().views()).contains(first);

        display.panel.showPage(1);

        assertThat(display.panel.showWhereButton().isEnabled()).as("the palette of the tab shown now").isTrue();
        display.panel.showWhereButton().doClick(0);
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
        item(first).doClick(0);
        FakeDisplay display = onlyDisplay();
        display.panel.tryButton().doClick(0);
        EditorView second = window.tabs().activeView();
        second.leftColumn().addAbovePalette("Circuito", new JPanel());
        second.leftColumn().setFolded(LeftColumn.Section.PALETTE, true);
        window.layOut();
        assertThat(display.panel.showWhereButton().isEnabled()).isFalse();

        window.tabs().activate(first);
        window.layOut();

        assertThat(display.panel.showWhereButton().isEnabled()).as("the first tab shows its palette").isTrue();
    }

    // --- «Pruébalo» reuses its tab ---

    private EditorView tryFromAnotherTab(HeadlessWindow window, FakeDisplay display, int page) {
        display.panel.showPage(page);
        display.panel.tryButton().doClick(0);
        return window.tabs().activeView();
    }

    @Test
    void tryingTwiceLoadsTheSecondSceneInTheSameTab() {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first);
        item(first).doClick(0);
        FakeDisplay display = onlyDisplay();

        EditorView firstTry = tryFromAnotherTab(window, display, 2);
        int tabs = window.tabs().views().size();
        EditorView secondTry = tryFromAnotherTab(window, display, 3);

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
        item(first).doClick(0);
        FakeDisplay display = onlyDisplay();
        EditorView firstTry = tryFromAnotherTab(window, display, 2);
        int tabs = window.tabs().views().size();
        UiTestSupport.place(firstTry.openDocument(), StandardComponentTypes.SWITCH, 30, 30, Map.of());

        EditorView secondTry = tryFromAnotherTab(window, display, 2);

        assertThat(window.tabs().views()).hasSize(tabs + 1).contains(firstTry, secondTry);
        assertThat(secondTry).isNotSameAs(firstTry);
    }

    @Test
    void aClosedTutorialTabMakesTheNextTryOpenANewOne() {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first);
        item(first).doClick(0);
        FakeDisplay display = onlyDisplay();
        EditorView firstTry = tryFromAnotherTab(window, display, 2);
        window.tabs().closeGroup(firstTry.openDocument());
        int tabs = window.tabs().views().size();

        EditorView secondTry = tryFromAnotherTab(window, display, 2);

        assertThat(window.tabs().views()).hasSize(tabs + 1).contains(secondTry).doesNotContain(firstTry);
    }

    @Test
    void theLoadedPartsBlinkInTheRing() throws Exception {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first);
        item(first).doClick(0);
        FakeDisplay display = onlyDisplay();

        EditorView tried = tryFromAnotherTab(window, display, 3);
        SwingUtilities.invokeAndWait(() -> { });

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
        item(view).doClick(0);
        FakeDisplay display = onlyDisplay();

        assertThat(display.panel.tryButton().isEnabled()).isFalse();
        assertThat(display.panel.tryButton().isVisible()).isTrue();
        assertThat(display.panel.tryButton().getToolTipText()).isEqualTo(Messages.text("tutorial.try.alreadyEmpty"));

        UiTestSupport.place(view.openDocument(), StandardComponentTypes.SWITCH, 30, 30, Map.of());

        assertThat(display.panel.tryButton().isEnabled()).as("a part was placed").isTrue();
        assertThat(display.panel.tryButton().getToolTipText()).isNull();
        display.panel.showPage(2);
        assertThat(display.panel.tryButton().isEnabled()).isTrue();
    }

    @Test
    void pageFourTryLoadsTheSceneAndAsksTheNewTabForItsTruthTable() {
        HeadlessWindow window = newWindow();
        EditorView first = window.openUntouched();
        touch(first);
        item(first).doClick(0);
        FakeDisplay display = onlyDisplay();
        display.panel.showPage(4);

        display.panel.tryButton().doClick(0);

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
        item(first).doClick(0);
        FakeDisplay display = onlyDisplay();
        display.panel.tryButton().doClick(0);

        window.tabs().closeGroup(first.openDocument());
        assertThat(display.isOpen()).isTrue();

        window.tabs().closeGroup(window.tabs().activeDocument());
        assertThat(window.emptiedCount()).isEqualTo(1);
        assertThat(display.isOpen()).isFalse();
    }

    @Test
    void eachWindowHasItsOwnTutorial() {
        EditorView inFirst = newWindow().openUntouched();
        EditorView inSecond = newWindow().openUntouched();

        item(inFirst).doClick(0);
        item(inSecond).doClick(0);

        assertThat(shown()).hasSize(2);
    }

    // --- the start ---

    @Test
    void openFromTheMenuBeforeTheStartsTurnItCountsAsShown() {
        HeadlessWindow window = newWindow();
        EditorView view = window.openUntouched();
        assertThat(preferences.tutorialDue()).isTrue();
        item(view).doClick(0);

        tutorialReady.get(view).run();

        assertThat(displays).hasSize(1);
        assertThat(onlyDisplay().broughtToFront).isEqualTo(1);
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
