package cl.almejo.vsim.ui.window.tabs;

import cl.almejo.vsim.ui.background.CircuitState;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.shortcuts.KeyNames;
import cl.almejo.vsim.ui.theme.FlatLafInstaller;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.KeyStroke;
import javax.swing.LookAndFeel;
import javax.swing.UIManager;

import static org.assertj.core.api.Assertions.assertThat;

class TabStripTest {

    private static final Object PROCESSOR = "lrv32im";
    private static final Object COUNTER = "contador";

    private final TabStripModel model = new TabStripModel();
    private TabStrip strip;
    private LookAndFeel previousLookAndFeel;

    @BeforeEach
    void create() throws Exception {
        // the strip reads its colours from the look and feel: pin a light one, whatever an earlier test of this JVM
        // left
        previousLookAndFeel = UIManager.getLookAndFeel();
        UIManager.setLookAndFeel(FlatLafInstaller.lookAndFeel("linux", false));
        Messages.initialize(Messages.SPANISH);
        model.add(new TabStripModel.Tab("lrv", PROCESSOR, Optional.empty(), "lrv32im", true));
        model.add(new TabStripModel.Tab("ram", PROCESSOR, Optional.of("ram"), "Ram", false));
        model.add(new TabStripModel.Tab("counter", COUNTER, Optional.empty(), "contador", false));
        strip = new TabStrip(model, () -> false);
        strip.setSize(600, TabStrip.HEIGHT);
        strip.doLayout();
    }

    @AfterEach
    void restoreLookAndFeel() throws Exception {
        UIManager.setLookAndFeel(previousLookAndFeel);
    }

    private Rectangle bounds(String tabId) {
        return strip.boundsOf(tabId).orElseThrow();
    }

    private void mouse(int id, int x, int y, int clickCount, int button, int modifiers) {
        strip.dispatchEvent(new MouseEvent(strip, id, 0, modifiers, x, y, x, y, clickCount, false, button));
    }

    private void click(Rectangle bounds, int clickCount, int button) {
        int x = bounds.x + 12;
        int y = bounds.y + bounds.height / 2;
        int modifiers = button == MouseEvent.BUTTON2 ? InputEvent.BUTTON2_DOWN_MASK : InputEvent.BUTTON1_DOWN_MASK;
        mouse(MouseEvent.MOUSE_PRESSED, x, y, clickCount, button, modifiers);
        mouse(MouseEvent.MOUSE_RELEASED, x, y, clickCount, button, 0);
        mouse(MouseEvent.MOUSE_CLICKED, x, y, clickCount, button, 0);
    }

    @Test
    void boundsOfEveryVisibleTabAreInsideTheStrip() {
        Rectangle strip = new Rectangle(0, 0, this.strip.getWidth(), this.strip.getHeight());
        for (TabStripModel.Tab tab : model.visibleTabs()) {
            assertThat(strip.contains(bounds(tab.id()))).as(tab.id()).isTrue();
        }
        assertThat(bounds("lrv").x).isLessThan(bounds("ram").x);
        assertThat(bounds("ram").x).isLessThan(bounds("counter").x);
    }

    @Test
    void aClickOnATabActivatesIt() {
        List<String> activated = new ArrayList<>();
        strip.onActivate(activated::add);
        click(bounds("counter"), 1, MouseEvent.BUTTON1);
        assertThat(activated).containsExactly("counter");
    }

    @Test
    void aMiddleClickClosesTheTab() {
        List<String> closed = new ArrayList<>();
        strip.onClose(closed::add);
        click(bounds("ram"), 1, MouseEvent.BUTTON2);
        assertThat(closed).containsExactly("ram");
    }

