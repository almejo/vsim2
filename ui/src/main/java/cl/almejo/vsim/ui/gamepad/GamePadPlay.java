package cl.almejo.vsim.ui.gamepad;

import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.ui.app.Delay;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.terminal.KeyboardCapture;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Objects;
import java.util.Optional;

/**
 * Playing with a «Control de juego» in one editor window: while it has the keyboard ({@link KeyboardCapture}) the keys
 * hold its buttons ({@link GamePadKeys}) and no other plain key reaches the canvas; Ctrl, Alt and ⌘ shortcuts and the F
 * keys stay the application's. Esc, and everything that ends the capture (the focus or the tool going elsewhere, a
 * click on something else, the part or the window going away), lets go of every button the keys hold. Playing is never
 * an edit of the document. EDT only.
 */
public final class GamePadPlay {

    private static final int COMMAND_MODIFIERS = InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK
            | InputEvent.META_DOWN_MASK | InputEvent.ALT_GRAPH_DOWN_MASK;

    private final KeyboardCapture capture;
    private final OpenDocument openDocument;
    private final GamePadKeys keys;
    private final Runnable stopListening;
    /** The control that has the keyboard, if any. */
    private Optional<ElementId> playing = Optional.empty();
    /** The last press was the control's, so the character it types is too. */
    private boolean tookLastPress;

    /** The keys of a window on {@code openDocument} whose keyboard {@code capture} gives. */
    public GamePadPlay(KeyboardCapture capture, OpenDocument openDocument) {
        this.capture = Objects.requireNonNull(capture, "capture");
        this.openDocument = Objects.requireNonNull(openDocument, "openDocument");
        this.keys = new GamePadKeys(new HeldKeys(), Delay.swing());
        this.stopListening = capture.addListener(this::captureChanged);
    }

    /** How a release waits to be believed (tests let the time pass by hand). */
    void useDelay(Delay delay) {
        keys.useDelay(delay);
    }

    /** How the system repeats a held key (tests try each one on any system). */
    void useRepetition(GamePadKeys.Repetition repetition) {
        keys.useRepetition(repetition);
    }

    /** Whether a control has the window's keyboard. */
    public boolean isPlaying() {
        return playing.isPresent();
    }

    /** A key pressed on a pane: true when it was the control's, so the canvas consumes it and no binding runs. */
    public boolean keyPressed(KeyEvent event) {
        tookLastPress = takesPress(event);
        return tookLastPress;
    }

    /** A character typed on a pane: the control's when its press was, and nobody's while playing. */
    public boolean keyTyped() {
        return tookLastPress || isPlaying();
    }

    /** A key released on a pane: true when it was down for the control. */
    public boolean keyReleased(KeyEvent event) {
        return keys.released(event.getKeyCode(), event.getWhen());
    }

    /**
     * The focus went to another window or component: every button is let go, and a key still down when it returns does
     * nothing until it is released.
     */
    public void focusLost() {
        keys.focusLost();
    }

    /** The focus is back on a pane. */
    public void focusReturned() {
        keys.focusReturned();
    }

    /** The user was taken elsewhere (another tab, the AI started a task): the control gives back the keyboard. */
    public void takenAway() {
        if (isPlaying()) {
            capture.release();
        }
    }

    /** The window closes: nothing stays held. */
    public void dispose() {
        stopListening.run();
        playing = Optional.empty();
        keys.forget();
    }

    private boolean takesPress(KeyEvent event) {
        int keyCode = event.getKeyCode();
        if (keys.isRepetition(keyCode, event.getWhen())) {
            keys.stillDown(keyCode);
            return true; // with any modifier, and after playing too: a held X and then Ctrl is not «Cortar»
        }
        keys.wentUp(keyCode); // this is a new press, whoever takes it
        if (!isPlaying() || isApplicationKey(event)) {
            return false;
        }
        if (keyCode == KeyEvent.VK_ESCAPE) {
            openDocument.releaseWholeGamePad(playing.get()); // the mouse's hold too
            capture.release();
            return true;
        }
        keys.pressed(keyCode, event.getWhen());
        return true;
    }

    /**
     * The modifiers alone, the F keys, and any key with a command modifier but the arrows, which never move the
     * selection while playing.
     */
    private static boolean isApplicationKey(KeyEvent event) {
        int keyCode = event.getKeyCode();
        if (keyCode >= KeyEvent.VK_F1 && keyCode <= KeyEvent.VK_F12) {
            return true;
        }
        return switch (keyCode) {
            case KeyEvent.VK_SHIFT, KeyEvent.VK_CONTROL, KeyEvent.VK_ALT, KeyEvent.VK_META, KeyEvent.VK_ALT_GRAPH ->
                    true;
            default -> (event.getModifiersEx() & COMMAND_MODIFIERS) != 0 && !GamePadKeys.isArrow(keyCode);
        };
    }

    /** The keyboard went to a part or came back: what the keys held on the control that had it is let go. */
    private void captureChanged() {
        Optional<ElementId> now = capture.captured().map(ElementId::new).filter(this::isGamePad);
        if (!now.equals(playing)) {
            keys.releaseAll();
            playing = now;
        }
    }

    private boolean isGamePad(ElementId id) {
        return openDocument.document().component(id).filter(GamePadMouse::isGamePad).isPresent();
    }

    /** The keys of this window as one hand on the control being played. */
    private final class HeldKeys implements GamePadKeys.Buttons {

        @Override
        public void press(int button) {
            playing.ifPresent(pad -> openDocument.pressGamePad(pad, this, button));
        }

        @Override
        public void release(int button) {
            openDocument.releaseGamePad(this, button);
        }

        @Override
        public void releaseAll() {
            openDocument.releaseGamePads(this);
        }
    }
}
