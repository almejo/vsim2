package cl.almejo.vsim.ui.gamepad;

import org.junit.jupiter.api.Test;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Which buttons the keys hold: Linux's repetition (a release and a press at the same instant, over and over) is one
 * long press, a real release always arrives, and a key let go by something else waits until it is really released.
 */
class GamePadKeysTest {

    private static final int RIGHT = 0;
    private static final int LEFT = 1;
    private static final int UP = 2;
    private static final int A = 4;

    private final FakeDelay delay = new FakeDelay();
    private final List<String> told = new ArrayList<>();
    private final GamePadKeys keys = new GamePadKeys(new GamePadKeys.Buttons() {
        @Override
        public void press(int button) {
            told.add("press " + button);
        }

        @Override
        public void release(int button) {
            told.add("release " + button);
        }

        @Override
        public void releaseAll() {
            told.add("release all");
        }
    }, delay);

    private void repeat(int keyCode, long when) {
        keys.released(keyCode, when);
        keys.pressed(keyCode, when);
    }

    @Test
    void eachKeyIsItsButton() {
        int[] keyCodes = {KeyEvent.VK_RIGHT, KeyEvent.VK_LEFT, KeyEvent.VK_UP, KeyEvent.VK_DOWN, KeyEvent.VK_X,
                KeyEvent.VK_Z, KeyEvent.VK_BACK_SPACE, KeyEvent.VK_ENTER};
        for (int button = 0; button < keyCodes.length; button++) {
            assertThat(GamePadKeys.buttonOf(keyCodes[button])).as("bit %d", button).hasValue(button);
        }
        assertThat(GamePadKeys.buttonOf(KeyEvent.VK_R)).isEmpty();
    }

    @Test
    void twoKeysAreHeldAtOnceAndEachIsReleasedAlone() {
        keys.pressed(KeyEvent.VK_RIGHT, 100);
        keys.pressed(KeyEvent.VK_X, 150);
        keys.released(KeyEvent.VK_RIGHT, 300);
        delay.pass();

        assertThat(told).containsExactly("press " + RIGHT, "press " + A, "release " + RIGHT);
    }

    @Test
    void aHundredRepeatedPairsAreOnePress() {
        keys.pressed(KeyEvent.VK_RIGHT, 100);
        for (int repetition = 0; repetition < 100; repetition++) {
            repeat(KeyEvent.VK_RIGHT, 600 + repetition * 30L);
        }
        delay.pass();

        assertThat(told).containsExactly("press " + RIGHT);
    }

    @Test
    void theReleaseAfterTheRepetitionArrivesWithNoOtherEvent() {
        keys.pressed(KeyEvent.VK_RIGHT, 100);
        repeat(KeyEvent.VK_RIGHT, 600);
        keys.released(KeyEvent.VK_RIGHT, 640);
        assertThat(told).containsExactly("press " + RIGHT);

        delay.pass();

        assertThat(told).containsExactly("press " + RIGHT, "release " + RIGHT);
        assertThat(delay.waitingCount()).isZero();
    }

    @Test
    void aSecondTapReadBeforeTheWaitEndedIsAnotherPress() {
        // the event thread was busy: both events waited in the queue, and their times tell the truth
        keys.pressed(KeyEvent.VK_X, 100);
        keys.released(KeyEvent.VK_X, 200);
        keys.pressed(KeyEvent.VK_X, 260);
        delay.pass();

        assertThat(told).containsExactly("press " + A, "release " + A, "press " + A);
    }

    @Test
    void theArrowAndTheOneOfTheNumberPadAreOneButton() {
        keys.pressed(KeyEvent.VK_LEFT, 100);
        keys.pressed(KeyEvent.VK_KP_LEFT, 120);
        keys.released(KeyEvent.VK_LEFT, 200);
        delay.pass();
        assertThat(told).doesNotContain("release " + LEFT);

        keys.released(KeyEvent.VK_KP_LEFT, 300);
        delay.pass();

        assertThat(told).endsWith("release " + LEFT);
    }

