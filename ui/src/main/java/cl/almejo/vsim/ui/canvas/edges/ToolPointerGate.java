package cl.almejo.vsim.ui.canvas.edges;

/**
 * Whether a canvas's tool sees a pointer move, given the edge handles. Over a handle (a ruler, a guide the select tool
 * would grab, the map, an arrow) a press is the handle's, so for the tool the pointer is gone: it is told once, on the
 * move onto the handle, and a placement ghost or a hover ring never stays there. The circuit's panes and the machines'
 * diagrams share the rule. EDT only.
 */
public final class ToolPointerGate {

    /** The pointer is over an edge handle and the tool was already told it left. */
    private boolean toolSeesPointerGone;

    /**
     * The pointer moved, over a handle or not: true when the tool should see the move. On the move onto a handle it
     * runs {@code pointerGone} (the tool's «pointer exited»), once until the pointer leaves the handles.
     */
    public boolean toolSeesMove(boolean overHandle, Runnable pointerGone) {
        if (!overHandle) {
            toolSeesPointerGone = false;
            return true;
        }
        if (!toolSeesPointerGone) {
            toolSeesPointerGone = true;
            pointerGone.run();
        }
        return false;
    }

    /** The pointer left the canvas: the tool is told by the canvas itself, and the next move starts afresh. */
    public void pointerLeft() {
        toolSeesPointerGone = false;
    }
}
