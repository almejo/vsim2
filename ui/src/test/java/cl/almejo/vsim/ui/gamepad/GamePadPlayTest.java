package cl.almejo.vsim.ui.gamepad;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.ChangeParametersCommand;
import cl.almejo.vsim.core.component.standard.GamePadTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.ui.EditorFixture;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.tools.PanTool;
import cl.almejo.vsim.ui.tools.TestToolContext;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.panes.CanvasPanes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.swing.JTextField;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.ui.gamepad.PlayingFixture.A;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.B;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.RIGHT;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.UP;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.click;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.loseFocus;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.on;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.onTheBody;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.press;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.regainFocus;
import static cl.almejo.vsim.ui.gamepad.PlayingFixture.release;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Playing with a «Control de juego» in an editor window: a click takes the keyboard, its keys hold its buttons
 * together with the mouse, and every way of ending it leaves no button held. None of it is an edit.
 */
class GamePadPlayTest {

    private final FakeDelay delay = new FakeDelay();
    private EditorFixture fixture;
    private OpenDocument openDocument;
    private EditorView view;
    private Component pad;

    @BeforeEach
    void placeAControl() {
        fixture = EditorFixture.create();
        openDocument = fixture.openDocument();
        view = fixture.view();
        view.gamePadPlay().useDelay(delay);
        view.gamePadPlay().useRepetition(GamePadKeys.Repetition.RELEASES_AND_PRESSES);
        pad = UiTestSupport.place(openDocument, StandardComponentTypes.GAME_PAD, 10, 10, Map.of());
        openDocument.history().markSaved();
        expectHeld();
    }

    @AfterEach
    void close() {
        fixture.close();
    }

    private void expectHeld(int... buttons) {
        PlayingFixture.expectHeld(openDocument, pad, buttons);
    }

    private boolean hasTheKeyboard() {
        return view.keyboardCapture().captured().isPresent();
    }

    /** Takes the keyboard with a click on the body and holds right and A with the keys. */
    private void playHoldingRightAndA() {
        click(view.canvas(), onTheBody(pad));
        press(view.canvas(), KeyEvent.VK_RIGHT, 0, 100);
        press(view.canvas(), KeyEvent.VK_X, 0, 120);
        expectHeld(RIGHT, A);
    }

    private void repeat(int keyCode, int modifiers, long when) {
        release(view.canvas(), keyCode, when);
        press(view.canvas(), keyCode, modifiers, when);
    }

    private Component padNow() {
        return openDocument.document().component(pad.id()).orElseThrow();
    }

    @Test
    void aClickOnTheBodyTakesTheKeyboardAndSelectsWithoutPressing() {
        click(view.canvas(), onTheBody(pad));

        assertThat(view.keyboardCapture().captured()).contains(pad.id().value());
        assertThat(view.selection().ids()).containsExactly(pad.id());
        expectHeld();
    }

    @Test
    void aPressOnAButtonHoldsItAndTakesTheKeyboard() {
        CircuitCanvas canvas = view.canvas();
        canvas.tool().mousePressed(canvas, on(openDocument, pad, A));
        expectHeld(A);
        assertThat(view.keyboardCapture().captured()).contains(pad.id().value());

        canvas.tool().mouseReleased(canvas, TestToolContext.at(60, 60));
        expectHeld();
        assertThat(hasTheKeyboard()).isTrue();
    }

    @Test
    void twoKeysAreHeldAtOnceAndReleasedOneByOne() {
        playHoldingRightAndA();

        release(view.canvas(), KeyEvent.VK_RIGHT, 300);
        delay.pass();
        expectHeld(A);
        release(view.canvas(), KeyEvent.VK_X, 400);
        delay.pass();
        expectHeld();
    }

    @Test
    void theRepetitionOfLinuxIsOneLongPress() {
        playHoldingRightAndA();

        for (int repetition = 0; repetition < 100; repetition++) {
            repeat(KeyEvent.VK_RIGHT, 0, 600 + repetition * 30L);
        }
        delay.pass();

        expectHeld(RIGHT, A);
    }

    @Test
    void theMouseAndTheKeysHoldTogetherAndOneDoesNotReleaseTheOther() {
        playHoldingRightAndA();
        CircuitCanvas canvas = view.canvas();
        canvas.tool().mousePressed(canvas, on(openDocument, pad, A));
        canvas.tool().mouseReleased(canvas, on(openDocument, pad, A));
        expectHeld(RIGHT, A);

        canvas.tool().mousePressed(canvas, on(openDocument, pad, B));
        release(canvas, KeyEvent.VK_RIGHT, 300);
        release(canvas, KeyEvent.VK_X, 300);
        delay.pass();
        expectHeld(B);
        canvas.tool().mouseReleased(canvas, on(openDocument, pad, B));
        expectHeld();
    }

