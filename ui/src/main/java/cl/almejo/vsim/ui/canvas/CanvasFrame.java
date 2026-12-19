package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.paint.ColorScheme;

import java.awt.Dimension;
import java.awt.geom.AffineTransform;

/**
 * Everything a pane painted, or would paint now, depends on: the circuit's frame ({@code state}, whose document was at
 * {@code revision}), the place of the sheet in the pane, the pane's size and its colours. Two frames that differ only
 * in their snapshot look the same but for the values ({@link #differsOnlyInValues}).
 */
record CanvasFrame(RenderState state, long revision, AffineTransform documentToScreen, Dimension size,
                   ColorScheme scheme) {

    /** The frame of {@code state} as its document is now. */
    static CanvasFrame of(RenderState state, Viewport viewport, Dimension size, ColorScheme scheme) {
        return new CanvasFrame(state, state.document().revision(), viewport.documentTransform(), size, scheme);
    }

    /** This frame with the values of {@code snapshot}. */
    CanvasFrame withSnapshot(SimulationSnapshot snapshot) {
        return new CanvasFrame(state.withSnapshot(snapshot), revision, documentToScreen, size, scheme);
    }

    /** Whether {@code other} has the same circuit at the same place of the same pane. */
    boolean hasTheSamePlaces(CanvasFrame other) {
        return state.document() == other.state.document() && revision == other.revision
                && state.netlist() == other.state.netlist() && documentToScreen.equals(other.documentToScreen)
                && size.equals(other.size);
    }

    /** Whether {@code other} looks the same but for what the snapshot says: values, states and lights. */
    boolean differsOnlyInValues(CanvasFrame other) {
        return hasTheSamePlaces(other) && scheme == other.scheme && state.looksLike(other.state);
    }
}
