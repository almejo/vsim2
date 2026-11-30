package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import java.util.ArrayList;
import java.util.List;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.onEditor;
import static org.assertj.core.api.Assertions.assertThat;

/** The welcome: a compact message before the tutorial starts in the right panel, headless. */
class TutorialWelcomeTest {

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final List<String> calls = new ArrayList<>();
    private OpenDocument document;
    private EditorView view;

    @BeforeEach
    void aViewAndSpanish() throws Exception {
        Messages.initialize(Messages.SPANISH);
        document = new OpenDocument(new CircuitDocument(), StandardComponentTypes.registry(), null, false);
        onEditor(() -> {
            view = new EditorView(document, new EditorServices(PainterRegistry.standard(),
                    new Appearance(ColorScheme.LIGHT), preferences, new ComponentLibrary(), List.of()), NO_WINDOW);
            return null;
        });
    }

    @AfterEach
    void close() throws Exception {
        onEditor(() -> {
            view.dispose();
            return null;
        });
        document.close();
    }

    private TutorialWelcome welcome() throws Exception {
        return onEditor(() -> new TutorialWelcome(() -> view, new TutorialWelcome.Handlers(() -> calls.add("start"),
                () -> calls.add("later"), () -> calls.add("never"))));
    }

    @Test
    void itShowsItsHeadingTextAndThreeButtons() throws Exception {
        TutorialWelcome welcome = welcome();

        assertThat(welcome.title()).isEqualTo("Bienvenido a VSim");
        assertThat(welcome.headingText()).isEqualTo("Bienvenido a VSim");
        assertThat(welcome.textItems()).isNotEmpty();
        assertThat(welcome.neverButton().getText()).isEqualTo("No volver a mostrar");
        assertThat(welcome.laterButton().getText()).isEqualTo("Más tarde");
        assertThat(welcome.startButton().getText()).isEqualTo("Empezar ›");
    }

    @Test
    void eachButtonTellsItsAnswer() throws Exception {
        TutorialWelcome welcome = welcome();

        welcome.startButton().doClick(0);
        welcome.laterButton().doClick(0);
        welcome.neverButton().doClick(0);
        welcome.later(); // the dialog's close box and Esc

        assertThat(calls).containsExactly("start", "later", "never", "later");
    }

    @Test
    void theHeadingIsClearlyBiggerAndBoldAndTheTextALittleBiggerThanNormal() throws Exception {
        TutorialWelcome welcome = welcome();
        float normal = onEditor(() -> new JLabel().getFont().getSize2D());

        assertThat(welcome.headingFont().getSize2D()).isGreaterThanOrEqualTo(normal * 1.5f);
        assertThat(welcome.headingFont().isBold()).isTrue();
        assertThat(welcome.bodyFont().getSize2D()).isGreaterThan(normal)
                .isLessThan(welcome.headingFont().getSize2D());
    }

    @Test
    void itScalesWithTheInterfaceSize() throws Exception {
        int normal = welcome().getPreferredSize().width;

        UiTestSupport.atDoubleUiScale(() -> {
            TutorialWelcome scaled = welcome();
            assertThat(scaled.getPreferredSize().width).isGreaterThan(normal * 3 / 2);
            // the heading follows the label font of the look installed now (compare within the same look)
            float label = onEditor(() -> new JLabel().getFont().getSize2D());
            assertThat(scaled.headingFont().getSize2D()).isGreaterThanOrEqualTo(label * 1.5f);
        });
    }
}
