package cl.almejo.vsim.ui.gamepad.controller;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** What each button, cross and stick of a controller holds of the «Control de juego». */
class ControllerStateTest {

    private static final int FULL = 32767;

    private final List<String> told = new ArrayList<>();
    private final ControllerState.Buttons buttons = new ControllerState.Buttons() {
        @Override
        public void press(int button) {
            told.add("+" + button);
        }

        @Override
        public void release(int button) {
            told.add("-" + button);
        }
    };

    private ControllerState gamepad() {
        return new ControllerState(new JoystickDevice("pad", "js0",
                List.of(0x130, 0x131, 0x133, 0x134, 0x13a, 0x13b, 0x13c, 0x220, 0x221, 0x222, 0x223),
                List.of(0, 1, 2, 0x10, 0x11)), buttons);
    }

    private static JoystickEvent button(int number, int value) {
        return new JoystickEvent(JoystickEvent.Kind.BUTTON, number, value, false);
    }

    private static JoystickEvent axis(int number, int value) {
        return new JoystickEvent(JoystickEvent.Kind.AXIS, number, value, false);
    }

    private void pressAndRelease(ControllerState state, int... numbers) {
        for (int number : numbers) {
            state.accept(button(number, 1));
            state.accept(button(number, 0));
        }
    }

    @Test
    void theBottomButtonIsAAndTheOtherThreeOfTheDiamondAreB() {
        pressAndRelease(gamepad(), 0, 1, 2, 3);

        assertThat(told).containsExactly("+4", "-4", "+5", "-5", "+5", "-5", "+5", "-5");
    }

    @Test
    void selectAndStartAreThemselvesAndTheMakersButtonIsNothing() {
        pressAndRelease(gamepad(), 4, 5, 6);

        assertThat(told).containsExactly("+6", "-6", "+7", "-7");
    }

    @Test
    void aCrossMadeOfButtonsHoldsTheArrows() {
        pressAndRelease(gamepad(), 7, 8, 9, 10);

        assertThat(told).containsExactly("+2", "-2", "+3", "-3", "+1", "-1", "+0", "-0");
    }

    @Test
    void aCrossMadeOfAxesHoldsTheArrowsAndGoesStraightToTheOppositeOne() {
        ControllerState state = gamepad();

        state.accept(axis(3, -FULL));
        state.accept(axis(3, FULL));
        state.accept(axis(3, 0));
        state.accept(axis(4, -FULL));
        state.accept(axis(4, FULL));

        assertThat(told).containsExactly("+1", "-1", "+0", "-0", "+2", "-2", "+3");
    }

    @Test
    void aStickTremblingAroundHalfwayHoldsItsArrowWithoutLettingGo() {
        ControllerState state = gamepad();

        state.accept(axis(0, 3000));
        state.accept(axis(0, 17000));
        state.accept(axis(0, 15500));
        state.accept(axis(0, 17000));
        state.accept(axis(0, 5000));

        assertThat(told).containsExactly("+0", "-0");
    }

    @Test
    void theRightStickAndTheTriggersHoldNothing() {
        gamepad().accept(axis(2, FULL));

        assertThat(told).isEmpty();
    }

    @Test
    void anArrowHeldByTheCrossAndTheStickIsLetGoWithTheLastOne() {
        ControllerState state = gamepad();

        state.accept(axis(0, FULL));
        state.accept(axis(3, FULL));
        told.clear();
        state.accept(axis(0, 0));
        assertThat(told).isEmpty();

        state.accept(axis(3, 0));
        assertThat(told).containsExactly("-0");
    }

    @Test
    void eachNewWayOfHoldingAnArrowPressesItInCaseItWasLetGoMeanwhile() {
        ControllerState state = gamepad();

        state.accept(axis(3, FULL)); // and leaving the window lets go of it, with the cross still held
        state.accept(axis(0, FULL));
        state.accept(axis(0, 30000));

        assertThat(told).containsExactly("+0", "+0");
    }

    @Test
    void aGenericControllerWithNumberedButtonsHoldsThemByTheirUsualOrder() {
        List<Integer> codes = List.of(0x120, 0x121, 0x122, 0x123, 0x124, 0x125, 0x126, 0x127, 0x128, 0x129);
        ControllerState state = new ControllerState(new JoystickDevice("generic", "js0", codes, List.of(0, 1)),
                buttons);

        pressAndRelease(state, 0, 1, 2, 3, 4, 8, 9);

        assertThat(told).containsExactly("+5", "-5", "+5", "-5", "+4", "-4", "+5", "-5", "+6", "-6", "+7", "-7");
    }

    @Test
    void whatTheDriverSaysOfTheStateNeverPressesButLetsGo() {
        ControllerState state = gamepad();

        state.accept(new JoystickEvent(JoystickEvent.Kind.AXIS, 0, -FULL, true));
        state.accept(new JoystickEvent(JoystickEvent.Kind.BUTTON, 0, 1, true));
        assertThat(told).isEmpty();

        state.accept(button(0, 1));
        state.accept(new JoystickEvent(JoystickEvent.Kind.BUTTON, 0, 0, true));
        assertThat(told).containsExactly("+4", "-4");
    }

    @Test
    void aNumberTheControllerDoesNotHaveIsNothing() {
        pressAndRelease(gamepad(), 200);
        gamepad().accept(axis(200, FULL));

        assertThat(told).isEmpty();
    }
}
