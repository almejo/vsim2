package cl.almejo.vsim.ui.gamepad;

import cl.almejo.vsim.core.component.standard.GamePadTypes;
import cl.almejo.vsim.ui.app.Delay;

import java.awt.event.KeyEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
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
 * The same when the focus goes away and returns, but the release may have gone to another window: on Linux a press with
 * no release before it is then a new one; on Windows and macOS, where a repetition has no release, it is one only for
 * {@link #RETURN_MILLISECONDS} after the return.
 *
 * <p>EDT only.
 */
public final class GamePadKeys {

    /**
     * The longest time between the release and the press of one repetition, by the times of the events. X11 gives both
     * the same time; nobody lets go of a key and presses it again this fast.
     */
    static final int REPETITION_MILLISECONDS = 10;

    /**
     * How long after the focus returns a key that was down may still show, on Windows and macOS, that it never went up:
     * more than one repetition at their usual speed (33 and 90 ms), too short for a hand that comes back and types.
     */
    static final int RETURN_MILLISECONDS = 150;

    /** The button each key holds. */
    private static final Map<Integer, Integer> BUTTONS = Map.ofEntries(
            Map.entry(KeyEvent.VK_RIGHT, GamePadTypes.RIGHT), Map.entry(KeyEvent.VK_KP_RIGHT, GamePadTypes.RIGHT),
            Map.entry(KeyEvent.VK_LEFT, GamePadTypes.LEFT), Map.entry(KeyEvent.VK_KP_LEFT, GamePadTypes.LEFT),
            Map.entry(KeyEvent.VK_UP, GamePadTypes.UP), Map.entry(KeyEvent.VK_KP_UP, GamePadTypes.UP),
            Map.entry(KeyEvent.VK_DOWN, GamePadTypes.DOWN), Map.entry(KeyEvent.VK_KP_DOWN, GamePadTypes.DOWN),
            Map.entry(KeyEvent.VK_X, GamePadTypes.A), Map.entry(KeyEvent.VK_Z, GamePadTypes.B),
            Map.entry(KeyEvent.VK_BACK_SPACE, GamePadTypes.SELECT),
            Map.entry(KeyEvent.VK_ENTER, GamePadTypes.START));

    /** How the system repeats a key held down. */
    enum Repetition {
        /** Linux: a release and a press at the same instant. */
        RELEASES_AND_PRESSES,
        /** Windows and macOS: one press after another, so a repetition and a key pressed anew look the same. */
        PRESSES_ONLY;

        /** The repetition of the system this Java runs on. */
        static Repetition current() {
            String system = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            return system.startsWith("windows") || system.startsWith("mac") ? PRESSES_ONLY : RELEASES_AND_PRESSES;
        }
    }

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
        /** The focus went elsewhere with the key down: it may have gone up there, and nothing said so. */
        private boolean unattended;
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
    private Repetition repetition = Repetition.current();
    private Runnable stopWaitingForRepetitions = () -> { };

    GamePadKeys(Buttons buttons, Delay delay) {
        this.buttons = Objects.requireNonNull(buttons, "buttons");
        this.delay = Objects.requireNonNull(delay, "delay");
    }

    void useDelay(Delay newDelay) {
        delay = Objects.requireNonNull(newDelay, "newDelay");
    }

    void useRepetition(Repetition newRepetition) {
        repetition = Objects.requireNonNull(newRepetition, "newRepetition");
    }

    /** The button {@code keyCode} holds; empty for any other key. */
    static OptionalInt buttonOf(int keyCode) {
        Integer button = BUTTONS.get(keyCode);
        return button == null ? OptionalInt.empty() : OptionalInt.of(button);
    }

    static boolean isArrow(int keyCode) {
        OptionalInt button = buttonOf(keyCode);
        return button.isPresent() && GamePadTypes.isArrow(button.getAsInt());
    }

    /**
     * Key {@code keyCode} was pressed at {@code when} (the event's time): its button is held, unless the key was down
     * already.
     */
    void pressed(int keyCode, long when) {
        OptionalInt button = buttonOf(keyCode);
        if (button.isEmpty()) {
            return;
        }
        if (isRepetition(keyCode, when)) {
            stillDown(keyCode);
            return;
        }
        wentUp(keyCode);
        downKeys.put(keyCode, new DownKey(button.getAsInt()));
        buttons.press(button.getAsInt());
    }

    /**
     * Whether the press of {@code keyCode} at {@code when} is only the repetition of a key that never went up. It only
     * asks: who finds that it is says so with {@link #stillDown}.
     */
    boolean isRepetition(int keyCode, long when) {
        DownKey key = downKeys.get(keyCode);
        if (key == null) {
            return false;
        }
        return key.releaseWaits ? when - key.releasedAt <= REPETITION_MILLISECONDS
                : !key.unattended || repetition == Repetition.PRESSES_ONLY;
    }

    /** A repetition of {@code keyCode} came: it never went up, and a release of it that waits was none. */
    void stillDown(int keyCode) {
        DownKey key = downKeys.get(keyCode);
        if (key != null) {
            key.unattended = false;
            key.believeNoRelease();
        }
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
        key.stopWaiting = delay.after(REPETITION_MILLISECONDS, () -> wentUp(keyCode));
        return true;
    }

    /** Lets go of every button; the keys still down do not press again until they are released. */
    void releaseAll() {
        downKeys.values().forEach(key -> key.holds = false);
        buttons.releaseAll();
    }

    /**
     * The focus went elsewhere: lets go of every button. The keys still down are remembered, holding nothing, so that
     * their repetition after the return is not taken for new presses.
     */
    void focusLost() {
        stopWaitingForRepetitions.run();
        for (DownKey key : downKeys.values()) {
            key.believeNoRelease();
            key.unattended = true;
        }
        releaseAll();
    }

    /** The focus is back: where a repetition has no release, the keys that stay silent a moment had gone up. */
    void focusReturned() {
        stopWaitingForRepetitions.run();
        if (repetition == Repetition.PRESSES_ONLY && downKeys.values().stream().anyMatch(key -> key.unattended)) {
            stopWaitingForRepetitions = delay.after(RETURN_MILLISECONDS,
                    () -> downKeys.values().removeIf(key -> key.unattended));
        }
    }

    /** Lets go of every button and of the keys: nothing more will be heard of them. */
    void forget() {
        stopWaitingForRepetitions.run();
        List.copyOf(downKeys.values()).forEach(DownKey::believeNoRelease);
        downKeys.clear();
        buttons.releaseAll();
    }

    /** Key {@code keyCode} did go up, if it was down: its button too, unless another key holds it. */
    void wentUp(int keyCode) {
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
