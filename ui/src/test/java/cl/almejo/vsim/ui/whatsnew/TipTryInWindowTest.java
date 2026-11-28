package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.DocumentWindows;
import cl.almejo.vsim.ui.app.RecordingKeyDispatchers;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.shortcuts.ShortcutsExtension;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.panes.SplitViewsExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The tip of the day's «Probarlo» with only an action, on a new empty circuit, in a window whose only tab is untouched
 * (a first launch's): the new circuit replaces that tab, never itself, so the window and VSim stay.
 */
class TipTryInWindowTest {

    private static final String SPLIT_VIEW = "tip.splitView.title";

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final DocumentWindows<HeadlessWindow> windows = new DocumentWindows<>();
    private HeadlessWindow window;

    @BeforeEach
    void windowWithTheTip() {
        Messages.initialize(Messages.SPANISH);
        preferences.setNewsShownVersion("0.8"); // not a first launch: the tip may come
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
        WhatsNewExtension whatsNew = new WhatsNewExtension(new WhatsNewExtension.Seams("0.8",
                version -> Optional.empty(), StartupNotices.NewsRule.ONCE_PER_VERSION, (view, ready) -> () -> { },
                noAi, (view, news, ended) -> () -> { }, StartupNotices.TipRule.ONCE_PER_DAY,
                () -> LocalDate.of(2026, 11, 28)));
        List<Tip> tips = List.of(new Tip("action-only", TipKind.IMAGE, SPLIT_VIEW, "tip.splitView.text",
                List.of("placeholder.png"), Optional.empty(),
                Optional.of(new Tip.Trial(Optional.empty(), Optional.of("window.splitVertical")))));
        TipOfTheDayExtension tipOfTheDay = new TipOfTheDayExtension(whatsNew, new TipOfTheDayExtension.Seams(
                () -> tips, (view, ready) -> () -> { }, noAi, new RecordingKeyDispatchers(), ManualFrameTicker::new,
                () -> 0L, candidate -> false, Runnable::run));
        List<EditorExtension> extensions = List.of(new SplitViewsExtension(), whatsNew, tipOfTheDay,
                new ShortcutsExtension());
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                preferences, new ComponentLibrary(), extensions);
        window = new HeadlessWindow(windows, services, preferences);
    }

    @AfterEach
    void close() {
        window.dispose();
    }

    @Test
    void probarloOnANewEmptyCircuitReplacesTheUntouchedTabAndKeepsTheWindow() {
        EditorView untouched = window.openUntouched();
        tipItem(untouched).doClick(0);

        card(untouched).tryButton().doClick(0);

        assertThat(window.emptiedCount()).as("the window never closes (VSim would quit)").isZero();
        assertThat(window.tabs().views()).hasSize(1).doesNotContain(untouched);
        EditorView tried = window.tabs().activeView();
        assertThat(tried.openDocument().document().name()).isEqualTo(Messages.text(SPLIT_VIEW));
        assertThat(tried.panes()).hasSize(2);
    }

    private static JMenuItem tipItem(EditorView view) {
        JMenu help = view.menu(MenuId.HELP);
        for (int index = 0; index < help.getItemCount(); index++) {
            JMenuItem item = help.getItem(index);
            if (item != null && Messages.text("action.tipOfTheDay").equals(item.getText())) {
                return item;
            }
        }
        throw new AssertionError("no «Consejo del día» in Ayuda: " + UiTestSupport.texts(help));
    }

    private static TipCard card(EditorView view) {
        for (Component child : SwingUtilities.getRootPane(view).getLayeredPane().getComponents()) {
            if (child instanceof TipCard card) {
                return card;
            }
        }
        throw new AssertionError("no tip card");
    }
}
