package cl.almejo.vsim.ui.canvas.edges;

import cl.almejo.vsim.ui.tools.CanvasMouseEvent;

import java.awt.geom.Point2D;
import java.util.Objects;
import java.util.function.Predicate;

/** The two gestures most handles need: a click that acts on release over its target, and none at all. */
public final class EdgeGestures {

    /** A press that starts nothing more: the handle acted on the press itself, or the press hit nothing. */
    public static final EdgeGesture NONE = new EdgeGesture() {
        @Override
        public void drag(CanvasMouseEvent event) {
            // takes no drag
        }

        @Override
        public void release(CanvasMouseEvent event) {
            // nothing follows the press
        }

        @Override
        public void cancel() {
            // nothing started
        }
    };

    private EdgeGestures() {
    }

    /**
     * A press that takes clicks only: {@code action} runs on release when the pointer is then still on the target
     * ({@code stillOver} answers for a screen point), so a press dragged off the target cancels itself.
     */
    public static EdgeGesture click(Predicate<Point2D> stillOver, Runnable action) {
        Objects.requireNonNull(stillOver, "stillOver");
        Objects.requireNonNull(action, "action");
        return new EdgeGesture() {
            @Override
            public void drag(CanvasMouseEvent event) {
                // a click takes no drag
            }

            @Override
            public void release(CanvasMouseEvent event) {
                if (stillOver.test(event.screenPosition())) {
                    action.run();
                }
            }

            @Override
            public void cancel() {
                // nothing started: the action waits for the release
            }
        };
    }
}
