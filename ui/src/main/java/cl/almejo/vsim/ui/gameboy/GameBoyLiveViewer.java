package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.panels.RefreshWhileShown;

import javax.accessibility.AccessibleContext;
import javax.swing.JComponent;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * A viewer of the video's memories that follows the simulation while it is on screen but draws again only when what it
 * shows changed: each refresh reads a small key (the photos of the bytes it needs and the registers that matter) and
 * compares it with the last one; photos share their pages while nothing is written, so the comparison is cheap.
 */
abstract class GameBoyLiveViewer extends JComponent {

    private static final int REFRESH_MILLISECONDS = 200;

    private final transient Supplier<GameBoyVideoState> source;
    private final transient Supplier<ColorScheme> scheme;
    private transient Object lastKey;
    private int redraws;

    GameBoyLiveViewer(Supplier<GameBoyVideoState> source, Supplier<ColorScheme> scheme) {
        this.source = Objects.requireNonNull(source, "source");
        this.scheme = Objects.requireNonNull(scheme, "scheme");
        setOpaque(false);
    }

    /** Starts following the simulation; called by the constructor of the last subclass, once it can rebuild. */
    final void follow() {
        refresh();
        RefreshWhileShown.attach(this, REFRESH_MILLISECONDS, this::refresh);
    }

    /** What decides the picture: equal keys mean the same picture. */
    abstract Object keyOf(GameBoyVideoState state);

    /** Makes the picture (or the texts) of {@code state}; called only when the key changed. */
    abstract void rebuild(GameBoyVideoState state);

    /** Reads the state and, if what is shown changed, rebuilds and paints again. */
    final void refresh() {
        GameBoyVideoState state = source.get();
        Object key = keyOf(state);
        if (key.equals(lastKey)) {
            return;
        }
        lastKey = key;
        redraws++;
        rebuild(state);
        repaint();
    }

    /** How many times the picture was rebuilt, for tests. */
    final int redraws() {
        return redraws;
    }

    final GameBoyVideoState state() {
        return source.get();
    }

    /** The colours in use now (never kept). */
    final ColorScheme scheme() {
        return scheme.get();
    }

    final void accessibleName(String name) {
        getAccessibleContext().setAccessibleName(name);
    }

    @Override
    public AccessibleContext getAccessibleContext() {
        if (accessibleContext == null) {
            accessibleContext = new AccessibleJComponent() { };
        }
        return accessibleContext;
    }
}
