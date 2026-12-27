package cl.almejo.vsim.ui.gamepad.controller;

import java.util.ArrayList;
import java.util.List;

/** Controllers whose buttons a test presses by hand. */
final class FakeControllers implements Controllers {

    private final List<Listener> listeners = new ArrayList<>();

    @Override
    public Runnable listen(Listener listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    Listener listener() {
        return listeners.getFirst();
    }

    int listeners() {
        return listeners.size();
    }
}
