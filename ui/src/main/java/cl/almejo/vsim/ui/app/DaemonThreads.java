package cl.almejo.vsim.ui.app;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;

/** The background threads the editor's work runs on, off the EDT. */
public final class DaemonThreads {

    private DaemonThreads() {
    }

    /** One daemon thread named {@code name}: it never keeps the application from closing. */
    public static ExecutorService single(String name) {
        return Executors.newSingleThreadExecutor(named(name));
    }

    /** As {@link #single}, for work that is repeated. */
    public static ScheduledExecutorService scheduled(String name) {
        return Executors.newSingleThreadScheduledExecutor(named(name));
    }

    /** As many daemon threads named {@code name} as tasks there are at once: for the ones that wait for a device. */
    public static ExecutorService asNeeded(String name) {
        return Executors.newCachedThreadPool(named(name));
    }

    private static ThreadFactory named(String name) {
        return Thread.ofPlatform().name(name).daemon().factory();
    }
}
