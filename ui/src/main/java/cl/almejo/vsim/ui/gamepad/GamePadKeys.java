package cl.almejo.vsim.ui.gamepad;

import cl.almejo.vsim.ui.app.Delay;

import java.awt.event.KeyEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Which keys of a window are down, and the button of the «Control de juego» each one holds. Linux sends a key held
 * down as a release and a press at the same instant, over and over: a release is told only when the same key is not
 * pressed again within {@link #REPETITION_MILLISECONDS}, so the repetition is one long press; a real release is told
 * by itself after that wait, shorter than one frame of the screen, even when no other event follows.
 *
 * <p>Only a key that goes down presses its button. When something else lets go (Esc, «Reiniciar», another click), a key
 * that is still down keeps repeating without pressing it again ({@link #isRepetition}) until it is really released.
 * EDT only.
 */
public final class GamePadKeys {

    /**
     * The longest time between the release and the press of one repetition, by the times of the events. X11 gives both
     * the same time; nobody lets go of a key and presses it again this fast.
     */
    static final int REPETITION_MILLISECONDS = 10;

    /** The bit each key holds, in the order of {@code GamePadTypes.BUTTON_NAMES}: the arrows, A, B, Select, Start. */
    private static final Map<Integer, Integer> BUTTONS = Map.ofEntries(
            Map.entry(KeyEvent.VK_RIGHT, 0), Map.entry(KeyEvent.VK_KP_RIGHT, 0),
            Map.entry(KeyEvent.VK_LEFT, 1), Map.entry(KeyEvent.VK_KP_LEFT, 1),
            Map.entry(KeyEvent.VK_UP, 2), Map.entry(KeyEvent.VK_KP_UP, 2),
            Map.entry(KeyEvent.VK_DOWN, 3), Map.entry(KeyEvent.VK_KP_DOWN, 3),
            Map.entry(KeyEvent.VK_X, 4), Map.entry(KeyEvent.VK_Z, 5),
            Map.entry(KeyEvent.VK_BACK_SPACE, 6), Map.entry(KeyEvent.VK_ENTER, 7));
    /** The bits of the four arrows are the first ones. */
    private static final int FIRST_BUTTON_AFTER_THE_ARROWS = 4;

    /** Who is told what the keys hold. */
    interface Buttons {

        void press(int button);

        void release(int button);

        void releaseAll();
    }

    /** A key that is down, and the release of it that waits to be believed, if any. */
    private static final class DownKey {

        private final int button;
        /** False once everything was let go: the key is down but holds nothing until it is pressed anew. */
        private boolean holds = true;
        private boolean releaseWaits;
        private long releasedAt;
        private Runnable stopWaiting = () -> { };

        private DownKey(int button) {
            this.button = button;
        }

        private void believeNoRelease() {
            releaseWaits = false;
            stopWaiting.run();
        }
    }

    private final Buttons buttons;
    private final Map<Integer, DownKey> downKeys = new HashMap<>();
    private Delay delay;

    GamePadKeys(Buttons buttons, Delay delay) {
        this.buttons = Objects.requireNonNull(buttons, "buttons");
        this.delay = Objects.requireNonNull(delay, "delay");
    }

    void useDelay(Delay newDelay) {
        delay = Objects.requireNonNull(newDelay, "newDelay");
    }

    /** The button {@code keyCode} holds; empty for any other key. */
    static OptionalInt buttonOf(int keyCode) {
        Integer button = BUTTONS.get(keyCode);
        return button == null ? OptionalInt.empty() : OptionalInt.of(button);
    }

    static boolean isArrow(int keyCode) {
        OptionalInt button = buttonOf(keyCode);
        return button.isPresent() && button.getAsInt() < FIRST_BUTTON_AFTER_THE_ARROWS;
    }

    /**
     * Key {@code keyCode} was pressed at {@code when} (the event's time): its button is held, unless the key was down
     * already.
     */
    void pressed(int keyCode, long when) {
        OptionalInt button = buttonOf(keyCode);
        if (button.isEmpty() || isRepetition(keyCode, when)) {
            return;
        }
        endWaitingRelease(keyCode);
        downKeys.put(keyCode, new DownKey(button.getAsInt()));
        buttons.press(button.getAsInt());
    }

    /**
     * Whether the press of {@code keyCode} at {@code when} is only the repetition of a key that never went up. A
     * release of it that waits is then no release.
     */
    boolean isRepetition(int keyCode, long when) {
        DownKey key = downKeys.get(keyCode);
        if (key == null) {
            return false;
        }
        if (!key.releaseWaits) {
            return true;
        }
        if (when - key.releasedAt > REPETITION_MILLISECONDS) {
            return false;
        }
        key.believeNoRelease();
        return true;
    }

    /** Key {@code keyCode} was released at {@code when}; true when it was down for this window's control. */
    boolean released(int keyCode, long when) {
        DownKey key = downKeys.get(keyCode);
        if (key == null) {
            return false;
        }
        key.believeNoRelease();
        key.releaseWaits = true;
        key.releasedAt = when;
        key.stopWaiting = delay.after(REPETITION_MILLISECONDS, () -> endWaitingRelease(keyCode));
        return true;
    }

    /** Lets go of every button; the keys still down do not press again until they are released. */
    void releaseAll() {
        downKeys.values().forEach(key -> key.holds = false);
        buttons.releaseAll();
    }

    /** Lets go of every button and of the keys: their releases will not arrive (the focus went elsewhere). */
    void forget() {
        List.copyOf(downKeys.values()).forEach(DownKey::believeNoRelease);
        downKeys.clear();
        buttons.releaseAll();
    }

    /** The release that waited was real: the button goes up, unless another key of it is down. */
    private void endWaitingRelease(int keyCode) {
        DownKey key = downKeys.remove(keyCode);
        if (key == null) {
            return;
        }
        key.believeNoRelease();
        if (key.holds && downKeys.values().stream().noneMatch(other -> other.holds && other.button == key.button)) {
            buttons.release(key.button);
        }
    }
}
