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
import cl.almejo.vsim.ui.shortcuts.KeyNames;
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
import java.awt.Dimension;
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

/** The tutorial's page in the right panel: pages, step bar, keys and buttons, headless, with injected pictures. */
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
                page -> calls.add("where " + page), page -> calls.add("try " + page),
                page -> calls.add("enlarge " + page), () -> { }, () -> { }), page -> Optional.empty()));
    }

    /** {@code panel} in the scroll pane the right panel holds, laid out {@code width} wide and 900 tall. */
    private static void layOutAt(TutorialPanel panel, int width) throws Exception {
        onEditor(() -> {
            javax.swing.JScrollPane scroll = panel.inScrollPane();
            scroll.setSize(width, 900);
            for (int pass = 0; pass < 3; pass++) { // the text measures itself in the width it was given
                scroll.validate();
                UiTestSupport.layOut(scroll);
                panel.revalidate();
            }
            scroll.validate();
            UiTestSupport.layOut(scroll);
            return null;
        });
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
    void theArrowsWorkOnlyWithTheFocusInsideThePage() throws Exception {
        TutorialPanel panel = panel();
        for (KeyStroke arrow : List.of(RIGHT, LEFT)) {
            assertThat(panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(arrow)).isNotNull();
            assertThat(panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(arrow)).isNull();
        }
    }

    @Test
    void enterOnAFocusedButtonPressesThatButtonAndOnTheLastPageTheStartCloses() throws Exception {
        TutorialPanel panel = panel();
        assertThat(panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(ENTER))
                .as("Enter is no longer the panel's: it presses the focused button").isNull();
        pressOn(panel.primaryButton(), ENTER);
        pressOn(panel.primaryButton(), ENTER);
        assertThat(panel.page()).isEqualTo(3);
        pressOn(panel.backButton(), ENTER);
        assertThat(panel.page()).isEqualTo(2);
        pressOn(panel.showWhereButton(), ENTER);
        assertThat(calls).containsExactly("where 2");
        panel.showPage(5);
        assertThat(panel.primaryButton().getText()).isEqualTo("Empezar");
        pressOn(panel.primaryButton(), ENTER);
        assertThat(calls).containsExactly("where 2", "close");
        assertThat(panel.page()).isEqualTo(5);
        panel.showPage(2);
        pressOn(panel.skipButton(), ENTER);
        assertThat(calls).as("«Saltar» ends it; it never goes to the next page").endsWith("close", "close");
        assertThat(panel.page()).isEqualTo(2);
    }

    /** What Enter does while {@code button} has the focus. */
    private static void pressOn(javax.swing.AbstractButton button, KeyStroke stroke) {
        Object name = button.getInputMap(JComponent.WHEN_FOCUSED).get(stroke);
        assertThat(name).as("a binding for " + stroke + " on " + button.getText()).isNotNull();
        button.getActionMap().get(name).actionPerformed(new ActionEvent(button, 0, "key"));
    }

    @Test
    void escapeDoesNothingInThePanelSkipClosesAndTheRightArrowDoesNotPassTheLastPage() throws Exception {
        TutorialPanel panel = panel();
        assertThat(panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(ESCAPE)).isNull();
        assertThat(panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(ESCAPE)).isNull();
        panel.skipButton().doClick();
        assertThat(calls).containsExactly("close");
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
    void aStepTakesTheFocusAndEnterOrSpaceOrAScreenReaderGoesToIt() throws Exception {
        TutorialPanel panel = panel();
        JComponent step = panel.steps().step(3);
        assertThat(step.isFocusable()).isTrue();

        pressFocused(step, ENTER);
        assertThat(panel.page()).isEqualTo(3);
        pressFocused(panel.steps().step(5), KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0));
        assertThat(panel.page()).isEqualTo(5);

        javax.accessibility.AccessibleContext read = panel.steps().step(2).getAccessibleContext();
        assertThat(read.getAccessibleRole()).isEqualTo(javax.accessibility.AccessibleRole.PUSH_BUTTON);
        assertThat(read.getAccessibleAction().getAccessibleActionCount()).isEqualTo(1);
        onEditor(() -> read.getAccessibleAction().doAccessibleAction(0));
        assertThat(panel.page()).isEqualTo(2);
    }

    @Test
    void thePictureTakesTheFocusAndEnterOrAScreenReaderShowsItLarge() throws Exception {
        TutorialPanel panel = panel();
        panel.showPage(2);
        JComponent picture = panel.pictureBox();
        assertThat(picture.isFocusable()).isTrue();

        pressFocused(picture, ENTER);
        assertThat(calls).containsExactly("enlarge 2");

        javax.accessibility.AccessibleContext read = picture.getAccessibleContext();
        assertThat(read.getAccessibleRole()).isEqualTo(javax.accessibility.AccessibleRole.PUSH_BUTTON);
        assertThat(read.getAccessibleName()).isEqualTo(Messages.format("tutorial.picture", 2));
        onEditor(() -> read.getAccessibleAction().doAccessibleAction(0));
        assertThat(calls).containsExactly("enlarge 2", "enlarge 2");
    }

    /** {@code stroke} on {@code component} while it has the focus, through its key binding. */
    private static void pressFocused(JComponent component, KeyStroke stroke) throws Exception {
        Object name = component.getInputMap(JComponent.WHEN_FOCUSED).get(stroke);
        assertThat(name).as("a binding for " + stroke).isNotNull();
        onEditor(() -> {
            component.getActionMap().get(name).actionPerformed(new ActionEvent(component, 0, "key"));
            return null;
        });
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
    void theHeaderCountsTheStepsAndNoLabelUnderTheBarSaysTheStepAgain() throws Exception {
        TutorialPanel panel = panel();
        assertThat(panel.headerTitle()).isEqualTo("Primeros pasos · 1 de 5");
        panel.showPage(4);
        assertThat(panel.headerTitle()).isEqualTo("Primeros pasos · 4 de 5");
        assertThat(panel.steps().shortNames()).containsExactly("Piezas", "Cables", "Simula", "Tabla", "Sigue");
        assertThat(TutorialFakes.findAll(panel, javax.swing.JLabel.class)).extracting(javax.swing.JLabel::getText)
                .noneMatch(text -> text != null && text.startsWith("Paso "));
    }

    @Test
    void aClickOnThePictureAsksToSeeItLargeWithAHandAndATooltip() throws Exception {
        TutorialPanel panel = panel();
        panel.showPage(3);
        JComponent picture = panel.pictureBox();
        assertThat(picture.getCursor().getType()).isEqualTo(java.awt.Cursor.HAND_CURSOR);
        assertThat(picture.getToolTipText()).isEqualTo("Clic para ver grande");

        onEditor(() -> {
            picture.setSize(picture.getPreferredSize());
            for (java.awt.event.MouseListener listener : picture.getMouseListeners()) {
                listener.mouseClicked(new java.awt.event.MouseEvent(picture, java.awt.event.MouseEvent.MOUSE_CLICKED,
                        0, 0, 10, 10, 1, false, java.awt.event.MouseEvent.BUTTON1));
            }
            return null;
        });

        assertThat(calls).containsExactly("enlarge 3");
    }

    @Test
    void inANarrowPanelTheStepBarComesFirstThePictureTakesTheWidthAndEverythingFits() throws Exception {
        TutorialPanel panel = panel();
        int width = com.formdev.flatlaf.util.UIScale.scale(320);
        layOutAt(panel, width);

        Dimension picture = panel.pictureBox().getSize();
        assertThat(panel.steps().getY()).isLessThan(panel.pictureBox().getY());
        assertThat(picture.width).isGreaterThan(width * 8 / 10).isLessThanOrEqualTo(width);
        assertHasThePicturesAspect(picture);
        assertThat(panel.steps().getPreferredSize().width).isLessThanOrEqualTo(width);
        for (Component child : panel.getComponents()) {
            assertThat(child.getX() + child.getWidth()).as(child.toString()).isLessThanOrEqualTo(width);
        }
        assertThat(panel.getWidth()).as("it never scrolls sideways").isEqualTo(width);
    }

    @Test
    void theTextWrapsToThePanelsWidth() throws Exception {
        TutorialPanel panel = panel();
        layOutAt(panel, com.formdev.flatlaf.util.UIScale.scale(460));
        int wide = textView(panel).getHeight();

        layOutAt(panel, com.formdev.flatlaf.util.UIScale.scale(260));

        assertThat(textView(panel).getHeight()).isGreaterThan(wide);
        assertThat(textView(panel).getWidth()).isLessThanOrEqualTo(com.formdev.flatlaf.util.UIScale.scale(260));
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
    void bothBundlesHaveTheStepBarWelcomeAndPanelKeys() {
        List<String> keys = new ArrayList<>(List.of("tutorial.stepName",
                "tutorial.windowTitle", "tutorial.welcome.title", "tutorial.welcome.text", "tutorial.welcome.never",
                "tutorial.welcome.later", "tutorial.welcome.start", "tutorial.enlarge", "tutorial.close",
                "action.tutorial"));
        for (int page = 1; page <= 5; page++) {
            keys.add("tutorial.page" + page + ".short");
        }
        for (java.util.Locale language : List.of(Messages.SPANISH, java.util.Locale.ENGLISH)) {
            assertThat(keys).allSatisfy(key -> assertThat(Messages.bundle(language).getString(key)).isNotBlank());
            assertThat(Messages.bundle(language).containsKey("tutorial.stepCaption")).as("gone with its label")
                    .isFalse();
        }
    }

    @Test
    void anActionIdInTheTextShowsTheKeyTheUserHasNow() throws Exception {
        List<String> controlZ = KeyNames.keys(KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK),
                KeyNames.MAC_NOTATION);
        TutorialPanel panel = panel();
        panel.showPage(2);
        assertThat(keysOf(panel)).containsExactly(controlZ);
        new KeyBindings(preferences).assign("edit.undo",
                KeyStroke.getKeyStroke(KeyEvent.VK_U, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK));
        panel.showPage(2);
        assertThat(keysOf(panel)).doesNotContain(controlZ).hasSize(1);
    }

    private static List<List<String>> keysOf(TutorialPanel panel) {
        return panel.textItems().stream().filter(FlowText.Keys.class::isInstance)
                .map(item -> ((FlowText.Keys) item).keys()).toList();
    }

    @Test
    void thePictureBoxHasTheRightAspectAndTheTextOfThePageChanges() throws Exception {
        TutorialPanel panel = panel();
        Dimension box = panel.pictureBox().getPreferredSize();
        assertHasThePicturesAspect(box);
        panel.showPage(4);
        assertThat(panel.titleText()).isEqualTo("Mira cómo se comporta");
    }

    @Test
    void anOpenPanelGrowsWhenTheInterfaceSizeChanges() throws Exception {
        TutorialPanel panel = panel();
        int normal = panel.getPreferredSize().width;

        UiTestSupport.atDoubleUiScale(() -> {
            onEditor(() -> {
                SwingUtilities.updateComponentTreeUI(panel); // what FlatLaf does to every window on a size change
                return null;
            });
            onEditor(() -> null); // what it left for later
            assertThat(panel.getPreferredSize().width).isGreaterThan(normal * 3 / 2);
        });
    }

    /** The page's text (the title is a flowing text too). */
    private static FlowTextView textView(TutorialPanel panel) {
        for (Component child : panel.getComponents()) {
            if (child instanceof FlowTextView found && found.flow().items().equals(panel.textItems())) {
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
    @Test
    void thePrimaryButtonWearsTheDefaultButtonsColourOnEveryPageInEitherTheme() throws Exception {
        javax.swing.LookAndFeel previous = javax.swing.UIManager.getLookAndFeel();
        try {
            TutorialPanel panel = panel();
            for (javax.swing.LookAndFeel theme : List.of(new com.formdev.flatlaf.FlatLightLaf(),
                    new com.formdev.flatlaf.FlatDarkLaf())) {
                onEditor(() -> {
                    javax.swing.UIManager.setLookAndFeel(theme);
                    javax.swing.SwingUtilities.updateComponentTreeUI(panel); // the same panel, the theme changed
                    return null;
                });
                Color defaultBackground = javax.swing.UIManager.getColor("Button.default.background");
                for (int page = 1; page <= 5; page++) {
                    int shown = page;
                    onEditor(() -> {
                        panel.showPage(shown);
                        return null;
                    });
                    assertThat(panel.primaryButton().getBackground())
                            .as("%s, page %d (the hand test of 2026-11-30)", theme.getName(), page)
                            .isEqualTo(defaultBackground);
                }
            }
        } finally {
            onEditor(() -> {
                javax.swing.UIManager.setLookAndFeel(previous);
                return null;
            });
        }
    }

    /** {@code box} has the pictures' aspect, give or take a pixel of rounding. */
    private static void assertHasThePicturesAspect(Dimension box) {
        int width = TutorialPictures.WIDTH;
        assertThat(box.width * TutorialPictures.HEIGHT)
                .isBetween(box.height * width - width, box.height * width + width);
    }
}
