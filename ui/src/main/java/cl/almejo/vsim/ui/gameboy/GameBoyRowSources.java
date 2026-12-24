package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.ColorScheme;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Where the Game Boy parts' rows in Propiedades read from: the document (for a part's label), the colours in use each
 * time something is painted, and the simulation's state to show (a fixed one in a test).
 */
public record GameBoyRowSources(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                         Function<OpenDocument, SimulationSnapshot> snapshots) {

    /** Refuses a missing source. */
    public GameBoyRowSources {
        Objects.requireNonNull(openDocument, "openDocument");
        Objects.requireNonNull(scheme, "scheme");
        Objects.requireNonNull(snapshots, "snapshots");
    }

    /** The colours in use now. */
    public ColorScheme colors() {
        return scheme.get();
    }

    /** Part {@code componentId}'s state in the latest snapshot ({@link VisibleState#NONE} when nobody simulates it). */
    public VisibleState stateOf(ElementId componentId) {
        return snapshots.apply(openDocument).componentState(componentId.value());
    }
}
