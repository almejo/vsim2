package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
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
import cl.almejo.vsim.ui.window.MenuId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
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
    private boolean aiWorking;
    private String running = "0.10";
    private WhatsNewExtension whatsNew;
    private TutorialExtension tutorial;

    /** What the window would do: remembers its panel instead of showing anything. */
    private static final class FakeDisplay implements TutorialDisplay {

        private TutorialPanel panel;
        private boolean open;

        @Override
        public void open(TutorialPanel shown) {
            panel = shown;
            open = true;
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
                }, () -> page -> Optional.<BufferedImage>empty()));
    }

    private EditorView newView() {
        RecordingKeyDispatchers keyHooks = new RecordingKeyDispatchers();
        ShortcutSheetExtension sheet = new ShortcutSheetExtension(new ShortcutSheetExtension.Seams(keyHooks,
                ManualFrameTicker::new, () -> 0L, candidate -> false, Runnable::run));
        List<EditorExtension> extensions = List.of(sheet, whatsNew, tutorial);
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                preferences, new ComponentLibrary(), extensions);
        OpenDocument openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        documents.add(openDocument);
        EditorView view = new EditorView(openDocument, services, NO_WINDOW);
        views.add(view);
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

    /** Each view has a window of its own; these are the ones showing now. */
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
        assertThat(onlyDisplay().panel.page()).isEqualTo(1);
        assertThat(preferences.tutorialDue()).isFalse(); // a menu opening is not the start's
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
    void aNewUsersFirstWindowShowsItWhenItSettlesAndItIsSeenFromThen() {
        EditorView first = newView();
        EditorView second = newView();
        assertThat(shown()).isEmpty();

        tutorialReady.get(first).run();
        tutorialReady.get(second).run();

        assertThat(onlyDisplay().isOpen()).isTrue();
        assertThat(preferences.tutorialDue()).isFalse();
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
}
