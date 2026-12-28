package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.ui.actions.TextPrompt;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.shortcuts.KeyBindings;
import cl.almejo.vsim.ui.stepping.StepExtension;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static cl.almejo.vsim.ui.UiTestSupport.onEventThread;
import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static cl.almejo.vsim.ui.UiTestSupport.waitUntil;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Dragging the line of now in the panel of an editor view, with real mouse events and the real simulation: a clock of
 * 100 units and a switch, 2 000 units recorded with the history on, 800 px that show them all. Each test runs on the
 * event thread, so the panel's own timer never comes in between; {@link #settle()} does what it would.
 */
class WaveformDragTest {

    private static final TextPrompt NO_ANSWER = (parent, title, message, initialText) -> Optional.empty();
    private static final HistoryLimits LIMITS = HistoryLimits.of(64L * 1024 * 1024);
    private static final int WIDTH = 800;
    private static final long END = 2_000;
    private static final String HISTORY_OFF = "Activa Simulación ▸ Guardar historia para volver atrás";

    private final ManualFrameTicker ticker = new ManualFrameTicker();
    private final AppPreferences preferences = AppPreferences.inMemory();
    private OpenDocument openDocument;
    private EditorView view;
    private WaveformPanel panel;
    private Component toggle;

    @BeforeEach
    void create() {
        onEventThread(() -> {
            openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
            toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of());
            Component clock = place(openDocument, StandardComponentTypes.CLOCK, 0, 6,
                    Map.of("time-up", 50, "time-down", 50));
            openDocument.pause();
            view = new EditorView(openDocument, new EditorServices(PainterRegistry.standard(),
                    new Appearance(ColorScheme.LIGHT), preferences, new ComponentLibrary(),
                    List.of(new WaveformsExtension(NO_ANSWER, (parent, message) -> { }), new StepExtension())),
                    NO_WINDOW);
            panel = WaveformFeatures.of(view).orElseThrow().panel();
            panel.useDragTicker(ticker, ticker::now);
            new ProbeActions(openDocument).addSelection(List.of(toggle.id(), clock.id()));
            panel.overrideShowing(() -> true);
            openDocument.restart();
            openDocument.setHistory(true, LIMITS);
            openDocument.step(END);
            panel.plot().setSize(WIDTH, 200);
            panel.ruler().setSize(WIDTH, TimeRuler.rulerHeight());
            settle();
        });
        onEventThread(() -> {
            panel.axis().setWidth(WIDTH);
            panel.axis().fit(0, END);
            panel.axis().setFollowing(true);
            panel.display(openDocument.latestWaveforms());
        });
    }

    @AfterEach
    void close() {
        onEventThread(() -> {
            view.dispose();
            openDocument.close();
        });
    }

    /** The simulation serves what was asked for, publishes its waveforms, and the panel's timer shows them. */
    private void settle() {
        awaitSimulation(openDocument);
        waitUntil(() -> openDocument.latestSnapshot().running()
                || openDocument.latestWaveforms().time() == openDocument.latestSnapshot().time());
        panel.timerTick();
        panel.timerTick();
    }

    private static void mouse(JComponent component, int id, double x, int y, int modifiers, int button) {
        component.dispatchEvent(new MouseEvent(component, id, 0, modifiers, (int) Math.round(x), y, 1, false, button));
    }

    private static void press(JComponent component, double x) {
        mouse(component, MouseEvent.MOUSE_PRESSED, x, 10, InputEvent.BUTTON1_DOWN_MASK, MouseEvent.BUTTON1);
    }

    private static void drag(JComponent component, double x) {
        mouse(component, MouseEvent.MOUSE_DRAGGED, x, 10, InputEvent.BUTTON1_DOWN_MASK, MouseEvent.NOBUTTON);
    }

    private static void release(JComponent component, double x) {
        mouse(component, MouseEvent.MOUSE_RELEASED, x, 10, 0, MouseEvent.BUTTON1);
    }

    private static void hover(JComponent component, double x) {
        mouse(component, MouseEvent.MOUSE_MOVED, x, 10, 0, MouseEvent.NOBUTTON);
    }

    private double nowX() {
        return WaveformPainter.nowMiddle(panel.axis(), panel.marks().now(), WIDTH);
    }

    /** Drags the line of now to {@code time} in the plot and lets go there. */
    private void dragTo(long time) {
        press(panel.plot(), nowX());
        drag(panel.plot(), panel.axis().xOf(time));
        release(panel.plot(), panel.axis().xOf(time));
        settle();
    }

    private void pressEscape() {
        Object name = panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0));
        javax.swing.Action escape = panel.getActionMap().get(name);
        if (escape.isEnabled()) {
            escape.actionPerformed(new java.awt.event.ActionEvent(panel, 0, ""));
        }
    }

    private void assertNothingLeftRunning() {
        assertThat(ticker.isRunning()).isFalse();
        assertThat(panel.marks().dragging()).isFalse();
    }

    @Test
    void atTheRightEdgeTheFocusRingLeavesTheLineOfNowInSightDownToTheBottom() {
        onEventThread(() -> {
            Object originalFocusColor = UIManager.get("Component.focusColor");
            UIManager.put("Component.focusColor", Color.BLUE);
            try {
                for (FocusListener listener : panel.plot().getFocusListeners()) {
                    listener.focusGained(new FocusEvent(panel.plot(), FocusEvent.FOCUS_GAINED));
                }
                int height = panel.plot().getHeight();
                BufferedImage image = new BufferedImage(WIDTH, height, BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = image.createGraphics();
                panel.plot().paint(graphics);
                graphics.dispose();

                int middle = (int) nowX();
                assertThat(middle).as("at the right edge").isGreaterThan(WIDTH - 10);
                for (int y : List.of(10, height / 2, height - 10)) {
                    assertThat(new Color(image.getRGB(middle, y))).isEqualTo(panel.scheme().waveNow());
                    assertThat(new Color(image.getRGB(WIDTH - 1, y))).as("the ring").isEqualTo(Color.BLUE);
                }
            } finally {
                UIManager.put("Component.focusColor", originalFocusColor);
            }
        });
    }

    @Test
    void theLineIsTakenUnderTheRowsToo() {
        onEventThread(() -> {
            int underTheRows = panel.channelIds().size() * WaveformPainter.rowHeight() + 20;
            assertThat(underTheRows).isLessThan(panel.plot().getHeight());
            double target = panel.axis().xOf(1_000);
            mouse(panel.plot(), MouseEvent.MOUSE_PRESSED, nowX(), underTheRows, InputEvent.BUTTON1_DOWN_MASK,
                    MouseEvent.BUTTON1);
            mouse(panel.plot(), MouseEvent.MOUSE_DRAGGED, target, underTheRows, InputEvent.BUTTON1_DOWN_MASK,
                    MouseEvent.NOBUTTON);
            mouse(panel.plot(), MouseEvent.MOUSE_RELEASED, target, underTheRows, 0, MouseEvent.BUTTON1);
            settle();

            assertThat(openDocument.latestSnapshot().time()).isEqualTo(1_000);
            assertNothingLeftRunning();
        });
    }

    @Test
    void aClickOnTheLineWaitsForTheReleaseThenPutsTheCursorAndChoosesTheRowWithoutPausing() {
        onEventThread(() -> {
            openDocument.resume();
            settle();
            double x = nowX();
            press(panel.plot(), x);
            assertThat(panel.axis().cursor()).as("not yet").isEmpty();
            drag(panel.plot(), x - 3);
            release(panel.plot(), x - 3);

            assertThat(panel.axis().cursor()).isPresent();
            assertThat(panel.selectedProbe()).contains(panel.channelIds().get(0));
            assertThat(awaitSimulation(openDocument).running()).as("a click never pauses").isTrue();
        });
    }

    @Test
    void elsewhereAPressPutsTheCursorAtOnce() {
        onEventThread(() -> {
            press(panel.plot(), 300);
            assertThat(panel.axis().cursor()).isPresent();
            drag(panel.plot(), 200);
            release(panel.plot(), 200);
            assertThat(awaitSimulation(openDocument).time()).isEqualTo(END);
        });
    }

    @Test
    void fourPixelsPauseARunAndItStaysPausedAfterLettingGo() {
        onEventThread(() -> {
            openDocument.resume();
            settle();
            double x = nowX();
            press(panel.plot(), x);
            drag(panel.plot(), x - 4);
            release(panel.plot(), x - 4);

            assertThat(awaitSimulation(openDocument).running()).isFalse();
        });
    }

    @Test
    void theLineIsAtTheMouseBeforeTheSimulationAnswersAndStaysThereUntilItDoes() {
        onEventThread(() -> {
            long shown = panel.displayed().time();
            press(panel.plot(), nowX());
            drag(panel.plot(), panel.axis().xOf(730));

            assertThat(panel.marks().now()).isEqualTo(730);
            assertThat(panel.marks().dragging()).isTrue();
            assertThat(panel.displayed().time()).as("the rest waits").isEqualTo(shown);
            release(panel.plot(), panel.axis().xOf(730));
            assertThat(panel.marks().now()).as("no jump back on letting go").isEqualTo(730);
            settle();

            assertThat(openDocument.latestSnapshot().time()).as("that exact time, between two events").isEqualTo(730);
            assertThat(panel.displayed().time()).isEqualTo(730);
            assertThat(panel.marks().now()).isEqualTo(730);
            assertThat(panel.displayed().headTime()).as("the later part is kept").isEqualTo(END);
            assertThat(openDocument.latestStep()).as("no step is published").isEmpty();
            assertNothingLeftRunning();
        });
    }

    @Test
    void theHandleInTheRulerDragsItTooAndTheRestOfTheRulerPansTheView() {
        onEventThread(() -> {
            press(panel.ruler(), nowX() - 15);
            drag(panel.ruler(), panel.axis().xOf(1_000));
            release(panel.ruler(), panel.axis().xOf(1_000));
            settle();
            assertThat(openDocument.latestSnapshot().time()).isEqualTo(1_000);

            double start = panel.axis().startTime();
            press(panel.ruler(), 100);
            drag(panel.ruler(), 140);
            release(panel.ruler(), 140);
            assertThat(panel.axis().startTime()).isCloseTo(start - 100, within(1e-6));
            assertThat(awaitSimulation(openDocument).time()).isEqualTo(1_000);
        });
    }

    @Test
    void pastTheLimitsItStopsAndSaysItWithTheUsersKey() {
        onEventThread(() -> {
            press(panel.plot(), nowX());
            drag(panel.plot(), -40);
            ticker.advance(1_000); // the view goes on by itself until a little before the oldest instant
            settle();
            assertThat(openDocument.latestSnapshot().time())
                    .isEqualTo(openDocument.latestHistory().oldest().orElseThrow().time());
            assertThat(view.statusBar().text()).contains("Es el paso más antiguo guardado");

            new KeyBindings(preferences).assign("simulation.advance", KeyStroke.getKeyStroke(KeyEvent.VK_F12, 0));
            panel.axis().fit(0, 2 * END); // the newest instant in the middle of the plot
            drag(panel.plot(), 500);
            assertThat(view.statusBar().text()).contains("Hasta aquí se ha simulado. Avanza con F12 o ▶");
            new KeyBindings(preferences).clear("simulation.advance");
            drag(panel.plot(), 300);
            drag(panel.plot(), 500);
            assertThat(view.statusBar().text()).contains("Hasta aquí se ha simulado. Avanza con ▶");
            settle();
            assertThat(openDocument.latestSnapshot().time()).isEqualTo(END);
            release(panel.plot(), 500);
        });
    }

    @Test
    void withTheHistoryOffItOnlySaysHowToTurnItOnAndTheSimulationGoesOn() {
        onEventThread(() -> {
            openDocument.setHistory(false, LIMITS);
            openDocument.resume();
            settle();
            press(panel.plot(), nowX());
            drag(panel.plot(), 300);
            release(panel.plot(), 300);

            assertThat(view.statusBar().text()).contains(HISTORY_OFF);
            assertThat(awaitSimulation(openDocument).running()).isTrue();
            assertThat(panel.axis().cursor()).as("a refused drag is not a click").isEmpty();
            assertNothingLeftRunning();
        });
    }

    @Test
    void withSeguirOnTheViewStaysAfterADragAndFollowsAgainWithAnyOtherMove() {
        List<Runnable> otherMoves = List.of(() -> openDocument.step(5_000),
                () -> openDocument.rewind(RewindKind.EVENT), openDocument::resume, this::playBackwardSlowly);
        for (Runnable move : otherMoves) {
            onEventThread(() -> {
                openDocument.pause();
                settle();
                panel.followButton().doClick(0);
                panel.followButton().doClick(0); // off and on: it follows from here
                assertThat(panel.axis().isFollowing()).isTrue();
                double start = panel.axis().startTime();
                dragTo(openDocument.latestSnapshot().time() == 700 ? 900 : 700);
                settle();
                assertThat(panel.axis().startTime()).as("it does not move on letting go").isEqualTo(start);
                assertThat(panel.followButton().isSelected()).isTrue();

                move.run();
                settle();

                waitUntil(() -> followsFrom(start));
            });
        }
    }

    /** Whether the view left {@code start} once the panel shows the next waveforms. */
    private boolean followsFrom(double start) {
        panel.timerTick();
        return panel.axis().startTime() != start;
    }

    private void playBackwardSlowly() {
        openDocument.setSpeed(0.1);
        openDocument.playBackward();
    }

    @Test
    void afterADragTheLineWalksToItsPlaceWhenTheSimulationGoesOnAndThenTheViewFollows() {
        onEventThread(() -> {
            dragTo(660); // a third of the plot
            double start = panel.axis().startTime();
            openDocument.step(300);
            settle();
            assertThat(panel.marks().now()).isEqualTo(960);
            assertThat(panel.axis().startTime()).as("only the line moves").isCloseTo(start, within(1e-6));

            openDocument.step(5_000);
            settle();
            assertThat(nowX()).as("at its place, the right edge").isGreaterThan(WIDTH - 10);
        });
    }

    @Test
    void aStepThatInterruptsADragAlsoMakesTheLineWalk() {
        onEventThread(() -> {
            double start = panel.axis().startTime();
            press(panel.plot(), nowX());
            drag(panel.plot(), panel.axis().xOf(660));
            settle();
            openDocument.step(300);
            settle();
            ticker.advance(32);

            assertNothingLeftRunning();
            assertThat(panel.marks().now()).isEqualTo(960);
            assertThat(panel.axis().startTime()).as("only the line moves").isCloseTo(start, within(1e-6));
        });
    }

    @Test
    void afterADragGoingBackLeavesTheLineWhereItWasLetGo() {
        onEventThread(() -> {
            dragTo(660);
            double place = nowX();
            openDocument.rewind(RewindKind.EVENT);
            settle();

            assertThat(panel.marks().now()).isLessThan(660);
            assertThat(nowX()).isCloseTo(place, within(1.0));
        });
    }

    @Test
    void pressingSeguirFollowsAgainAndOffItStaysOff() {
        onEventThread(() -> {
            dragTo(700);
            double start = panel.axis().startTime();
            panel.followButton().doClick(0);
            panel.followButton().doClick(0);
            assertThat(panel.axis().startTime()).isNotEqualTo(start);

            panel.followButton().doClick(0);
            dragTo(900);
            openDocument.advanceToNextEvent();
            settle();
            assertThat(panel.axis().isFollowing()).isFalse();
        });
    }

    @Test
    void theCursorStaysWhereItIsUnlessItWasExactlyAtNow() {
        onEventThread(() -> {
            panel.placeCursorAtTime(400);
            dragTo(1_000);
            assertThat(panel.axis().cursor()).hasValue(400);

            panel.placeCursorAtTime(1_000); // as a step leaves it
            dragTo(600);
            assertThat(panel.axis().cursor()).hasValue(600);
        });
    }

    @Test
    void escapeTakesItBackPausedKeepingTheChosenRowsAndTheNextOneClearsThem() {
        onEventThread(() -> {
            panel.selectProbe(panel.channelIds().get(1));
            dragTo(1_500);
            press(panel.plot(), nowX());
            drag(panel.plot(), 200);
            settle();
            pressEscape();
            drag(panel.plot(), 100);
            release(panel.plot(), 100);
            settle();

            assertThat(openDocument.latestSnapshot().time()).isEqualTo(1_500);
            assertThat(openDocument.latestSnapshot().running()).isFalse();
            assertThat(panel.selectedProbe()).contains(panel.channelIds().get(1));
            assertNothingLeftRunning();
            pressEscape();
            assertThat(panel.selectedProbe()).isEmpty();
        });
    }

    @Test
    void aPlaybackGoingOnStopsAndTheDragGoesOnFromThere() {
        onEventThread(() -> {
            playBackwardSlowly();
            settle();
            press(panel.plot(), nowX());
            drag(panel.plot(), panel.axis().xOf(500));
            settle();
            ticker.advance(32);
            assertThat(panel.marks().dragging()).as("its own pause does not end it").isTrue();
            release(panel.plot(), panel.axis().xOf(500));
            settle();

            assertThat(openDocument.playingBackward()).isFalse();
            assertThat(openDocument.latestSnapshot().time()).isEqualTo(500);
        });
    }

    @Test
    void theHistoryOffAnEditOrTheTabClosedEndTheDragWithNothingLeftRunning() {
        List<Runnable> ends = List.of(() -> openDocument.setHistory(false, LIMITS),
                () -> place(openDocument, StandardComponentTypes.SWITCH, 0, 12, Map.of()),
                openDocument::resume, () -> view.dispose());
        for (Runnable end : ends) {
            onEventThread(() -> {
                openDocument.setHistory(true, LIMITS);
                openDocument.pause();
                openDocument.step(500);
                settle();
                long before = openDocument.latestSnapshot().time();
                press(panel.plot(), nowX());
                drag(panel.plot(), nowX() - 60);
                settle();
                ticker.advance(32);
                assertThat(panel.marks().dragging()).isTrue();

                end.run();
                awaitSimulation(openDocument);
                ticker.advance(32);

                assertNothingLeftRunning();
                drag(panel.plot(), 100);
                release(panel.plot(), 100);
                assertThat(awaitSimulation(openDocument).time()).isGreaterThan(before - 400);
            });
        }
    }

    @Test
    void aReleaseThatNeverCameEndsItAtTheNextMoveOfTheMouse() {
        onEventThread(() -> {
            press(panel.plot(), nowX());
            drag(panel.plot(), panel.axis().xOf(900));
            hover(panel.plot(), 100);
            settle();

            assertNothingLeftRunning();
            assertThat(openDocument.latestSnapshot().time()).isEqualTo(900);
        });
    }

    @Test
    void thePointerOverTheHandleOrTheLineShowsWhatItDoes() {
        onEventThread(() -> {
            hover(panel.plot(), nowX() - 5);
            assertThat(panel.marks().lit()).isTrue();
            assertThat(panel.plot().getCursor().getType()).isEqualTo(Cursor.E_RESIZE_CURSOR);
            assertThat(toolTip(panel.plot(), nowX() - 5)).isEqualTo("Arrastra para volver a un instante");
            assertThat(toolTip(panel.ruler(), nowX() - 15)).isEqualTo("Arrastra para volver a un instante");

            hover(panel.plot(), nowX() - 30);
            assertThat(panel.marks().lit()).isFalse();
            assertThat(panel.plot().getCursor().getType()).isEqualTo(Cursor.CROSSHAIR_CURSOR);
            assertThat(toolTip(panel.plot(), nowX() - 30)).startsWith("t = ");

            openDocument.setHistory(false, LIMITS);
            settle();
            hover(panel.ruler(), nowX());
            assertThat(toolTip(panel.ruler(), nowX())).isEqualTo(HISTORY_OFF);
            assertThat(panel.ruler().getCursor().getType()).isNotEqualTo(Cursor.E_RESIZE_CURSOR)
                    .isNotEqualTo(Cursor.MOVE_CURSOR);
        });
    }

    private static String toolTip(JComponent component, double x) {
        return component.getToolTipText(new MouseEvent(component, MouseEvent.MOUSE_MOVED, 0, 0, (int) x, 10, 0, false));
    }

    @Test
    void theWheelDoesNothingDuringADragAndWorksAfterIt() {
        onEventThread(() -> {
            press(panel.plot(), nowX());
            drag(panel.plot(), 400);
            double start = panel.axis().startTime();
            double scale = panel.axis().scale();
            wheel(0);
            wheel(InputEvent.CTRL_DOWN_MASK);
            assertThat(panel.axis().startTime()).isEqualTo(start);
            assertThat(panel.axis().scale()).isEqualTo(scale);
            release(panel.plot(), 400);
            settle();

            wheel(InputEvent.CTRL_DOWN_MASK);
            assertThat(panel.axis().scale()).isNotEqualTo(scale);
        });
    }

    private void wheel(int modifiers) {
        panel.plot().dispatchEvent(new MouseWheelEvent(panel.plot(), MouseEvent.MOUSE_WHEEL, 0, modifiers, 200, 10, 0,
                false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, 1));
    }

    @Test
    void theRightButtonOnTheLineNeitherGrabsItNorMovesTheCursor() {
        onEventThread(() -> {
            mouse(panel.plot(), MouseEvent.MOUSE_PRESSED, nowX(), 10, InputEvent.BUTTON3_DOWN_MASK, MouseEvent.BUTTON3);
            mouse(panel.plot(), MouseEvent.MOUSE_DRAGGED, 300, 10, InputEvent.BUTTON3_DOWN_MASK, MouseEvent.NOBUTTON);
            assertThat(panel.marks().dragging()).isFalse();
            assertThat(panel.axis().cursor()).isEmpty();
            assertThat(awaitSimulation(openDocument).time()).isEqualTo(END);
        });
    }

    private static void popupPress(JComponent component, double x, boolean left) {
        component.dispatchEvent(new MouseEvent(component, MouseEvent.MOUSE_PRESSED, 0,
                left ? InputEvent.BUTTON1_DOWN_MASK : InputEvent.BUTTON3_DOWN_MASK, (int) Math.round(x), 10, 1, true,
                left ? MouseEvent.BUTTON1 : MouseEvent.BUTTON3));
    }

    private javax.swing.JMenuItem jumpItem(double x) {
        return (javax.swing.JMenuItem) panel.plotMenu((int) Math.round(x)).getComponent(0);
    }

    @Test
    void theMenuTakesThePausedSimulationToTheInstantUnderTheMouseAndLeavesTheCursorAndTheRows() {
        onEventThread(() -> {
            panel.selectRow(panel.channelIds().get(1));
            panel.axis().setCursor(END);
            openDocument.resume();
            settle();
            double start = panel.axis().startTime(); // the view follows what ran since the resume
            long x = Math.round(panel.axis().xOf(730));
            long instant = Math.round(panel.axis().timeAt(x)); // a pixel is 2.5 units: 731, say, once the view moved
            assertThat(instant).isCloseTo(730L, within(3L));
            javax.swing.JMenuItem item = jumpItem(x);
            assertThat(item.isEnabled()).isTrue();
            assertThat(item.getText()).contains(Long.toString(instant));
            item.doClick();
            settle();

            assertThat(openDocument.latestSnapshot().time()).isEqualTo(instant);
            assertThat(awaitSimulation(openDocument).running()).isFalse();
            assertThat(panel.marks().now()).isEqualTo(instant);
            assertThat(panel.axis().cursor()).as("not even when it was at now").hasValue(END);
            assertThat(panel.selectedIds()).containsExactly(panel.channelIds().get(1));
            assertThat(panel.axis().isFollowing()).as("the view stays while Seguir waits").isTrue();
            assertThat(panel.axis().startTime()).isCloseTo(start, within(1e-6));
            assertNothingLeftRunning();
        });
    }

    @Test
    void theInstantIsRoundedAndSnapsToAnEdgeWithinFourPixels() {
        onEventThread(() -> {
            // the clock edges are at multiples of 50; 800 px for 2 000 units: 0.4 px per unit, so 4 px = 10 units
            assertThat(jumpItem(panel.axis().xOf(1_000) + 3).getText()).contains("1 000");
            assertThat(jumpItem(panel.axis().xOf(775.4)).getText()).contains("775");
        });
    }

    @Test
    void theMenuIsDisabledWithItsReasonBeforeTheOldestAfterTheNewestAndWithTheHistoryOff() {
        onEventThread(() -> {
            panel.axis().fit(-1_000, 4_000);
            javax.swing.JMenuItem before = jumpItem(panel.axis().xOf(-500));
            assertThat(before.isEnabled()).isFalse();
            assertThat(before.getToolTipText()).isEqualTo(Messages.text("waveform.now.goHere.before"));
            javax.swing.JMenuItem after = jumpItem(panel.axis().xOf(3_000));
            assertThat(after.isEnabled()).isFalse();
            assertThat(after.getToolTipText()).isEqualTo(Messages.text("waveform.now.goHere.after"));
            assertThat(jumpItem(panel.axis().xOf(1_000)).isEnabled()).isTrue();

            openDocument.setHistory(false, LIMITS);
            settle();
            javax.swing.JMenuItem off = jumpItem(panel.axis().xOf(1_000));
            assertThat(off.isEnabled()).isFalse();
            assertThat(off.getToolTipText()).isEqualTo(HISTORY_OFF);
        });
    }

    @Test
    void thePopupOpensOnThePlatformsTriggerWithoutPlacingTheCursorOrChoosingRows() {
        onEventThread(() -> {
            List<javax.swing.JPopupMenu> shown = new java.util.ArrayList<>();
            panel.plot().showMenusWith((menu, x, y) -> shown.add(menu));
            popupPress(panel.plot(), 300, false);
            assertThat(shown).hasSize(1);
            assertThat(panel.axis().cursor()).isEmpty();
            assertThat(panel.selectedIds()).isEmpty();

            mouse(panel.plot(), MouseEvent.MOUSE_RELEASED, 300, 10, 0, MouseEvent.BUTTON3);
            assertThat(shown).as("a plain release is no trigger").hasSize(1);
            panel.plot().dispatchEvent(new MouseEvent(panel.plot(), MouseEvent.MOUSE_RELEASED, 0, 0, 300, 10, 1, true,
                    MouseEvent.BUTTON3));
            assertThat(shown).as("on a platform whose trigger is the release").hasSize(2);
        });
    }

    @Test
    void noPopupOpensDuringADrag() {
        onEventThread(() -> {
            List<javax.swing.JPopupMenu> shown = new java.util.ArrayList<>();
            panel.plot().showMenusWith((menu, x, y) -> shown.add(menu));
            press(panel.plot(), nowX());
            drag(panel.plot(), nowX() - 30);
            popupPress(panel.plot(), 300, false);
            assertThat(shown).isEmpty();
            release(panel.plot(), nowX() - 30);
            settle();
        });
    }

    /**
     * Keeps the simulation thread busy until the returned latch opens, so all that is asked meanwhile waits together
     * and is served at once.
     */
    private CountDownLatch holdSimulation() {
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch opened = new CountDownLatch(1);
        waitUntil(() -> {
            openDocument.simulationPublished().thenRun(() -> holdOffTheEventThread(held, opened));
            return awaitLatch(held, 20);
        });
        return opened;
    }

    private static void holdOffTheEventThread(CountDownLatch held, CountDownLatch opened) {
        if (!SwingUtilities.isEventDispatchThread()) { // a future already complete runs this on the thread that asks
            held.countDown();
            awaitLatch(opened, 5_000);
        }
    }

    private static boolean awaitLatch(CountDownLatch latch, long milliseconds) {
        try {
            return latch.await(milliseconds, TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }

    private static void dragWithTheRightButton(JComponent component, double x) {
        mouse(component, MouseEvent.MOUSE_DRAGGED, x, 10, InputEvent.BUTTON3_DOWN_MASK, MouseEvent.NOBUTTON);
    }

    @Test
    void theRightButtonPansTheRulerFromWhereItWasPressed() {
        onEventThread(() -> {
            double start = panel.axis().startTime();
            popupPress(panel.ruler(), 300, false);
            dragWithTheRightButton(panel.ruler(), 310);

            assertThat(panel.axis().startTime()).as("10 px, not a leap").isCloseTo(start - 25, within(1e-6));
        });
    }

    @Test
    void aSecondButtonLeftDownAfterADragOfNowMovesNothing() {
        onEventThread(() -> {
            press(panel.ruler(), nowX());
            drag(panel.ruler(), 500);
            mouse(panel.ruler(), MouseEvent.MOUSE_PRESSED, 500, 10,
                    InputEvent.BUTTON1_DOWN_MASK | InputEvent.BUTTON3_DOWN_MASK, MouseEvent.BUTTON3);
            mouse(panel.ruler(), MouseEvent.MOUSE_RELEASED, 500, 10, InputEvent.BUTTON3_DOWN_MASK, MouseEvent.BUTTON1);
            double start = panel.axis().startTime();
            dragWithTheRightButton(panel.ruler(), 400);

            assertThat(panel.axis().startTime()).isEqualTo(start);
        });
    }

    @Test
    void losingTheFocusInTheMiddleOfADragOfTheHandleLeavesTheViewStillUntilTheNextPress() {
        onEventThread(() -> {
            press(panel.ruler(), nowX());
            drag(panel.ruler(), 500);
            panel.mouseMayBeLost();
            assertNothingLeftRunning();
            assertThat(panel.nowDrag().isPressed()).as("the button is still down").isTrue();
            double start = panel.axis().startTime();
            drag(panel.ruler(), 400);
            assertThat(panel.axis().startTime()).isEqualTo(start);

            press(panel.ruler(), 100); // the release never came here
            drag(panel.ruler(), 120);
            assertThat(panel.axis().startTime()).as("it pans as ever").isCloseTo(start - 50, within(1e-6));
        });
    }

    @Test
    void aStepServedTogetherWithTheLastInstantOfTheDragIsNotTakenForIt() {
        List<Runnable> steps = List.of(openDocument::advanceToNextEvent, () -> openDocument.rewind(RewindKind.EVENT));
        for (Runnable step : steps) {
            onEventThread(() -> {
                panel.followButton().doClick(0);
                panel.followButton().doClick(0);
                double start = panel.axis().startTime();
                long target = openDocument.latestSnapshot().time() == 730 ? 930 : 730;
                CountDownLatch opened = holdSimulation();
                press(panel.plot(), nowX());
                drag(panel.plot(), panel.axis().xOf(target));
                release(panel.plot(), panel.axis().xOf(target));
                step.run();
                opened.countDown();
                settle();
                settle();

                assertThat(openDocument.latestSnapshot().time()).isNotEqualTo(target);
                assertThat(panel.marks().now()).isEqualTo(openDocument.latestSnapshot().time());
                assertThat(panel.axis().startTime()).as("Seguir follows again").isNotEqualTo(start);
            });
        }
    }

    @Test
    void aTravelLimitedByAHistoryJustCutStillHoldsTheView() {
        onEventThread(() -> {
            dragTo(730);
            double start = panel.axis().startTime();
            CountDownLatch opened = holdSimulation();
            openDocument.interact(toggle.id()); // the later part goes: 1 500 will not be there
            jumpItem(panel.axis().xOf(1_500)).doClick(0);
            opened.countDown();
            settle();
            settle();

            assertThat(openDocument.latestSnapshot().time()).isEqualTo(730);
            assertThat(panel.marks().now()).isEqualTo(730);
            assertThat(panel.axis().startTime()).isEqualTo(start);
        });
    }

    @Test
    void restartingDuringADragLetsTheViewFollowAgain() {
        onEventThread(() -> {
            double start = panel.axis().startTime();
            press(panel.plot(), nowX());
            drag(panel.plot(), 300);
            settle();
            openDocument.restart();
            settle();
            ticker.advance(32);
            assertFollowsAtTheStart(start);
        });
    }

    @Test
    void restartingRightAfterADragLetsTheViewFollowAgain() {
        onEventThread(() -> {
            double start = panel.axis().startTime();
            press(panel.plot(), nowX());
            drag(panel.plot(), 300);
            CountDownLatch opened = holdSimulation();
            release(panel.plot(), 300);
            openDocument.restart();
            opened.countDown();
            assertFollowsAtTheStart(start);
        });
    }

    @Test
    void restartingAfterADragAndAStepPutsTheLineAtItsPlaceAtOnce() {
        onEventThread(() -> {
            dragTo(660);
            openDocument.advanceToNextEvent();
            settle();
            assertThat(nowX()).as("still on its way").isLessThan(WIDTH / 2.0);

            openDocument.restart();
            settle();

            assertThat(panel.marks().now()).isZero();
            assertThat(nowX()).as("at its place, the right edge").isGreaterThan(WIDTH - 10);
        });
    }

    private void assertFollowsAtTheStart(double viewBefore) {
        settle();
        settle();
        assertThat(openDocument.latestSnapshot().time()).isZero();
        assertThat(panel.marks().now()).isZero();
        assertThat(panel.axis().startTime()).isNotEqualTo(viewBefore);
        assertNothingLeftRunning();
    }

    @Test
    void theKeysOfTheCursorAndOfRemovingRowsDoNothingDuringADrag() {
        onEventThread(() -> {
            panel.selectProbe(panel.channelIds().get(1));
            panel.axis().setCursor(400);
            press(panel.plot(), nowX());
            drag(panel.plot(), 500);
            panel.moveCursorToEdge(1);
            panel.removeSelected();
            assertThat(panel.axis().cursor()).hasValue(400);
            assertThat(panel.channelIds()).hasSize(2);
            release(panel.plot(), 500);

            panel.moveCursorToEdge(1);
            panel.removeSelected();
            assertThat(panel.axis().cursor()).hasValue(450);
            assertThat(panel.channelIds()).hasSize(1);
        });
    }

    @Test
    void aSlowStartFromTheRightEdgeGoesBackWithoutTheViewMoving() {
        onEventThread(() -> {
            double start = panel.axis().startTime();
            press(panel.plot(), nowX());
            drag(panel.plot(), nowX() - 6);
            long place = panel.marks().now();
            ticker.advance(500);

            assertThat(place).isLessThan(END);
            assertThat(panel.marks().now()).isEqualTo(place);
            assertThat(panel.axis().startTime()).isEqualTo(start);
            release(panel.plot(), nowX());
        });
    }

    @Test
    void theMenuJustInsideTheOldestInstantIgnoresAnEdgeBeforeIt() {
        onEventThread(() -> {
            openDocument.setHistory(false, LIMITS);
            openDocument.step(3); // 3 units after the edge at 2 000
            openDocument.setHistory(true, LIMITS);
            openDocument.step(1_000);
            settle();
            assertThat(openDocument.latestHistory().oldest().orElseThrow().time()).isEqualTo(2_003);
            panel.axis().fit(1_500, 3_003);

            javax.swing.JMenuItem inside = jumpItem(Math.ceil(panel.axis().xOf(2_003.5)));
            assertThat(inside.isEnabled()).isTrue();
            assertThat(inside.getText()).contains("2 00").doesNotContain("2 000");
            assertThat(jumpItem(panel.axis().xOf(2_000)).isEnabled()).as("before it").isFalse();
        });
    }

    @Test
    void aStepAskedBeforeTheDragAndServedDuringItDoesNotEndIt() {
        onEventThread(() -> {
            openDocument.step(3_000_000); // far from any photo: arriving takes a while, with the step published
            settle();
            long end = openDocument.latestSnapshot().time();
            panel.axis().fit(end - 1_600_000, end); // as much as fits
            CountDownLatch opened = holdSimulation();
            openDocument.rewind(RewindKind.EVENT);
            press(panel.plot(), nowX());
            drag(panel.plot(), 500);
            assertThat(panel.marks().dragging()).isTrue();
            CompletableFuture<?> arrived = openDocument.simulationPublished();
            opened.countDown();
            while (!arrived.isDone()) {
                ticker.advance(16);
            }

            assertThat(panel.marks().dragging()).isTrue();
            openDocument.advanceToNextEvent();
            settle();
            ticker.advance(16);
            assertThat(panel.marks().dragging()).as("one asked after it began does").isFalse();
            release(panel.plot(), 500);
        });
    }

    @Test
    void theBandGoesOutWhenTheLineLeavesAStillPointer() {
        onEventThread(() -> {
            panel.axis().setFollowing(false);
            hover(panel.plot(), nowX());
            assertThat(panel.marks().lit()).isTrue();
            openDocument.goToTime(1_000);
            openDocument.endTravel();
            settle();

            assertThat(panel.marks().now()).isEqualTo(1_000);
            assertThat(panel.marks().lit()).isFalse();
        });
    }

    private BufferedImage paintedRuler() {
        BufferedImage image = new BufferedImage(WIDTH, panel.ruler().getHeight(),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        panel.ruler().paint(graphics);
        graphics.dispose();
        return image;
    }

    /** Whether some pixel of the ruler's texts (above its tick marks) is drawn from {@code left} to {@code right}. */
    private boolean textBetween(BufferedImage image, int left, int right) {
        int marks = panel.ruler().getHeight() - WaveformPainter.scaled(16); // over the handle's body too
        for (int x = left; x < right; x++) {
            for (int y = 0; y < marks; y++) {
                if (image.getRGB(x, y) != panel.scheme().diagramBackground().getRGB()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The width of «t = 2 000» with its margins, as the ruler writes it. */
    private int timeLabelWidth() {
        return paintedRuler().createGraphics().getFontMetrics().stringWidth(TimeAxis.timeLabel(END)) + 8;
    }

    @Test
    void atTheRightEdgeTheTimeOfTheRulerEndsWhereTheHandleBegins() {
        onEventThread(() -> {
            int handle = NowHandle.outline(new NowHandle.Place((int) nowX(), WIDTH, TimeRuler.rulerHeight()))
                    .getBounds().x;
            BufferedImage image = paintedRuler();

            assertThat(textBetween(image, handle + 1, WIDTH)).as("nothing over the handle").isFalse();
            assertThat(textBetween(image, handle - timeLabelWidth(), handle)).as("the time, beside it").isTrue();
        });
    }

    @Test
    void aTickUnderTheTimeOfTheRulerKeepsItsMarkAndLosesItsNumber() {
        onEventThread(() -> {
            int label = WIDTH - timeLabelWidth();
            for (int tick : List.of(label - 8, WIDTH - 20)) {
                panel.axis().fit(0, 2 * END); // now in the middle: the time is at the end of the ruler
                panel.axis().slideBy(panel.axis().xOf(3_500) - tick - 0.5);
                assertThat(panel.ruler().visibleTicks()).contains(3_500L);
                BufferedImage image = paintedRuler();

                assertThat(new Color(image.getRGB(tick, image.getHeight() - 2)))
                        .isEqualTo(panel.scheme().diagramTrace());
                assertThat(textBetween(image, label - 5, label)).as("a number cut by the time").isFalse();
            }
        });
    }
}
