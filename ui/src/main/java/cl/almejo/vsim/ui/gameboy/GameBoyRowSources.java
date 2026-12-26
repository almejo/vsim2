package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.ColorScheme;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Where the Game Boy parts' rows in Propiedades read from: the document (for a part's label), the colours in use each
 * time something is painted, and the simulation's state to show (a fixed one in a test). {@code block} takes from a
 * part's state the one the rows show: the whole of it for a loose part, the state of one of its blocks for a part that
 * has several inside (a «DMG-CPU»).
 */
public record GameBoyRowSources(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                         Function<OpenDocument, SimulationSnapshot> snapshots, UnaryOperator<VisibleState> block) {

    /** Refuses a missing source. */
    public GameBoyRowSources {
        Objects.requireNonNull(openDocument, "openDocument");
        Objects.requireNonNull(scheme, "scheme");
        Objects.requireNonNull(snapshots, "snapshots");
        Objects.requireNonNull(block, "block");
    }

    /** Sources for rows that show the part's own state. */
    public GameBoyRowSources(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                             Function<OpenDocument, SimulationSnapshot> snapshots) {
        this(openDocument, scheme, snapshots, UnaryOperator.identity());
    }

    /**
     * The same sources for the rows of one block, whose state {@code ofTheBlock} takes out of the part's.
     */
    GameBoyRowSources showing(UnaryOperator<VisibleState> ofTheBlock) {
        return new GameBoyRowSources(openDocument, scheme, snapshots, ofTheBlock);
    }

    /**
     * How a part's face is shown in Propiedades.
     *
     * @param name      the view's name, for tests
     * @param size      the contents at 100 %
     * @param painting  paints a state in a scheme's colours
     * @param keyPrefix the start of the keys of the accessible name's formats
     * @param summary   a state in one line, for the accessible name
     */
    public record Face(String name, Dimension size, Painting painting, String keyPrefix,
                       Function<VisibleState, String> summary) {
    }

    /** Paints a part's state. */
    @FunctionalInterface
    public interface Painting {
        void paint(Graphics2D graphics, VisibleState state, ColorScheme scheme);
    }

    /** The view of {@code component} as {@code face} says, drawn again with the latest state while it is on screen. */
    public GameBoyInspectorFaceView viewOf(Component component, Face face) {
        ElementId componentId = component.id();
        return new GameBoyInspectorFaceView(face.name(), face.size(),
                painter -> face.painting().paint(painter, stateOf(componentId), colors()),
                () -> GameBoyInspectorFaceView.accessibleName(openDocument, componentId, component.typeId(),
                        face.keyPrefix(), face.summary().apply(stateOf(componentId))));
    }

    /** The colours in use now. */
    public ColorScheme colors() {
        return scheme.get();
    }

    /**
     * What the rows show of part {@code componentId} in the latest snapshot ({@link VisibleState#NONE} when nobody
     * simulates it).
     */
    public VisibleState stateOf(ElementId componentId) {
        return block.apply(snapshots.apply(openDocument).componentState(componentId.value()));
    }
}
