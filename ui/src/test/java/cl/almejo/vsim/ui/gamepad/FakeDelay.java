package cl.almejo.vsim.ui.gamepad;

import cl.almejo.vsim.ui.app.Delay;

import java.util.ArrayList;
import java.util.List;

/** A delay the test lets pass by hand: what was asked for runs on {@link #pass()}, unless it was stopped before. */
final class FakeDelay implements Delay {

    private final List<Runnable> waiting = new ArrayList<>();

    @Override
    public Runnable after(int milliseconds, Runnable task) {
        waiting.add(task);
        return () -> waiting.remove(task);
    }

    /** The time goes by with no other event: everything still waiting runs. */
    void pass() {
        List<Runnable> due = List.copyOf(waiting);
        waiting.clear();
        due.forEach(Runnable::run);
    }

    int waitingCount() {
        return waiting.size();
    }
}
