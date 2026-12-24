package cl.almejo.vsim.ui.background;

import java.util.function.Supplier;

/** A reason that comes when something is shown and goes when it is hidden, however many times each is told. */
final class ViewReason {

    private static final Runnable NOTHING = () -> {
    };

    private final Supplier<Runnable> give;
    private Runnable takeBack = NOTHING;
    private boolean shown;

    ViewReason(Supplier<Runnable> give) {
        this.give = give;
    }

    void setShown(boolean now) {
        if (now == shown) {
            return;
        }
        shown = now;
        if (now) {
            takeBack = give.get();
        } else {
            takeBack.run();
            takeBack = NOTHING;
        }
    }
}
