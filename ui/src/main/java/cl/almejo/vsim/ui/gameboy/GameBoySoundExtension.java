package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.sound.PcmSink;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Gives every editor view the «Sonido Game Boy»'s rows in «Propiedades» (scopes, listening controls, registers) and
 * makes the document play its sound while one of the view's canvases is on screen, which is what «only the active tab's
 * circuit plays» means.
 */
public final class GameBoySoundExtension implements EditorExtension {

    private final PcmSink sink;

    public GameBoySoundExtension(PcmSink sink) {
        this.sink = Objects.requireNonNull(sink, "sink");
    }

    @Override
    public Runnable install(EditorView view) {
        GameBoySoundHearing hearing = new GameBoySoundHearing(view.openDocument(), sink);
        Set<CircuitCanvas> showing = new HashSet<>();
        Runnable panes = view.forEachPane(canvas -> watch(canvas, showing, hearing));
        Runnable rows = view.labelFeatures().properties().addComponentRows(new GameBoySoundRows(view.openDocument(),
                () -> view.services().appearance().scheme(), OpenDocument::latestSnapshot));
        return () -> {
            rows.run();
            panes.run();
            hearing.dispose();
        };
    }

    /** The document is heard while any of the view's canvases is showing. */
    private static Runnable watch(CircuitCanvas canvas, Set<CircuitCanvas> showing, GameBoySoundHearing hearing) {
        HierarchyListener listener = event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                update(canvas, showing, hearing);
            }
        };
        canvas.addHierarchyListener(listener);
        update(canvas, showing, hearing);
        return () -> {
            canvas.removeHierarchyListener(listener);
            showing.remove(canvas);
            hearing.hear(!showing.isEmpty());
        };
    }

    private static void update(CircuitCanvas canvas, Set<CircuitCanvas> showing, GameBoySoundHearing hearing) {
        if (canvas.isShowing()) {
            showing.add(canvas);
        } else {
            showing.remove(canvas);
        }
        hearing.hear(!showing.isEmpty());
    }
}
