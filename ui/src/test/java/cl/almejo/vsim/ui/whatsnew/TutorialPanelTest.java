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
import cl.almejo.vsim.ui.shortcuts.KeyBindings;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.onEditor;
import static org.assertj.core.api.Assertions.assertThat;

/** The window's content: pages, step bar, keys and buttons, headless, with injected pictures. */
class TutorialPanelTest {

    private static final KeyStroke RIGHT = KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0);
    private static final KeyStroke LEFT = KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0);
    private static final KeyStroke ENTER = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0);
    private static final KeyStroke ESCAPE = KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0);
    private static final Color RED = new Color(200, 30, 30);
    private static final Color BLUE = new Color(30, 30, 200);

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

    private TutorialPanel panel() throws Exception {
        return onEditor(() -> new TutorialPanel(() -> view, new TutorialPanel.Handlers(() -> calls.add("close"),
                page -> calls.add("where " + page), page -> calls.add("try " + page)), page -> Optional.empty(), false));
    }

    private static void press(TutorialPanel panel, KeyStroke stroke) {
        Object name = panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(stroke);
        assertThat(name).as("a binding for " + stroke).isNotNull();
        Action action = panel.getActionMap().get(name);
        action.actionPerformed(new ActionEvent(panel, 0, "key"));
    }

    @Test
    void thePictureIsNamedForScreenReadersWithItsPage() throws Exception {
        TutorialPanel panel = panel();
        assertThat(panel.pictureBox().getAccessibleContext().getAccessibleName())
                .isEqualTo(Messages.format("tutorial.picture", 1));

        onEditor(() -> {
            panel.showPage(4);
            return null;
        });

        assertThat(panel.pictureBox().getAccessibleContext().getAccessibleName())
                .isEqualTo(Messages.format("tutorial.picture", 4));
    }

    @Test
    void startsOnPageOneWithBackDisabledAndSkipAlwaysThere() throws Exception {
        TutorialPanel panel = panel();
        assertThat(panel.page()).isEqualTo(1);
        assertThat(panel.backButton().isEnabled()).isFalse();
        assertThat(panel.skipButton().isVisible()).isTrue();
        assertThat(panel.titleText()).isEqualTo("Pon las piezas");
        assertThat(panel.primaryButton().getText()).isEqualTo("Siguiente ›");
    }

    @Test
    void arrowsMoveBetweenPagesAndStopAtTheFirst() throws Exception {
        TutorialPanel panel = panel();
        press(panel, RIGHT);
        press(panel, RIGHT);
        assertThat(panel.page()).isEqualTo(3);
        assertThat(panel.backButton().isEnabled()).isTrue();
        press(panel, LEFT);
        press(panel, LEFT);
        press(panel, LEFT);
        assertThat(panel.page()).isEqualTo(1);
        assertThat(calls).isEmpty();
    }

    @Test
    void enterIsThePrimaryButtonAndOnTheLastPageItClosesWithStart() throws Exception {
        TutorialPanel panel = panel();
        for (int step = 0; step < 4; step++) {
            press(panel, ENTER);
        }
        assertThat(panel.page()).isEqualTo(5);
        assertThat(panel.primaryButton().getText()).isEqualTo("Empezar");
        assertThat(calls).isEmpty();
        press(panel, ENTER);
        assertThat(calls).containsExactly("close");
        assertThat(panel.page()).isEqualTo(5);
    }

    @Test
    void escapeAndSkipCloseAndTheRightArrowDoesNotPassTheLastPage() throws Exception {
        TutorialPanel panel = panel();
        press(panel, ESCAPE);
        panel.skipButton().doClick();
        assertThat(calls).containsExactly("close", "close");
        panel.showPage(5);
        press(panel, RIGHT);
        assertThat(panel.page()).isEqualTo(5);
    }

    @Test
    void theTwoActionButtonsCallTheirHandlersWithThePage() throws Exception {
        TutorialPanel panel = panel();
        panel.showPage(3);
        panel.showWhereButton().doClick();
        panel.tryButton().doClick();
        assertThat(calls).containsExactly("where 3", "try 3");
    }

    @Test
    void showWhereCanBeDisabledWithItsReasonAsTooltip() throws Exception {
        TutorialPanel panel = panel();
        panel.setShowWhereState(false, "La Paleta está oculta");
        assertThat(panel.showWhereButton().isEnabled()).isFalse();
        assertThat(panel.showWhereButton().getToolTipText()).isEqualTo("La Paleta está oculta");
        panel.setShowWhereState(true, null);
        assertThat(panel.showWhereButton().isEnabled()).isTrue();
        assertThat(panel.showWhereButton().getToolTipText()).isNull();
    }

    @Test
    void aStepClickShowsItsPageAndEachStepIsNamedByItsPageAndShortName() throws Exception {
        TutorialPanel panel = panel();
        StepBar steps = panel.steps();
        steps.click(4);
        assertThat(panel.page()).isEqualTo(4);
        assertThat(steps.current()).isEqualTo(4);
        assertThat(steps.step(3).getAccessibleContext().getAccessibleName()).isEqualTo("Paso 3 de 5: Simula");
    }

    @Test
    void aMouseClickOnAStepGoesToIt() throws Exception {
        TutorialPanel panel = panel();
        JComponent step = panel.steps().step(4);
        onEditor(() -> {
            step.setSize(step.getPreferredSize());
            for (java.awt.event.MouseListener listener : step.getMouseListeners()) {
                listener.mouseClicked(new java.awt.event.MouseEvent(step, java.awt.event.MouseEvent.MOUSE_CLICKED,
                        0, 0, step.getWidth() / 2, step.getHeight() - 2, 1, false, java.awt.event.MouseEvent.BUTTON1));
            }
            return null;
        });

        assertThat(panel.page()).isEqualTo(4);
    }

    @Test
    void theCaptionAndTheShortNamesFollowThePage() throws Exception {
        TutorialPanel panel = panel();
        assertThat(panel.steps().caption()).isEqualTo("Paso 1 de 5");
        panel.showPage(4);
        assertThat(panel.steps().caption()).isEqualTo("Paso 4 de 5");
        assertThat(panel.windowTitle()).isEqualTo("Primeros pasos · 4 de 5");
        assertThat(panel.steps().shortNames()).containsExactly("Piezas", "Cables", "Simula", "Tabla", "Sigue");
    }

    @Test
    void theStepBarPaintsDoneAndCurrentStepsFilledWithTheAccentAndTheRestOutlinedReadAtPaintTime() throws Exception {
        TutorialPanel panel = panel();
        StepBar steps = panel.steps();
        panel.showPage(3);
        Color original = UIManager.getColor("Component.accentColor");
        try {
            UIManager.put("Component.accentColor", RED);
            assertThat(circleEdgeColour(steps, 1)).isEqualTo(RED);
            assertThat(circleEdgeColour(steps, 3)).isEqualTo(RED);
            assertThat(circleEdgeColour(steps, 4)).isNotEqualTo(RED);
            UIManager.put("Component.accentColor", BLUE);
            assertThat(circleEdgeColour(steps, 2)).isEqualTo(BLUE);
            panel.showPage(4);
            assertThat(circleEdgeColour(steps, 4)).isEqualTo(BLUE);
            panel.showPage(1);
            assertThat(circleEdgeColour(steps, 2)).isNotEqualTo(BLUE);
        } finally {
            UIManager.put("Component.accentColor", original);
        }
    }

    /** A pixel inside the circle of {@code index}, left of its number. */
    private static Color circleEdgeColour(StepBar steps, int index) throws Exception {
        return onEditor(() -> {
            JComponent step = steps.step(index);
            step.setSize(step.getPreferredSize());
            BufferedImage image = new BufferedImage(step.getWidth(), step.getHeight(), BufferedImage.TYPE_INT_ARGB);
            step.paint(image.getGraphics());
            return new Color(image.getRGB(step.getWidth() / 2 - steps.circleRadius() + 3,
                    steps.circleCentreY()), true);
        });
    }

    @Test
    void theStepBarGrowsWithTheUiScale() throws Exception {
        int normal = panel().steps().getPreferredSize().height;
        UiTestSupport.atDoubleUiScale(() -> assertThat(panel().steps().getPreferredSize().height)
                .isGreaterThan(normal * 3 / 2));
    }

    @Test
    void bothBundlesHaveTheStepBarAndWelcomeKeys() {
        List<String> keys = new ArrayList<>(List.of("tutorial.stepCaption", "tutorial.stepName",
                "tutorial.windowTitle", "tutorial.welcome.title", "tutorial.welcome.text", "tutorial.welcome.never",
                "tutorial.welcome.later", "tutorial.welcome.start"));
        for (int page = 1; page <= 5; page++) {
            keys.add("tutorial.page" + page + ".short");
        }
        for (java.util.Locale language : List.of(Messages.SPANISH, java.util.Locale.ENGLISH)) {
            assertThat(keys).allSatisfy(key -> assertThat(Messages.bundle(language).getString(key)).isNotBlank());
        }
    }

    // --- the welcome ---

    private TutorialPanel welcomePanel() throws Exception {
        return onEditor(() -> new TutorialPanel(() -> view, new TutorialPanel.Handlers(() -> calls.add("close"),
                page -> calls.add("where " + page), page -> calls.add("try " + page), () -> calls.add("seen")),
                page -> Optional.empty(), true));
    }

    @Test
    void theWelcomeShowsItsTextAndButtonsAndNoStepBarNorStepActions() throws Exception {
        TutorialPanel panel = welcomePanel();

        assertThat(panel.onWelcome()).isTrue();
        assertThat(panel.windowTitle()).isEqualTo("Bienvenido a VSim");
        assertThat(panel.titleText()).isEqualTo("Bienvenido a VSim");
        assertThat(panel.skipButton().getText()).isEqualTo("No volver a mostrar");
        assertThat(panel.backButton().getText()).isEqualTo("Más tarde");
        assertThat(panel.backButton().isEnabled()).isTrue();
        assertThat(panel.primaryButton().getText()).isEqualTo("Empezar ›");
        assertThat(panel.steps().isVisible()).isFalse();
        assertThat(panel.showWhereButton().isVisible()).isFalse();
        assertThat(panel.tryButton().isVisible()).isFalse();
        assertThat(panel.pictureBox().isVisible()).isFalse();
        assertThat(panel.textItems()).isNotEmpty();
    }

    @Test
    void theWelcomeIsACompactMessageMuchShorterThanAStepPage() throws Exception {
        TutorialPanel panel = welcomePanel();
        int welcomeHeight = panel.getPreferredSize().height;
        int welcomeWidth = panel.getPreferredSize().width;

        panel.primaryButton().doClick(0);

        assertThat(welcomeHeight).isLessThan(panel.getPreferredSize().height * 7 / 10);
        assertThat(welcomeWidth).isLessThan(panel.getPreferredSize().width * 9 / 10);
    }

    @Test
    void theWelcomeHeadingIsClearlyBiggerAndBoldAndItsTextALittleBiggerThanNormal() throws Exception {
        TutorialPanel panel = welcomePanel();
        float normal = onEditor(() -> new javax.swing.JLabel().getFont().getSize2D());

        assertThat(panel.headingFont().getSize2D()).isGreaterThanOrEqualTo(normal * 1.5f);
        assertThat(panel.headingFont().isBold()).isTrue();
        assertThat(panel.bodyFont().getSize2D()).isGreaterThan(normal).isLessThan(panel.headingFont().getSize2D());
    }

    @Test
    void theWelcomeScalesWithTheInterfaceSize() throws Exception {
        int normal = welcomePanel().getPreferredSize().width;

        UiTestSupport.atDoubleUiScale(() -> {
            TutorialPanel scaled = welcomePanel();
            assertThat(scaled.getPreferredSize().width).isGreaterThan(normal * 3 / 2);
            // the heading follows the label font of the look installed now (how FlatLaf scales fonts is its own
            // business, and a JVM that ran other looks before may not double them: compare within the same look)
            float label = onEditor(() -> new javax.swing.JLabel().getFont().getSize2D());
            assertThat(scaled.headingFont().getSize2D()).isGreaterThanOrEqualTo(label * 1.5f);
        });
    }

    @Test
    void startingTheTutorialAsksTheWindowToFitTheStepLayout() throws Exception {
        TutorialPanel panel = welcomePanel();
        int stepHeight = panel().getPreferredSize().height;
        List<Integer> heightsWhenAsked = new ArrayList<>();
        // the window packs right away: by then the picture, the step bar and the buttons must be back
        panel.whenSizeChanges(() -> heightsWhenAsked.add(panel.getPreferredSize().height));

        panel.primaryButton().doClick(0);

        assertThat(heightsWhenAsked).isNotEmpty();
        assertThat(heightsWhenAsked.getLast()).isEqualTo(stepHeight);
    }

    @Test
    void startGoesToStepOneInTheSameWindowAndCountsAsSeen() throws Exception {
        TutorialPanel panel = welcomePanel();

        panel.primaryButton().doClick(0);

        assertThat(panel.onWelcome()).isFalse();
        assertThat(panel.page()).isEqualTo(1);
        assertThat(panel.windowTitle()).isEqualTo("Primeros pasos · 1 de 5");
        assertThat(panel.steps().isVisible()).isTrue();
        assertThat(panel.pictureBox().isVisible()).isTrue();
        assertThat(panel.showWhereButton().isVisible()).isTrue();
        assertThat(panel.skipButton().getText()).isEqualTo("Saltar");
        assertThat(panel.backButton().getText()).isEqualTo("‹ Anterior");
        assertThat(panel.backButton().isEnabled()).isFalse();
        assertThat(calls).containsExactly("seen");
    }

    @Test
    void laterClosesWithoutCountingAsSeen() throws Exception {
        TutorialPanel panel = welcomePanel();

        panel.backButton().doClick(0);

        assertThat(calls).containsExactly("close");
    }

    @Test
    void neverAgainCountsAsSeenAndCloses() throws Exception {
        TutorialPanel panel = welcomePanel();

        panel.skipButton().doClick(0);

        assertThat(calls).containsExactly("seen", "close");
    }

    @Test
    void theCloseBoxAndEscOnTheWelcomeAreLater() throws Exception {
        TutorialPanel panel = welcomePanel();

        panel.skip(); // what the window's close box does
        press(panel, ESCAPE);

        assertThat(calls).containsExactly("close", "close");
    }

    @Test
    void enterIsStartAndTheArrowsDoNothingOnTheWelcome() throws Exception {
        TutorialPanel panel = welcomePanel();
        press(panel, RIGHT);
        press(panel, LEFT);
        assertThat(panel.onWelcome()).isTrue();

        press(panel, ENTER);

        assertThat(panel.page()).isEqualTo(1);
        assertThat(calls).containsExactly("seen");
    }

    @Test
    void afterStartingClosingOrSkippingJustCloses() throws Exception {
        TutorialPanel panel = welcomePanel();
        panel.primaryButton().doClick(0);
        calls.clear();

        panel.skipButton().doClick(0);

        assertThat(calls).containsExactly("close");
    }

    @Test
    void anActionIdInTheTextShowsTheKeyTheUserHasNow() throws Exception {
        TutorialPanel panel = panel();
        panel.showPage(2);
        assertThat(keysOf(panel)).containsExactly(List.of("Ctrl", "Z"));
        new KeyBindings(preferences).assign("edit.undo",
                KeyStroke.getKeyStroke(KeyEvent.VK_U, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK));
        panel.showPage(2);
        assertThat(keysOf(panel)).doesNotContain(List.of("Ctrl", "Z")).hasSize(1);
    }

    private static List<List<String>> keysOf(TutorialPanel panel) {
        return panel.textItems().stream().filter(FlowText.Keys.class::isInstance)
                .map(item -> ((FlowText.Keys) item).keys()).toList();
    }

    @Test
    void thePictureBoxHasTheRightAspectAndTheTextOfThePageChanges() throws Exception {
        TutorialPanel panel = panel();
        Dimension box = panel.pictureBox().getPreferredSize();
        assertThat(box.width * 784).isBetween(box.height * 1280 - 1280, box.height * 1280 + 1280);
        panel.showPage(4);
        assertThat(panel.titleText()).isEqualTo("Mira cómo se comporta");
    }

    @Test
    void anOpenPanelGrowsWhenTheInterfaceSizeChangesAndAsksItsWindowForRoom() throws Exception {
        TutorialPanel panel = panel();
        int normal = panel.getPreferredSize().width;
        List<String> resized = new ArrayList<>();
        panel.whenSizeChanges(() -> resized.add("resized"));

        UiTestSupport.atDoubleUiScale(() -> {
            onEditor(() -> {
                SwingUtilities.updateComponentTreeUI(panel); // what FlatLaf does to every window on a size change
                return null;
            });
            onEditor(() -> null); // what it left for later
            assertThat(panel.getPreferredSize().width).isGreaterThan(normal * 3 / 2);
        });
        assertThat(resized).isNotEmpty();
    }

    @Test
    void aTextPaintedTallerThanMeasuredAsksTheWindowForRoom() throws Exception {
        TutorialPanel panel = panel();
        List<String> resized = new ArrayList<>();
        panel.whenSizeChanges(() -> resized.add("resized"));
        FlowTextView text = textView(panel);

        onEditor(() -> {
            text.setSize(text.getPreferredSize().width, 4); // a scaled screen wrapped a word otherwise
            BufferedImage image = new BufferedImage(text.getWidth(), 4, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = image.createGraphics();
            text.paint(graphics);
            graphics.dispose();
            return null;
        });
        onEditor(() -> null);

        assertThat(resized).containsExactly("resized");
    }

    private static FlowTextView textView(Container container) {
        for (Component child : container.getComponents()) {
            if (child instanceof FlowTextView found) {
                return found;
            }
        }
        throw new AssertionError("no text in the panel");
    }

    @Test
    void thePanelGrowsWithTheUiScale() throws Exception {
        int normal = panel().getPreferredSize().width;
        UiTestSupport.atDoubleUiScale(() -> assertThat(panel().getPreferredSize().width)
                .isGreaterThan(normal * 3 / 2));
    }
}