    @Test
    void plainKeysNeverReachTheCanvas() {
        click(view.canvas(), onTheBody(pad));

        assertThat(press(view.canvas(), KeyEvent.VK_R, 0, 100).isConsumed()).isTrue();
        assertThat(press(view.canvas(), KeyEvent.VK_DELETE, 0, 110).isConsumed()).isTrue();
        press(view.canvas(), KeyEvent.VK_RIGHT, InputEvent.SHIFT_DOWN_MASK, 120);

        assertThat(padNow()).isEqualTo(pad);
        expectHeld(RIGHT);
    }

    @Test
    void controlShortcutsKeepWorkingWhilePlaying() {
        Component led = UiTestSupport.place(openDocument, StandardComponentTypes.LED, 50, 50, Map.of());
        playHoldingRightAndA();

        KeyEvent undo = press(view.canvas(), KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK, 200);

        assertThat(undo.isConsumed()).as("left to the menu's shortcut").isFalse();
        expectHeld(RIGHT, A);
        openDocument.history().undo();
        assertThat(openDocument.document().component(led.id())).isEmpty();
        assertThat(hasTheKeyboard()).isTrue();
        expectHeld(RIGHT, A);
    }

    @Test
    void aHeldKeyThatRepeatsWithControlDownIsNoShortcut() {
        playHoldingRightAndA();

        release(view.canvas(), KeyEvent.VK_X, 600);
        KeyEvent repeated = press(view.canvas(), KeyEvent.VK_X, InputEvent.CTRL_DOWN_MASK, 600);

        assertThat(repeated.isConsumed()).as("Ctrl+X would cut the control").isTrue();
        expectHeld(RIGHT, A);
    }

    @Test
    void playingIsNotAnEdit() {
        long changes = openDocument.changeCount();
        String file = openDocument.serialized();
        playHoldingRightAndA();
        assertThat(openDocument.serialized()).isEqualTo(file);
        press(view.canvas(), KeyEvent.VK_ESCAPE, 0, 200);

        assertThat(openDocument.isModified()).isFalse();
        assertThat(openDocument.changeCount()).isEqualTo(changes);
    }

    @Test
    void escapeReleasesTheKeysAndTheMouse() {
        playHoldingRightAndA();
        view.canvas().tool().mousePressed(view.canvas(), on(openDocument, pad, B));

        assertThat(press(view.canvas(), KeyEvent.VK_ESCAPE, 0, 200).isConsumed()).isTrue();

        assertThat(hasTheKeyboard()).isFalse();
        expectHeld();
    }

    @Test
    void anArrowStillDownAfterEscapeDoesNotMoveTheControl() {
        playHoldingRightAndA();
        press(view.canvas(), KeyEvent.VK_ESCAPE, 0, 200);

        repeat(KeyEvent.VK_RIGHT, 0, 600);
        assertThat(padNow().position()).isEqualTo(pad.position());

        release(view.canvas(), KeyEvent.VK_RIGHT, 700);
        delay.pass();
        assertThat(press(view.canvas(), KeyEvent.VK_RIGHT, 0, 900).isConsumed()).as("the editor's again").isFalse();
        expectHeld();
    }

    @Test
    void theWindowLosingTheFocusReleasesEverything() {
        playHoldingRightAndA();

        loseFocus(view.canvas(), null);

        assertThat(hasTheKeyboard()).isFalse();
        expectHeld();
    }

    private void leaveAndReturnHolding(int keyCode) {
        click(view.canvas(), onTheBody(pad));
        press(view.canvas(), keyCode, 0, 100);
        loseFocus(view.canvas(), null);
        regainFocus(view.canvas());
    }