    @Test
    void aKeyStillDownWhenEverythingWasReleasedDoesNotPressAgainUntilItIsReleased() {
        keys.pressed(KeyEvent.VK_UP, 100);
        keys.releaseAll();
        told.clear();

        repeat(KeyEvent.VK_UP, 600);
        repeat(KeyEvent.VK_UP, 630);
        delay.pass();
        assertThat(keys.isRepetition(KeyEvent.VK_UP, 660)).isTrue();
        assertThat(told).isEmpty();

        keys.released(KeyEvent.VK_UP, 700);
        delay.pass();
        keys.pressed(KeyEvent.VK_UP, 900);

        assertThat(told).containsExactly("press " + UP);
    }

    @Test
    void askingWhetherAPressRepeatsChangesNothing() {
        keys.pressed(KeyEvent.VK_UP, 100);
        keys.released(KeyEvent.VK_UP, 200);

        assertThat(keys.isRepetition(KeyEvent.VK_UP, 200)).isTrue();
        delay.pass();

        assertThat(told).as("the release still arrives").containsExactly("press " + UP, "release " + UP);
    }

    private void holdUpWhileTheFocusGoesAndReturns(GamePadKeys.Repetition repetition) {
        keys.useRepetition(repetition);
        keys.pressed(KeyEvent.VK_UP, 100);
        keys.focusLost();
        assertThat(told).containsExactly("press " + UP, "release all");
        told.clear();
        keys.focusReturned();
    }

    @Test
    void theRepetitionOfAKeyHeldWhileTheFocusWasAwayPressesNothing() {
        holdUpWhileTheFocusGoesAndReturns(GamePadKeys.Repetition.RELEASES_AND_PRESSES);

        repeat(KeyEvent.VK_UP, 600);
        repeat(KeyEvent.VK_UP, 630);
        delay.pass();
        assertThat(told).isEmpty();

        keys.released(KeyEvent.VK_UP, 700);
        delay.pass();
        keys.pressed(KeyEvent.VK_UP, 900);
        assertThat(told).containsExactly("press " + UP);
    }

    @Test
    void onLinuxAPressWithNoReleaseBeforeItIsANewKey() {
        holdUpWhileTheFocusGoesAndReturns(GamePadKeys.Repetition.RELEASES_AND_PRESSES);

        keys.pressed(KeyEvent.VK_UP, 600);

        assertThat(told).containsExactly("press " + UP);
    }

    @Test
    void onWindowsAndMacAPressRightAfterTheReturnIsItsRepetition() {
        holdUpWhileTheFocusGoesAndReturns(GamePadKeys.Repetition.PRESSES_ONLY);

        keys.pressed(KeyEvent.VK_UP, 600);
        delay.pass();
        keys.pressed(KeyEvent.VK_UP, 2_000);
        assertThat(told).isEmpty();

        keys.released(KeyEvent.VK_UP, 2_100);
        delay.pass();
        keys.pressed(KeyEvent.VK_UP, 2_200);
        assertThat(told).containsExactly("press " + UP);
    }

    @Test
    void onWindowsAndMacAKeySilentSinceTheReturnIsNewWhenPressed() {
        holdUpWhileTheFocusGoesAndReturns(GamePadKeys.Repetition.PRESSES_ONLY);

        delay.pass();
        keys.pressed(KeyEvent.VK_UP, 2_000);

        assertThat(told).containsExactly("press " + UP);
    }

    @Test
    void theFocusLeavingAgainStopsWhatTheReturnWaitedFor() {
        holdUpWhileTheFocusGoesAndReturns(GamePadKeys.Repetition.PRESSES_ONLY);

        keys.focusLost();

        assertThat(delay.waitingCount()).isZero();
        assertThat(keys.isRepetition(KeyEvent.VK_UP, 600)).isTrue();
    }

    @Test
    void forgettingTheKeysStopsWhatWaited() {
        keys.pressed(KeyEvent.VK_UP, 100);
        keys.released(KeyEvent.VK_UP, 200);

        keys.forget();

        assertThat(told).containsExactly("press " + UP, "release all");
        assertThat(delay.waitingCount()).isZero();
        assertThat(keys.isRepetition(KeyEvent.VK_UP, 201)).isFalse();
    }
}
