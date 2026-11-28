package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;

import java.util.List;
import java.util.Optional;

/**
 * A {@link MapContent} that works out its {@link MapSnapshot} lazily, again only when its source changed: every
 * reader first asks the subclass whether something changed, so a repaint never walks the elements. Each rebuild
 * grows {@link #revision()}, which the picture's cache keys on. EDT only.
 */
public abstract class RebuiltMapContent implements MapContent {

    private MapSnapshot snapshot = MapSnapshot.EMPTY;
    private long generation;

    /**
     * The snapshot of the source as it is now when it changed since the last call; empty when it did not (the caller
     * keeps what it has). Remembers what it saw, so the next call compares with it.
     */
    protected abstract Optional<MapSnapshot> rebuiltIfChanged();

    /** Grows with every rebuild, so two different sources tell apart even when their own revisions are equal. */
    @Override
    public final long revision() {
        refresh();
        return generation;
    }

    @Override
    public final List<MapItem> items() {
        refresh();
        return snapshot.items();
    }

    @Override
    public final List<MapLine> lines() {
        refresh();
        return snapshot.lines();
    }

    @Override
    public final Optional<Bounds> extent() {
        refresh();
        return snapshot.extent();
    }

    private void refresh() {
        rebuiltIfChanged().ifPresent(rebuilt -> {
            snapshot = rebuilt;
            generation++;
        });
    }
}
