package cl.almejo.vsim.ui.pixels;

import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Gives every editor view what the Pantalla de píxeles needs besides its drawing: the tooltips of a pixel and of the
 * mark of the points outside, on every pane, and the swatches of its own palette in Propiedades. This is the one place
 * where {@link PixelScreenToolTips} meets the canvas.
 */
public final class PixelScreenExtension implements EditorExtension {

    private final Function<OpenDocument, SimulationSnapshot> snapshots;

    public PixelScreenExtension() {
        this(OpenDocument::latestSnapshot);
    }

    /** {@code snapshots} gives the simulation's state to read the pixels from (a fixed one in a test). */
    public PixelScreenExtension(Function<OpenDocument, SimulationSnapshot> snapshots) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
    }

    @Override
    public Runnable install(EditorView view) {
        OpenDocument document = view.openDocument();
        List<Runnable> removers = new ArrayList<>();
        removers.add(view.labelFeatures().properties().addComponentRows(new PixelScreenRows(document)));
        removers.add(view.forEachPane(pane -> pane.addToolTipOverride(gridPoint -> PixelScreenToolTips.at(
                document.document(), document.registry(), snapshots.apply(document), gridPoint,
                pane.viewport().pixelsPerUnit()))));
        return () -> removers.reversed().forEach(Runnable::run);
    }
}