    @Test
    void aClickOnTheCrossClosesTheTab() {
        List<String> closed = new ArrayList<>();
        strip.onClose(closed::add);
        Rectangle cross = strip.closeBoundsOf("counter").orElseThrow();
        int x = cross.x + cross.width / 2;
        int y = cross.y + cross.height / 2;
        mouse(MouseEvent.MOUSE_PRESSED, x, y, 1, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
        mouse(MouseEvent.MOUSE_RELEASED, x, y, 1, MouseEvent.BUTTON1, 0);
        assertThat(closed).containsExactly("counter");
    }

    @Test
    void aDoubleClickOnTheMainTabTogglesFold() {
        List<Object> toggled = new ArrayList<>();
        strip.onFoldToggle(toggled::add);
        click(bounds("lrv"), 2, MouseEvent.BUTTON1);
        assertThat(toggled).containsExactly(PROCESSOR);
        click(bounds("ram"), 2, MouseEvent.BUTTON1);
        assertThat(toggled).as("a component tab does not fold").containsExactly(PROCESSOR);
    }

    @Test
    void aFoldedMainTabShowsItsBadgeAndAClickOnItUnfolds() {
        model.fold(PROCESSOR, true);
        strip.doLayout();
        assertThat(strip.boundsOf("ram")).isEmpty();
        Rectangle badge = strip.badgeBoundsOf("lrv").orElseThrow();
        assertThat(bounds("lrv").contains(badge)).isTrue();
        List<Object> toggled = new ArrayList<>();
        strip.onFoldToggle(toggled::add);
        int x = badge.x + badge.width / 2;
        int y = badge.y + badge.height / 2;
        mouse(MouseEvent.MOUSE_PRESSED, x, y, 1, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
        mouse(MouseEvent.MOUSE_RELEASED, x, y, 1, MouseEvent.BUTTON1, 0);
        assertThat(toggled).containsExactly(PROCESSOR);
    }

    private void showRunState(TabRunState shown, List<String> clicked) {
        strip.setRunStates(tab -> tab.isMain() ? Optional.of(shown) : Optional.empty(), tab -> clicked.add(tab.id()));
    }

    private String tooltipAt(Rectangle place) {
        return strip.getToolTipText(new MouseEvent(strip, MouseEvent.MOUSE_MOVED, 0, 0, place.x + place.width / 2,
                place.y + place.height / 2, 0, false));
    }

    @Test
    void theIconOfTheSimulationSaysWhatItDoesAndWhatAClickChanges() {
        Map<TabRunState, String> tooltips = Map.of(
                new TabRunState(CircuitState.RUNNING, true), "Corriendo · clic: pausar",
                new TabRunState(CircuitState.RUNNING, false), "Corriendo en segundo plano · clic: pausar",
                new TabRunState(CircuitState.PAUSED, true), "En pausa · clic: iniciar",
                new TabRunState(CircuitState.PAUSED, false), "En pausa · clic: iniciar en segundo plano",
                new TabRunState(CircuitState.HELD, false),
                "En pausa porque no se ve; sigue al volver · clic: seguir en segundo plano");
        Rectangle before = bounds("counter");
        tooltips.forEach((shown, tooltip) -> {
            showRunState(shown, new ArrayList<>());
            strip.doLayout();
            assertThat(tooltipAt(strip.runStateBoundsOf("counter").orElseThrow())).isEqualTo(tooltip);
            assertThat(bounds("counter")).as("the same width in every state").isEqualTo(before);
        });
        assertThat(strip.runStateBoundsOf("ram")).as("a component tab keeps its chip").isEmpty();
    }

    @Test
    void aClickOnTheIconOfTheSimulationNeitherActivatesNorFoldsNorDragsTheTab() {
        List<String> clicked = new ArrayList<>();
        List<Object> others = new ArrayList<>();
        showRunState(new TabRunState(CircuitState.RUNNING, false), clicked);
        strip.onActivate(others::add);
        strip.onFoldToggle(others::add);
        strip.onGroupDropped(others::add);
        Rectangle icon = strip.runStateBoundsOf("lrv").orElseThrow();
        int x = icon.x + icon.width / 2;
        int y = icon.y + icon.height / 2;

        mouse(MouseEvent.MOUSE_PRESSED, x, y, 1, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
        mouse(MouseEvent.MOUSE_RELEASED, x, y, 1, MouseEvent.BUTTON1, 0);
        assertThat(clicked).containsExactly("lrv");

        mouse(MouseEvent.MOUSE_CLICKED, x, y, 2, MouseEvent.BUTTON1, 0);
        mouse(MouseEvent.MOUSE_PRESSED, x, y, 1, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
        mouse(MouseEvent.MOUSE_DRAGGED, x + 100, y, 0, MouseEvent.NOBUTTON, InputEvent.BUTTON1_DOWN_MASK);
        mouse(MouseEvent.MOUSE_RELEASED, x + 100, y, 1, MouseEvent.BUTTON1, 0);
        assertThat(clicked).containsExactly("lrv");
        assertThat(others).isEmpty();
    }

    @Test
    void theRobotTakesThePlaceOfTheIconOfTheSimulation() {
        showRunState(new TabRunState(CircuitState.RUNNING, true), new ArrayList<>());
        strip.setMarks(tab -> Optional.of(new TabMark(TabMark.Phase.WORKING, Optional.empty())));

        assertThat(strip.runStateBoundsOf("lrv")).isEmpty();
    }

    @Test
    void aDragOfAComponentTabCarriesItsWholeGroup() {
        List<TabStrip.GroupDrop> drops = new ArrayList<>();
        strip.onGroupDropped(drops::add);
        Rectangle ram = bounds("ram");
        int y = ram.y + ram.height / 2;
        int start = ram.x + 10;
        mouse(MouseEvent.MOUSE_PRESSED, start, y, 1, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
        mouse(MouseEvent.MOUSE_DRAGGED, start + 3, y, 0, MouseEvent.NOBUTTON, InputEvent.BUTTON1_DOWN_MASK);
        assertThat(strip.currentDrag()).as("3 px is not a drag yet").isEmpty();
        int end = bounds("counter").x + bounds("counter").width - 2;
        mouse(MouseEvent.MOUSE_DRAGGED, end, y, 0, MouseEvent.NOBUTTON, InputEvent.BUTTON1_DOWN_MASK);
        assertThat(strip.currentDrag()).map(TabTransfer::document).contains(PROCESSOR);
        mouse(MouseEvent.MOUSE_RELEASED, end, y, 1, MouseEvent.BUTTON1, 0);
        assertThat(drops).containsExactly(new TabStrip.GroupDrop(PROCESSOR, new TabStrip.InStrip(1)));
        assertThat(strip.currentDrag()).isEmpty();
    }

    @Test
    void aDragOutOfEveryStripDropsOutside() {
        List<TabStrip.GroupDrop> drops = new ArrayList<>();
        strip.onGroupDropped(drops::add);
        Rectangle counter = bounds("counter");
        int y = counter.y + counter.height / 2;
        mouse(MouseEvent.MOUSE_PRESSED, counter.x + 10, y, 1, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
        mouse(MouseEvent.MOUSE_DRAGGED, counter.x + 10, y + 200, 0, MouseEvent.NOBUTTON,
                InputEvent.BUTTON1_DOWN_MASK);
        mouse(MouseEvent.MOUSE_RELEASED, counter.x + 10, y + 200, 1, MouseEvent.BUTTON1, 0);
        assertThat(drops).singleElement().satisfies(drop -> {
            assertThat(drop.document()).isEqualTo(COUNTER);
            assertThat(drop.target()).isInstanceOf(TabStrip.Outside.class);
        });
    }

    @Test
    void overflowShowsTheScrollButtonsWhenTabsDoNotFit() {
        assertThat(strip.isOverflowing()).isFalse();
        for (int index = 0; index < 12; index++) {
            model.add(new TabStripModel.Tab("extra" + index, "documento" + index, Optional.empty(),
                    "un circuito con nombre largo " + index, false));
        }
        strip.doLayout();
        assertThat(strip.isOverflowing()).isTrue();
        List<Integer> requested = new ArrayList<>();
        strip.onListRequested(() -> requested.add(1));
        Rectangle list = strip.listButtonBounds().orElseThrow();
        int x = list.x + list.width / 2;
        int y = list.y + list.height / 2;
        mouse(MouseEvent.MOUSE_PRESSED, x, y, 1, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
        mouse(MouseEvent.MOUSE_RELEASED, x, y, 1, MouseEvent.BUTTON1, 0);
        assertThat(requested).hasSize(1);
    }

    @Test
    void theActiveTabIsScrolledIntoView() {
        for (int index = 0; index < 12; index++) {
            model.add(new TabStripModel.Tab("extra" + index, "documento" + index, Optional.empty(),
                    "un circuito con nombre largo " + index, false));
        }
        strip.doLayout();
        model.activate("extra11");
        strip.doLayout();
        Rectangle last = bounds("extra11");
        assertThat(last.x + last.width).isLessThanOrEqualTo(strip.tabArea().x + strip.tabArea().width);
        assertThat(last.x).isGreaterThanOrEqualTo(strip.tabArea().x);
    }

    @Test
    void tooltipsNameTheTabAndItsCircuit() {
        Rectangle ram = bounds("ram");
        MouseEvent overRam = new MouseEvent(strip, MouseEvent.MOUSE_MOVED, 0, 0, ram.x + 10, ram.y + 10, 0, false);
        assertThat(strip.getToolTipText(overRam)).isEqualTo("Ram — componente de lrv32im");
        Rectangle lrv = bounds("lrv");
        MouseEvent overLrv = new MouseEvent(strip, MouseEvent.MOUSE_MOVED, 0, 0, lrv.x + 10, lrv.y + 10, 0, false);
        assertThat(strip.getToolTipText(overLrv)).isEqualTo("lrv32im · doble clic: plegar sus componentes");
    }

    // --- the «+» button ---

    private void clickAt(int x, int y, int clickCount) {
        mouse(MouseEvent.MOUSE_PRESSED, x, y, clickCount, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
        mouse(MouseEvent.MOUSE_RELEASED, x, y, clickCount, MouseEvent.BUTTON1, 0);
        mouse(MouseEvent.MOUSE_CLICKED, x, y, clickCount, MouseEvent.BUTTON1, 0);
    }

    private void overflow() {
        for (int index = 0; index < 12; index++) {
            model.add(new TabStripModel.Tab("extra" + index, "documento" + index, Optional.empty(),
                    "un circuito con nombre largo " + index, false));
        }
        strip.doLayout();
    }

    @Test
    void thePlusButtonSitsRightAfterTheLastTab() {
        Rectangle button = strip.newTabButtonBounds().orElseThrow();
        Rectangle last = bounds("counter");
        assertThat(button.x).isGreaterThanOrEqualTo(last.x + last.width);
        assertThat(button.x - (last.x + last.width)).isLessThan(20);
        assertThat(strip.isOverflowing()).isFalse();
    }

    @Test
    void whenTheTabsOverflowThePlusIsPinnedNextToTheListButton() {
        overflow();
        assertThat(strip.isOverflowing()).isTrue();
        Rectangle button = strip.newTabButtonBounds().orElseThrow();
        Rectangle list = strip.listButtonBounds().orElseThrow();
        assertThat(button.x + button.width).isEqualTo(list.x);
        assertThat(strip.tabArea().contains(button)).isFalse();
    }

    @Test
    void aClickOnThePlusAsksForANewTab() {
        List<Integer> requested = new ArrayList<>();
        strip.onNewTabRequested(() -> requested.add(1));
        clickAt(strip.newTabButtonBounds().orElseThrow().x + 4, 20, 1);
        assertThat(requested).hasSize(1);
        overflow();
        Rectangle pinned = strip.newTabButtonBounds().orElseThrow();
        clickAt(pinned.x + 4, 20, 1);
        assertThat(requested).hasSize(2);
    }

    @Test
    void aClickOnATabDoesNotAskForANewTab() {
        List<Integer> requested = new ArrayList<>();
        strip.onNewTabRequested(() -> requested.add(1));
        click(bounds("ram"), 1, MouseEvent.BUTTON1);
        click(bounds("ram"), 2, MouseEvent.BUTTON1);
        assertThat(requested).isEmpty();
    }

    @Test
    void aDoubleClickOnTheEmptyPartAsksForANewTabOnce() {
        List<Integer> requested = new ArrayList<>();
        strip.onNewTabRequested(() -> requested.add(1));
        clickAt(500, 20, 1);
        assertThat(requested).isEmpty();
        clickAt(500, 20, 2);
        assertThat(requested).hasSize(1);
    }

    @Test
    void thePlusTooltipFollowsTheCurrentShortcut() {
        Rectangle button = strip.newTabButtonBounds().orElseThrow();
        MouseEvent over = new MouseEvent(strip, MouseEvent.MOUSE_MOVED, 0, 0, button.x + 4, 20, 0, false);
        KeyStroke ctrlN = KeyStroke.getKeyStroke(KeyEvent.VK_N, InputEvent.CTRL_DOWN_MASK);
        KeyStroke ctrlT = KeyStroke.getKeyStroke(KeyEvent.VK_T, InputEvent.CTRL_DOWN_MASK);
        strip.setNewTabShortcut(() -> Optional.of(ctrlN));
        assertThat(strip.getToolTipText(over)).isEqualTo("Nueva pestaña vacía (" + KeyNames.describe(ctrlN) + ")");
        strip.setNewTabShortcut(() -> Optional.of(ctrlT));
        assertThat(strip.getToolTipText(over)).isEqualTo("Nueva pestaña vacía (" + KeyNames.describe(ctrlT) + ")");
        strip.setNewTabShortcut(Optional::empty);
        assertThat(strip.getToolTipText(over)).isEqualTo("Nueva pestaña vacía");
    }

    @Test
    void thePlusHasAnAccessibleNameAndAction() {
        List<Integer> requested = new ArrayList<>();
        strip.onNewTabRequested(() -> requested.add(1));
        javax.accessibility.Accessible child = strip.getAccessibleContext().getAccessibleChild(0);
        assertThat(child.getAccessibleContext().getAccessibleName()).isEqualTo("Nueva pestaña vacía");
        child.getAccessibleContext().getAccessibleAction().doAccessibleAction(0);
        assertThat(requested).hasSize(1);
    }

    @Test
    void thePlusPaintsWithoutError() {
        BufferedImage image = new BufferedImage(600, TabStrip.HEIGHT, BufferedImage.TYPE_INT_ARGB);
        strip.paint(image.getGraphics());
        overflow();
        strip.paint(image.getGraphics());
    }

    @Test
    void foldingWithAnimationShrinksTheComponentTabsThenHidesThem() {
        ManualFrameTicker ticker = new ManualFrameTicker();
        TabStrip animated = new TabStrip(model, () -> true, ticker, ticker::now);
        animated.setSize(600, TabStrip.HEIGHT);
        animated.doLayout();
        int full = animated.boundsOf("ram").orElseThrow().width;
        model.fold(PROCESSOR, true);
        ticker.advance(64);
        animated.doLayout();
        assertThat(animated.boundsOf("ram")).hasValueSatisfying(ram ->
                assertThat(ram.width).isPositive().isLessThan(full));
        ticker.finish();
        animated.doLayout();
        assertThat(animated.boundsOf("ram")).isEmpty();
        assertThat(ticker.isRunning()).isFalse();
    }

    @Test
    void turningAnimationsOffWhileFoldingHidesTheComponentTabsAtTheNextFrame() {
        ManualFrameTicker ticker = new ManualFrameTicker();
        AtomicBoolean animations = new AtomicBoolean(true);
        TabStrip animated = new TabStrip(model, animations::get, ticker, ticker::now);
        animated.setSize(600, TabStrip.HEIGHT);
        animated.doLayout();
        model.fold(PROCESSOR, true);
        ticker.advance(16);
        animated.doLayout();
        assertThat(animated.boundsOf("ram")).isPresent();

        animations.set(false);
        ticker.advance(16);
        animated.doLayout();

        assertThat(animated.boundsOf("ram")).isEmpty();
        assertThat(ticker.isRunning()).isFalse();
    }

    @Test
    void withoutAnimationFoldingIsInstant() {
        model.fold(PROCESSOR, true);
        strip.doLayout();
        assertThat(strip.boundsOf("ram")).isEmpty();
    }

    @Test
    void paintsWithoutFailingInBothFoldStates() {
        BufferedImage image = new BufferedImage(600, TabStrip.HEIGHT, BufferedImage.TYPE_INT_ARGB);
        strip.paint(image.createGraphics());
        model.fold(PROCESSOR, true);
        strip.doLayout();
        strip.paint(image.createGraphics());
    }

    private BufferedImage painted() {
        BufferedImage image = new BufferedImage(600, TabStrip.HEIGHT, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D graphics = image.createGraphics();
        try {
            strip.paint(graphics);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private static double distance(int first, int second) {
        java.awt.Color one = new java.awt.Color(first);
        java.awt.Color two = new java.awt.Color(second);
        return Math.abs(one.getRed() - two.getRed()) + Math.abs(one.getGreen() - two.getGreen())
                + Math.abs(one.getBlue() - two.getBlue());
    }

    @Test
    void theGroupBandIsFourPixelsThickAndEveryTabOfTheGroupIsTintedWithItsColour() {
        BufferedImage image = painted();
        Rectangle main = bounds("counter");
        int group = GroupColors.colorOf(COUNTER).getRGB() & 0xFFFFFF;
        int x = main.x + main.width / 2;

        for (int row = 1; row <= 4; row++) {
            assertThat(distance(image.getRGB(x, main.y + row) & 0xFFFFFF, group)).as("band row " + row)
                    .isLessThan(30);
        }
        // below the band, the tab body leans toward the group's colour (an inactive tab too), not the plain strip
        int body = image.getRGB(main.x + 4, main.y + main.height - 4) & 0xFFFFFF;
        int plain = java.awt.Color.WHITE.getRGB() & 0xFFFFFF;
        assertThat(distance(body, group)).isLessThan(distance(plain, group) - 40);
    }

    // --- the active tab stands out (card pestana-activa-visible) ---

    @Test
    void theActiveTabsTitleIsBold() {
        assertThat(strip.activeTitleFont().isBold()).isTrue();
        assertThat(strip.activeTitleFont().getSize2D())
                .isEqualTo(UIManager.getFont("Label.font").getSize2D());
    }

    @Test
    void activatingATabMovesNoTabAndKeepsEveryWidth() {
        model.activate("lrv");
        strip.doLayout();
        Map<String, Rectangle> before = new HashMap<>();
        model.visibleTabs().forEach(tab -> before.put(tab.id(), bounds(tab.id())));
        for (String activated : List.of("ram", "counter", "lrv")) {
            model.activate(activated);
            strip.doLayout();
            model.visibleTabs().forEach(tab -> assertThat(bounds(tab.id())).as(activated + " active: " + tab.id())
                    .isEqualTo(before.get(tab.id())));
        }
    }

    /** Colour distances (sum of the three channel differences) the active tab's test reads as «the same» or «other». */
    private static final double SAME_AS_THE_EDITOR = 8;
    private static final double A_VISIBLE_LINE = 20;
    private static final double THE_GROUPS_BAND = 30;
    private static final double NOT_THE_GROUPS_BAND = 60;

    @Test
    void theActiveTabStandsTallerAndJoinsTheEditorBelowWithoutALine() {
        model.activate("lrv"); // a circuit tab: its band is solid, not dashed
        strip.doLayout();
        BufferedImage image = painted();
        Rectangle active = bounds("lrv");
        Rectangle inactive = bounds("counter");
        int bottom = TabStrip.HEIGHT - 1;
        int editor = UIManager.getColor("Panel.background").getRGB() & 0xFFFFFF;
        int below = image.getRGB(active.x + active.width / 2, bottom) & 0xFFFFFF;
        assertThat(distance(below, editor)).as("under the active tab: the editor's background")
                .isLessThan(SAME_AS_THE_EDITOR);
        int line = image.getRGB(inactive.x + inactive.width / 2, bottom) & 0xFFFFFF;
        assertThat(distance(line, editor)).as("under an inactive tab: the strip's line")
                .isGreaterThan(A_VISIBLE_LINE);
        int group = GroupColors.colorOf(PROCESSOR).getRGB() & 0xFFFFFF;
        int aboveActive = image.getRGB(active.x + active.width / 2, active.y - 1) & 0xFFFFFF;
        int aboveInactive = image.getRGB(inactive.x + inactive.width / 2, inactive.y - 1) & 0xFFFFFF;
        assertThat(distance(aboveActive, group)).as("the active tab's band rises above the others")
                .isLessThan(THE_GROUPS_BAND);
        assertThat(distance(aboveInactive, GroupColors.colorOf(COUNTER).getRGB() & 0xFFFFFF))
                .as("an inactive tab keeps its height").isGreaterThan(NOT_THE_GROUPS_BAND);
    }

    // --- the AI's mark (fix round D, item 5n) ---

    private static final TabMark WORKING = new TabMark(TabMark.Phase.WORKING, Optional.of("Probar los enlaces"));
    private static final TabMark FINISHED = new TabMark(TabMark.Phase.FINISHED, Optional.of("Probar los enlaces"));

    /** The marks the strip reads, by tab id, changed by the tests. */
    private final Map<String, TabMark> marks = new HashMap<>();

    private void markTabs(TabStrip marked) {
        marked.setMarks(tab -> Optional.ofNullable(marks.get(tab.id())));
    }

    @Test
    void theMarkShowsOnTheTabOfThePlaceOnlyNotOnTheWholeGroup() {
        markTabs(strip);
        marks.put("ram", WORKING);
        strip.marksChanged();

        assertThat(strip.shownMarkOf("ram")).contains(WORKING);
        assertThat(strip.shownMarkOf("lrv")).isEmpty();
        assertThat(strip.shownMarkOf("counter")).isEmpty();
    }

    @Test
    void inAFoldedGroupTheMarkMovesUpToTheCircuitTab() {
        markTabs(strip);
        marks.put("ram", WORKING);
        marks.put("lrv", FINISHED);
        model.fold(PROCESSOR, true);
        strip.doLayout();

        assertThat(strip.shownMarkOf("lrv")).as("the working mark beats the circuit's own grey one")
                .contains(WORKING);
        model.fold(PROCESSOR, false);
        strip.doLayout();
        assertThat(strip.shownMarkOf("lrv")).contains(FINISHED);
    }

    @Test
    void aWorkingRobotBobsGentlyWhileTheAnimationIsOnAndStopsWhenTheWorkEnds() {
        ManualFrameTicker ticker = new ManualFrameTicker();
        TabStrip animated = new TabStrip(model, () -> true, ticker, ticker::now);
        animated.setSize(600, TabStrip.HEIGHT);
        markTabs(animated);
        marks.put("ram", WORKING);
        animated.marksChanged();
        assertThat(ticker.isRunning()).isTrue();

        double highest = 0;
        double lowest = Double.MAX_VALUE;
        for (int frame = 0; frame < 100; frame++) {
            ticker.advance(16);
            highest = Math.max(highest, animated.markLift("ram"));
            lowest = Math.min(lowest, animated.markLift("ram"));
        }
        assertThat(highest).as("it rises about 1.5 px").isBetween(1.4, 1.5);
        assertThat(lowest).isBetween(0.0, 0.1);
        assertThat(animated.markLift("lrv")).isZero();

        marks.put("ram", FINISHED);
        animated.marksChanged();
        ticker.advance(16);
        assertThat(ticker.isRunning()).as("a grey robot does not move").isFalse();
        assertThat(animated.markLift("ram")).isZero();
    }

    @Test
    void withTheAnimationOffTheRobotStaysStill() {
        ManualFrameTicker ticker = new ManualFrameTicker();
        TabStrip still = new TabStrip(model, () -> false, ticker, ticker::now);
        still.setSize(600, TabStrip.HEIGHT);
        markTabs(still);
        marks.put("ram", WORKING);
        still.marksChanged();

        assertThat(ticker.isRunning()).isFalse();
        ticker.advance(700);
        assertThat(still.markLift("ram")).isZero();
    }

    @Test
    void turningAnimationsBackOnRestartsTheRobotsBob() {
        ManualFrameTicker ticker = new ManualFrameTicker();
        AtomicBoolean animations = new AtomicBoolean(true);
        TabStrip strip = new TabStrip(model, animations::get, ticker, ticker::now);
        strip.setSize(600, TabStrip.HEIGHT);
        markTabs(strip);
        marks.put("ram", WORKING);
        strip.marksChanged();
        animations.set(false);
        strip.animationsChanged();
        ticker.advance(16);
        assertThat(ticker.isRunning()).as("«No»: the robot stops").isFalse();

        animations.set(true);
        strip.animationsChanged();

        assertThat(ticker.isRunning()).as("«Sí» again: it bobs without waiting for the AI's marks to change").isTrue();
    }

    @Test
    void theTooltipOfAMarkedTabSaysTheAiIsWorkingThereWithItsTask() {
        markTabs(strip);
        marks.put("ram", WORKING);
        strip.marksChanged();
        Rectangle ram = bounds("ram");
        MouseEvent overRam = new MouseEvent(strip, MouseEvent.MOUSE_MOVED, 0, 0, ram.x + 10, ram.y + 10, 0, false);

        assertThat(strip.getToolTipText(overRam)).isEqualTo("La IA está trabajando aquí: «Probar los enlaces»");
    }

    @Test
    void theRobotTakesThePlaceOfTheTabIconWithoutMovingTheTabs() {
        Rectangle before = bounds("counter");
        markTabs(strip);
        marks.put("ram", WORKING);
        marks.put("counter", FINISHED);
        strip.marksChanged();
        strip.doLayout();

        assertThat(bounds("counter")).isEqualTo(before);
        BufferedImage image = new BufferedImage(600, TabStrip.HEIGHT, BufferedImage.TYPE_INT_ARGB);
        strip.paint(image.createGraphics());
    }
}