    @ParameterizedTest
    @ValueSource(ints = {KeyEvent.VK_BACK_SPACE, KeyEvent.VK_RIGHT, KeyEvent.VK_LEFT, KeyEvent.VK_UP, KeyEvent.VK_DOWN,
            KeyEvent.VK_KP_RIGHT, KeyEvent.VK_KP_LEFT, KeyEvent.VK_KP_UP, KeyEvent.VK_KP_DOWN, KeyEvent.VK_X,
            KeyEvent.VK_Z, KeyEvent.VK_ENTER})
    void aKeyHeldWhileTheFocusLeavesAndReturnsEditsNothing(int keyCode) {
        leaveAndReturnHolding(keyCode);

        for (int repetition = 0; repetition < 10; repetition++) {
            release(view.canvas(), keyCode, 600 + repetition * 30L);
            assertThat(press(view.canvas(), keyCode, 0, 600 + repetition * 30L).isConsumed()).isTrue();
        }

        assertThat(openDocument.document().component(pad.id())).contains(pad);
        assertThat(openDocument.isModified()).isFalse();
        expectHeld();
    }

    @ParameterizedTest
    @ValueSource(ints = {KeyEvent.VK_BACK_SPACE, KeyEvent.VK_RIGHT})
    void onWindowsAndMacTooItsRepetitionEditsNothing(int keyCode) {
        view.gamePadPlay().useRepetition(GamePadKeys.Repetition.PRESSES_ONLY);
        leaveAndReturnHolding(keyCode);

        press(view.canvas(), keyCode, 0, 600);
        delay.pass();
        press(view.canvas(), keyCode, 0, 900);

        assertThat(openDocument.document().component(pad.id())).contains(pad);
        assertThat(openDocument.isModified()).isFalse();
    }

    @Test
    void aKeyLetGoElsewhereWorksAtOnceWhenPressedAnew() {
        leaveAndReturnHolding(KeyEvent.VK_RIGHT);

        press(view.canvas(), KeyEvent.VK_RIGHT, 0, 2_000);
        assertThat(padNow().position()).as("the editor's again").isEqualTo(new GridPoint(11, 10));
        repeat(KeyEvent.VK_RIGHT, 0, 2_500);

        assertThat(padNow().position()).as("and so is its repetition").isEqualTo(new GridPoint(12, 10));
    }

    @Test
    void aKeyHeldWhileTheFocusWasAwayHoldsItsButtonWhenPressedAnewInTheControl() {
        leaveAndReturnHolding(KeyEvent.VK_RIGHT);
        click(view.canvas(), onTheBody(pad));
        repeat(KeyEvent.VK_RIGHT, 0, 600);
        expectHeld();

        release(view.canvas(), KeyEvent.VK_RIGHT, 700);
        press(view.canvas(), KeyEvent.VK_RIGHT, 0, 900);

        expectHeld(RIGHT);
    }

    @Test
    void theFocusGoingToAnotherComponentReleasesEverything() {
        playHoldingRightAndA();

        loseFocus(view.canvas(), new JTextField());

        assertThat(hasTheKeyboard()).isFalse();
        expectHeld();
    }

    @Test
    void theTabBeingHiddenReleasesEverything() {
        playHoldingRightAndA();

        view.interruptGestures(); // what the window's tabs call on the view they hide

        assertThat(hasTheKeyboard()).isFalse();
        expectHeld();
    }

    @Test
    void anotherToolReleasesEverything() {
        playHoldingRightAndA();

        view.canvas().setTool(new PanTool());

        assertThat(hasTheKeyboard()).isFalse();
        expectHeld();
    }

    @Test
    void aClickElsewhereReleasesEverything() {
        playHoldingRightAndA();

        click(view.canvas(), TestToolContext.at(60, 60));

        assertThat(hasTheKeyboard()).isFalse();
        expectHeld();
    }

    @Test
    void deletingTheControlReleasesItAndUndoingBringsItBackReleased() {
        playHoldingRightAndA();

        UiTestSupport.perform(view.actions().delete());
        assertThat(hasTheKeyboard()).isFalse();
        openDocument.history().undo();

        expectHeld();
    }

    @Test
    void undoingItsPlacingReleasesItAndRedoingBringsItBackReleased() {
        playHoldingRightAndA();

        openDocument.history().undo();
        assertThat(hasTheKeyboard()).isFalse();
        openDocument.history().redo();

        expectHeld();
    }

    @Test
    void changingItsOutputReleasesItAndTheNextKeyDoesNotBringTheOldOnesBack() {
        playHoldingRightAndA();

        openDocument.execute(new ChangeParametersCommand(pad.id(),
                openDocument.registry().require(StandardComponentTypes.GAME_PAD),
                Map.of(GamePadTypes.OUTPUT, GamePadTypes.PINS)));
        expectHeld();
        repeat(KeyEvent.VK_RIGHT, 0, 600);
        press(view.canvas(), KeyEvent.VK_UP, 0, 700);

        expectHeld(UP);
    }

