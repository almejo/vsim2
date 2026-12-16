package cl.almejo.vsim.ui.canvas.edges;

import cl.almejo.vsim.ui.tools.CanvasMouseEvent;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Shape;

/**
 * Something at a canvas edge the pointer can grab (a ruler today, a split grip later), painted in screen coordinates
 * on top of everything (canvas-edges spec §1–§4). Sizes are logical Swing pixels.
 */
public interface EdgeHandle {

    /** Where the handle takes presses and shows its cursor, in logical canvas pixels. */
    Shape hitArea(Dimension canvasSize);

    /** The higher wins where two hit areas overlap. */
    int priority();

    Cursor cursor();

    /**
     * The cursor over {@code event}'s point, inside the hit area; {@link #cursor()} unless the handle shows different
     * ones in different places (a guide line: up-down for a horizontal guide, left-right for a vertical one).
     */
    default Cursor cursorAt(CanvasMouseEvent event) {
        return cursor();
    }

    /** The tooltip over the handle; empty for none (the default). */
    default String tooltip() {
        return "";
    }

    /**
     * The tooltip over {@code event}'s point, inside the hit area; {@link #tooltip()} unless the handle names different
     * things in different places (the minimap names the frame, part or problem under the pointer).
     */
    default String tooltipAt(CanvasMouseEvent event) {
        return tooltip();
    }

    /**
     * Whether captures show the handle (the AI's picture of the canvas, the window capture): true for the rulers and
     * the guides; false for the minimap and the edge arrows, which are only there to find one's way (minimapa spec §3).
     */
    default boolean shownInCaptures() {
        return true;
    }

    /**
     * Whether a press (or the pointer) at {@code event}, already inside the hit area, is this handle's: a guide line
     * under an element is not, nor one while another tool than the select tool is active. True by default.
     */
    default boolean claims(CanvasMouseEvent event) {
        return true;
    }

    /**
     * A right press on the handle (already claimed): a handle with a context menu shows it here. It starts no gesture,
     * and the press never reaches the tool. Nothing by default.
     */
    default void contextMenu(CanvasMouseEvent event) {
    }

    /**
     * A wheel turn of {@code rotation} steps (positive toward the user) with the pointer over the handle; true when the
     * handle took it (the minimap zooms the canvas at the map point), false to let the canvas scroll or zoom as usual.
     * False by default.
     */
    default boolean wheel(CanvasMouseEvent event, double rotation) {
        return false;
    }

    /**
     * The pointer moved (no button held) to {@code event}, inside the hit area: a handle that looks different over
     * different parts of itself (the edge arrows brighten the one under the pointer) notes where it is. True when its
     * look changed and the canvas must repaint; false by default, as the handle's own hover look is all there is.
     */
    default boolean hoverMoved(CanvasMouseEvent event) {
        return false;
    }

    /**
     * The pointer left the handle (to the canvas or off it): forget what {@link #hoverMoved} noted. Nothing by default.
     */
    default void hoverEnded() {
    }

    void paint(Graphics2D screenGraphics, Dimension canvasSize, boolean hovered);

    /** Starts the gesture a press on the handle begins; it owns the drag and the release until it ends. */
    EdgeGesture press(CanvasMouseEvent event);
}
