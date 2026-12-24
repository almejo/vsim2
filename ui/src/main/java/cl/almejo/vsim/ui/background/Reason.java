package cl.almejo.vsim.ui.background;

/**
 * Why an open circuit simulates now, apart from the user keeping it going and the preference
 * ({@link BackgroundCircuits}).
 */
public enum Reason {
    /** One of its tabs is the front one of a window or a split pane, focused or not, minimized or not. */
    IN_VIEW,
    /** One of its floating Terminal windows is open. */
    TERMINAL_WINDOW,
    /** The AI works on it. */
    AI
}