    @Test
    void restartingReleasesAndAKeyStillDownWaitsForItsRelease() {
        playHoldingRightAndA();

        openDocument.restart();
        expectHeld();
        repeat(KeyEvent.VK_RIGHT, 0, 600);
        repeat(KeyEvent.VK_RIGHT, 0, 630);
        expectHeld();
        press(view.canvas(), KeyEvent.VK_UP, 0, 650);
        expectHeld(UP);
        assertThat(hasTheKeyboard()).as("the control keeps the keyboard").isTrue();

        release(view.canvas(), KeyEvent.VK_RIGHT, 700);
        delay.pass();
        press(view.canvas(), KeyEvent.VK_RIGHT, 0, 900);
        expectHeld(UP, RIGHT);
    }

    @Test
    void theAisRestartReleasesToo() {
        playHoldingRightAndA();

        openDocument.restartWithin(1_000);

        expectHeld();
    }

    @Test
    void stoppingTheSimulationReleases() {
        openDocument.resume();
        playHoldingRightAndA();

        openDocument.pause();

        expectHeld();
    }

    @Test
    void goingBackReleasesAndAPressInThePastIsHeld() {
        openDocument.setHistory(true, HistoryLimits.of(64L * 1024 * 1024));
        playHoldingRightAndA();

        openDocument.rewind(RewindKind.EVENT);
        press(view.canvas(), KeyEvent.VK_UP, 0, 900);

        UiTestSupport.awaitSimulation(openDocument);
        expectHeld(UP);
    }

    @Test
    void aClosedWindowLeavesNothingHeldInTheOtherOne() {
        EditorView other = fixture.otherView();
        click(other.canvas(), onTheBody(pad));
        press(other.canvas(), KeyEvent.VK_RIGHT, 0, 100);
        other.canvas().tool().mousePressed(other.canvas(), on(openDocument, pad, A));
        expectHeld(RIGHT, A);

        other.dispose();

        expectHeld();
    }

    @Test
    void twoWindowsHoldTogetherAndOneLosingTheFocusLeavesTheOther() {
        EditorView other = fixture.otherView();
        other.gamePadPlay().useDelay(new FakeDelay());
        playHoldingRightAndA();
        click(other.canvas(), onTheBody(pad));
        press(other.canvas(), KeyEvent.VK_RIGHT, 0, 100);
        press(other.canvas(), KeyEvent.VK_UP, 0, 100);

        loseFocus(view.canvas(), null);

        expectHeld(RIGHT, UP);
    }

    @Test
    void theFocusGoingToTheOtherPaneKeepsPlaying() {
        view.canvasPanes().split(CanvasPanes.Orientation.HORIZONTAL, 0.5);
        CircuitCanvas first = view.panes().get(0);
        CircuitCanvas second = view.panes().get(1);
        click(first, onTheBody(pad));
        press(first, KeyEvent.VK_RIGHT, 0, 100);

        loseFocus(first, second);
        expectHeld(RIGHT);
        release(second, KeyEvent.VK_RIGHT, 300);
        delay.pass();

        expectHeld();
    }

    @Test
    void draggingTheBodyMovesItAndPressesNothing() {
        CircuitCanvas canvas = view.canvas();
        canvas.tool().mousePressed(canvas, onTheBody(pad));
        canvas.tool().mouseDragged(canvas, TestToolContext.at(19, 11));
        canvas.tool().mouseReleased(canvas, TestToolContext.at(19, 11));

        assertThat(padNow().position()).isEqualTo(new GridPoint(13, 10));
        assertThat(hasTheKeyboard()).isFalse();
        expectHeld();
    }

    @Test
    void aTecladoStillGetsItsOwnKeys() {
        Component keyboard = StandardComponentTypes.registry().require(StandardComponentTypes.KEYBOARD)
                .newComponent(openDocument.document().newComponentId(), new GridPoint(40, 10),
                        cl.almejo.vsim.core.geometry.Rotation.R0, Map.of(), "");
        openDocument.execute(new AddElementsCommand(List.of(keyboard)));
        click(view.canvas(), TestToolContext.at(44, 11));

        press(view.canvas(), KeyEvent.VK_ENTER, 0, 100);

        UiTestSupport.waitUntil(() -> openDocument.latestSnapshot().componentState(keyboard.id().value())
                instanceof cl.almejo.vsim.core.component.VisibleState.KeyboardState state && state.size() == 1);
        expectHeld();
    }
}
