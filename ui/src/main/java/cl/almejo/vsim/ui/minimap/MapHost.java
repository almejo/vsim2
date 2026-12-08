package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.ui.canvas.ViewState;
import cl.almejo.vsim.ui.canvas.Viewport;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.List;
import java.util.Optional;

/**
 * The canvas the map and the arrows live on: a circuit pane or a state machine's diagram. They read the view and the
 * content through it and move the view only through it, so the same widgets serve both canvases.
 */
public interface MapHost {

    Viewport viewport();

    /** The canvas's size in logical pixels. */
    Dimension size();

    MapContent content();

    /** The problems that have a place in this canvas, in grid units. */
    List<MapProblem> problems();

    /** Shows {@code bounds} with the canvas's animated travel (a click on an arrow or a jump on the map). */
    void travelTo(Bounds bounds);

    /**
     * Shows {@code state} at once, as a move by the user (the wheel over the map zooms there): its zoom, clamped, with
     * its centre in the middle of the canvas. A canvas with listeners on its zoom (the status bar) tells them.
     */
    default void show(ViewState state) {
        Dimension size = size();
        viewport().showAt(state.zoom(), state.centerX(), state.centerY(), size.width, size.height);
        repaint();
    }

    void repaint();

    /**
     * Whether the canvas's tool owns the pointer near the edges now: it places a piece from the palette or draws a
     * wire click by click. Then the arrows take no hover and no click, so the tool keeps its ghost and its clicks and
     * hovering near the edge scrolls the view. False by default.
     */
    default boolean toolOwnsThePointer() {
        return false;
    }

    /** Where the AI's «Presentar» panel covers this canvas, in its logical pixels; empty when it does not. */
    Optional<Rectangle> presentPanelArea();
}
