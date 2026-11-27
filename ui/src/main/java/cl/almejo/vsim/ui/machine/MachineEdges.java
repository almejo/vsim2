package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.canvas.CanvasMouseEvents;
import cl.almejo.vsim.ui.canvas.WheelNavigation;
import cl.almejo.vsim.ui.canvas.edges.EdgeController;
import cl.almejo.vsim.ui.canvas.edges.EdgeHandle;
import cl.almejo.vsim.ui.canvas.edges.ToolPointerGate;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;

import javax.swing.ToolTipManager;
import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The edge handles of a machine's diagram (the arrows and the map of the minimap): the same {@link EdgeController} the
 * circuit's panes use, fed with the diagram's mouse events before anything else. Each method answers whether a handle
 * took the event, and then the diagram's own mouse handling (the pan, the tools) must not see it; when the pointer
 * moves onto a handle the tools are told once that it left them ({@link ToolPointerGate}), as on a circuit's pane.
 * Handles live in screen pixels, so the view's zoom and pan never touch them. EDT only.
 */
final class MachineEdges {

    private final MachineCanvas canvas;
    private final Consumer<MouseEvent> tools;
    private final EdgeController controller;
    private final ToolPointerGate toolGate = new ToolPointerGate();
    private boolean cursorShown;

    /**
     * @param canvas the diagram
     * @param tools  hands a mouse event to the diagram's own listeners (the pan, the tools), past the handles
     */
    MachineEdges(MachineCanvas canvas, Consumer<MouseEvent> tools) {
        this.canvas = Objects.requireNonNull(canvas, "canvas");
        this.tools = Objects.requireNonNull(tools, "tools");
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
        return switch (event.getID()) {
            case MouseEvent.MOUSE_PRESSED -> repaintIf(controller.press(converted));
            case MouseEvent.MOUSE_RELEASED -> repaintIf(controller.release(converted));
            // the click that follows a press the handle took
            case MouseEvent.MOUSE_CLICKED -> controller.handleAt(converted).isPresent();
            case MouseEvent.MOUSE_EXITED -> {
                toolGate.pointerLeft();
                repaintIf(controller.clearHover());
                yield false;
            }
            default -> false;
        };
    }

    /** Repaints the diagram when a handle took the event (its look changed); answers {@code taken}. */
    private boolean repaintIf(boolean taken) {
        if (taken) {
            canvas.repaint();
        }
        return taken;
    }

    /** Escape: cancels a running gesture of a handle (a drag of the map); true when there was one. */
    boolean cancel() {
        return repaintIf(controller.cancel());
    }

    /** A drag that belongs to an edge press, or the pointer moving over a handle; true when a handle took it. */
    boolean motion(MouseEvent event) {
        CanvasMouseEvent converted = convert(event);
        if (event.getID() == MouseEvent.MOUSE_DRAGGED) {
            return repaintIf(controller.drag(converted));
        }
        repaintIf(controller.hover(converted));
        toolGate.pointerMoved(controller.hovering(), () -> tools.accept(exitedAt(event)), () -> { });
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
        return CanvasMouseEvents.of(canvas.viewport(), event);
    }

    /** The «pointer exited» the tools get when it moves onto a handle: a ghost or a hover ring must not stay. */
    private MouseEvent exitedAt(MouseEvent moved) {
        return new MouseEvent(canvas, MouseEvent.MOUSE_EXITED, moved.getWhen(), moved.getModifiersEx(), moved.getX(),
                moved.getY(), 0, false);
    }
}
