package cl.almejo.vsim.ui.gamepad.controller;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.RemoveElementsCommand;
import cl.almejo.vsim.core.component.standard.GamePadTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.ui.EditorFixture;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.gamepad.PlayingFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** A physical controller plays the «Control de juego» of the circuit in view, with no click and no setting. */
class ControllerPlayTest {

    private static final int A = GamePadTypes.A;
    private static final int B = GamePadTypes.B;

    private final Object controller = new Object();
    private final FakeControllers controllers = new FakeControllers();
    private EditorFixture fixture;
    private OpenDocument openDocument;
    private Component pad;
    private boolean inView = true;
    private Runnable windowDeactivated = () -> { };
    private Runnable uninstall;

    @BeforeEach
    void placeAControl() {
        fixture = EditorFixture.create();
        openDocument = fixture.openDocument();
        pad = UiTestSupport.place(openDocument, StandardComponentTypes.GAME_PAD, 10, 10, Map.of());
        uninstall = ControllerPlay.install(fixture.view(), controllers, () -> inView, this::watchTheWindow);
    }

    @AfterEach
    void close() {
        uninstall.run();
        fixture.close();
    }

    private Runnable watchTheWindow(Runnable whenDeactivated) {
        windowDeactivated = whenDeactivated;
        return () -> windowDeactivated = () -> { };
    }

    private Component placeAnotherControl() {
        return UiTestSupport.place(openDocument, StandardComponentTypes.GAME_PAD, 40, 10, Map.of());
    }

    private void expectHeld(Component control, int... buttons) {
        PlayingFixture.expectHeld(openDocument, control, buttons);
    }

    @Test
    void aButtonOfAControllerHoldsTheOnlyControlWithoutAClickAndIsNoEdit() {
        openDocument.history().markSaved();

        controllers.listener().pressed(controller, A);
        expectHeld(pad, A);
        controllers.listener().released(controller, A);

        expectHeld(pad);
        assertThat(openDocument.history().isModified()).isFalse();
    }

    @Test
    void nothingIsHeldWhileTheCircuitIsNotInTheActiveWindow() {
        inView = false;

        controllers.listener().pressed(controller, A);

        expectHeld(pad);
    }

    @Test
    void leavingTheWindowLetsGoOfWhatTheControllerHolds() {
        controllers.listener().pressed(controller, A);

        windowDeactivated.run();

        expectHeld(pad);
    }

    @Test
    void backInTheWindowTheStickHoldsTheArrowThatTheCrossNeverLetGoOf() {
        ControllerState state = new ControllerState(
                new JoystickDevice("pad", "js0", List.of(ControllerLayout.BOTTOM_BUTTON), List.of(0x00, 0x10)),
                new ControllerState.Buttons() {
                    @Override
                    public void press(int button) {
                        controllers.listener().pressed(controller, button);
                    }

                    @Override
                    public void release(int button) {
                        controllers.listener().released(controller, button);
                    }
                });
        state.accept(new JoystickEvent(JoystickEvent.Kind.AXIS, 1, 32767, false));
        windowDeactivated.run();

        state.accept(new JoystickEvent(JoystickEvent.Kind.AXIS, 0, 32767, false));

        expectHeld(pad, GamePadTypes.RIGHT);
    }

    @Test
    void leavingTheTabLetsGoOfWhatTheControllerHolds() {
        controllers.listener().pressed(controller, A);

        fixture.view().interruptGestures();

        expectHeld(pad);
    }

    @Test
    void aControllerSwitchedOffLetsGoOfItsButtonsAndNotOfAnothersOnes() {
        Object other = new Object();
        controllers.listener().pressed(controller, A);
        controllers.listener().pressed(other, A);
        controllers.listener().pressed(other, B);
        controllers.listener().pressed(controller, GamePadTypes.START);

        controllers.listener().gone(controller);

        expectHeld(pad, A, B);
    }

    @Test
    void withSeveralControlsItPlaysTheFirstUntilOneIsSelectedAndKeepsThatOne() {
        Component second = placeAnotherControl();
        controllers.listener().pressed(controller, A);
        expectHeld(pad, A);
        controllers.listener().released(controller, A);

        fixture.view().selection().select(second.id());
        fixture.view().selection().clear();
        controllers.listener().pressed(controller, B);

        expectHeld(pad);
        expectHeld(second, B);
    }

    @Test
    void whenTheChosenControlIsDeletedItPlaysAnotherOne() {
        Component second = placeAnotherControl();
        fixture.view().selection().select(second.id());
        openDocument.execute(new RemoveElementsCommand(List.of(second.id()), openDocument.registry()));

        controllers.listener().pressed(controller, A);

        expectHeld(pad, A);
    }

    @Test
    void aCircuitWithoutAControlIgnoresTheController() {
        openDocument.execute(new RemoveElementsCommand(List.of(pad.id()), openDocument.registry()));
        controllers.listener().pressed(controller, A);
        openDocument.execute(new AddElementsCommand(List.of(pad)));

        expectHeld(pad);
    }

    @Test
    void uninstalledItLetsGoAndListensToNobody() {
        controllers.listener().pressed(controller, A);

        uninstall.run();

        expectHeld(pad);
        assertThat(controllers.listeners()).isZero();
    }
}
