package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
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

    void repaint();

    /** Where the AI's «Presentar» panel covers this canvas, in its logical pixels; empty when it does not. */
    Optional<Rectangle> presentPanelArea();
}
