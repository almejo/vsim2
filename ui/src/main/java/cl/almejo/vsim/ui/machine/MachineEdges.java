package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.canvas.WheelNavigation;
import cl.almejo.vsim.ui.canvas.edges.EdgeController;
import cl.almejo.vsim.ui.canvas.edges.EdgeHandle;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;

import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.util.List;
import java.util.Optional;

/**
 * The edge handles of a machine's diagram (the arrows and the map of the minimap): the same {@link EdgeController} the
 * circuit's panes use, fed with the diagram's mouse events before anything else. Each method answers whether a handle
 * took the event, and then the diagram's own mouse handling (the pan, the tools) must not see it. Handles live in
 * screen pixels, so the view's zoom and pan never touch them. EDT only.
 */
final class MachineEdges {

    private final MachineCanvas canvas;
    private final EdgeController controller;
    private boolean cursorShown;

    MachineEdges(MachineCanvas canvas) {
        this.canvas = canvas;
        this.controller = new EdgeController(canvas::getSize);
    }

    Runnable add(EdgeHandle handle) {
        Runnable remover = controller.add(handle);
        return () -> {
            remover.run();
            canvas.repaint();
        };
    }

    List<EdgeHandle> handles() {
        return controller.handles();
    }

    /** A press, a release, a click or the pointer leaving; true when a handle took it. */
    boolean mouse(MouseEvent event) {
        if (WheelNavigation.isExtraButton(event)) { // a touchpad's sideways swipe: never an edge's
            return false;
        }
        CanvasMouseEvent converted = convert(event);
        switch (event.getID()) {
            case MouseEvent.MOUSE_PRESSED:
                boolean pressed = controller.press(converted);
                canvas.repaint();
                return pressed;
            case MouseEvent.MOUSE_RELEASED:
                boolean released = controller.release(converted);
                canvas.repaint();
                return released;
            case MouseEvent.MOUSE_CLICKED: // the click that follows a press the handle took
                return controller.handleAt(converted).isPresent();
            case MouseEvent.MOUSE_EXITED:
                if (controller.clearHover()) {
                    canvas.repaint();
                }
                return false;
            default:
                return false;
        }
    }

    /** A drag that belongs to an edge press, or the pointer moving over a handle; true when a handle took it. */
    boolean motion(MouseEvent event) {
        CanvasMouseEvent converted = convert(event);
        if (event.getID() == MouseEvent.MOUSE_DRAGGED) {
            boolean dragged = controller.drag(converted);
            canvas.repaint();
            return dragged;
        }
        if (controller.hover(converted)) {
            canvas.repaint();
        }
        Optional<Cursor> cursor = controller.cursor();
        if (cursor.isPresent()) {
            canvas.setCursor(cursor.get());
            cursorShown = true;
            // the handle's tooltip follows; the tools never see the move
            ToolTipManager.sharedInstance().mouseMoved(event);
            return true;
        }
        if (cursorShown) {
            cursorShown = false;
            canvas.setCursor(Cursor.getDefaultCursor()); // the tool shows its own on this very move
        }
        return false;
    }

    /** A wheel turn over a handle that takes it (the map zooms there); true when one did. */
    boolean wheel(MouseWheelEvent event) {
        return controller.wheel(convert(event), event.getPreciseWheelRotation());
    }

    /** What the handle under the pointer says; empty over none. */
    Optional<String> tooltip(MouseEvent event) {
        return controller.tooltip(convert(event));
    }

    /** Paints the handles over the diagram; the ones that are not for captures stay out while {@code capturing}. */
    void paint(Graphics2D screen, boolean capturing) {
        screen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        screen.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        controller.paint(screen, capturing);
    }

    private CanvasMouseEvent convert(MouseEvent event) {
        int button = SwingUtilities.isRightMouseButton(event) ? CanvasMouseEvent.SECONDARY
                : SwingUtilities.isMiddleMouseButton(event) ? CanvasMouseEvent.MIDDLE : CanvasMouseEvent.PRIMARY;
        return new CanvasMouseEvent(canvas.viewport().screenToGrid(event.getX(), event.getY()),
                canvas.viewport().snap(event.getX(), event.getY()), new Point2D.Double(event.getX(), event.getY()),
                button, event.isShiftDown(), event.isControlDown(), event.isAltDown(), event.getClickCount());
    }
}
