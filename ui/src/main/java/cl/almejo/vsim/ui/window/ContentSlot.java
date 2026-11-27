package cl.almejo.vsim.ui.window;

import cl.almejo.vsim.ui.app.Listeners;

import javax.swing.JComponent;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * What the content a view shows instead of its circuit panes (a machine's diagram) offers to a feature of the window
 * (the find bar, the lens, the exports), whatever order the two were installed in: the content {@link #provide}s it
 * once and a feature {@link #watch}es the slot, hearing the current offer at once and each change. One slot per view
 * and kind of offer, kept on the view itself. EDT only.
 *
 * @param <T> the kind of offer (an interface of the feature that uses it)
 */
public final class ContentSlot<T> {

    private final Listeners<Consumer<Optional<T>>> watchers = new Listeners<>();
    private Optional<T> current = Optional.empty();

    private ContentSlot() {
    }

    /** The slot of {@code view} for offers of {@code type}; made on the first ask. */
    @SuppressWarnings("unchecked")
    public static <T> ContentSlot<T> of(JComponent view, Class<T> type) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(type, "type");
        if (view.getClientProperty(type) instanceof ContentSlot<?> existing) {
            return (ContentSlot<T>) existing;
        }
        ContentSlot<T> created = new ContentSlot<>();
        view.putClientProperty(type, created);
        return created;
    }

    /** Offers {@code offer} until the returned runnable runs (which takes back only this offer). */
    public Runnable provide(T offer) {
        Objects.requireNonNull(offer, "offer");
        Optional<T> offered = Optional.of(offer);
        change(offered);
        return () -> {
            if (current.equals(offered)) {
                change(Optional.empty());
            }
        };
    }

    /** The offer now, if any. */
    public Optional<T> current() {
        return current;
    }

    /** Tells {@code watcher} the offer now and after each change; the returned runnable stops it. */
    public Runnable watch(Consumer<Optional<T>> watcher) {
        Runnable stop = watchers.add(watcher);
        watcher.accept(current);
        return stop;
    }

    private void change(Optional<T> offer) {
        current = offer;
        watchers.fire(watcher -> watcher.accept(offer));
    }
}
