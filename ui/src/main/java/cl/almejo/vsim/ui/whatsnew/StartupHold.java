package cl.almejo.vsim.ui.whatsnew;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Keeps the start's popups (the bubbles of «Qué hay de nuevo», the tip of the day) back while the start asks its own
 * question (the recovery of copies), opens its documents and tells what did not open: they must not compete with those
 * dialogs, nor show over a window that is about to close. Every start holds, until the last of them is closed.
 * Never held, it changes nothing. EDT only.
 */
public final class StartupHold {

    private static final Logger LOGGER = LoggerFactory.getLogger(StartupHold.class);

    private boolean held;
    private boolean openedFiles;
    private final List<Runnable> waiting = new ArrayList<>();

    /** From now on, what waits in {@link #whenReleased} waits for {@link #release}. */
    public void hold() {
        held = true;
    }

    /** The start is done: everything that waited runs, in the order it asked. */
    public void release() {
        held = false;
        List<Runnable> toRun = List.copyOf(waiting);
        waiting.clear();
        for (Runnable action : toRun) {
            try {
                action.run();
            } catch (RuntimeException exception) {
                LOGGER.warn("A popup that waited for the start failed", exception);
            }
        }
    }

    /** The start opened files (the command line, the system): the tutorial leaves a new user's start alone. */
    public void openedFiles() {
        openedFiles = true;
    }

    /** Whether the start opened files ({@link #openedFiles}). */
    public boolean startOpenedFiles() {
        return openedFiles;
    }

    /** {@code action} runs now, or at the release when the start is holding. */
    public void whenReleased(Runnable action) {
        Objects.requireNonNull(action, "action");
        if (held) {
            waiting.add(action);
        } else {
            action.run();
        }
    }
}
