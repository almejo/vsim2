package cl.almejo.vsim.ui.canvas.edges;

/**
 * What a canvas's tool sees of a pointer move, given the edge handles. Over a handle (a ruler, a guide the select tool
 * would grab, the map, an arrow) a press is the handle's, so for the tool the pointer is gone: it is told once, on the
 * move onto the handle, and a placement ghost or a hover ring never stays there. The circuit's panes and the machines'
 * diagrams share the rule. EDT only.
 */
public final class ToolPointerGate {

    /** The pointer is over an edge handle and the tool was already told it left. */
    private boolean toolSeesPointerGone;

    /**
     * The pointer moved: runs {@code toolSeesMove} away from the handles, or, over one, {@code toolLosesPointer} (the
     * tool's «pointer exited») once until the pointer leaves the handles.
     */
    public void pointerMoved(boolean overHandle, Runnable toolLosesPointer, Runnable toolSeesMove) {
        if (!overHandle) {
            toolSeesPointerGone = false;
            toolSeesMove.run();
            return;
        }
        if (!toolSeesPointerGone) {
            toolSeesPointerGone = true;
            toolLosesPointer.run();
        }
    }

    /** The pointer left the canvas: the tool is told by the canvas itself, and the next move starts afresh. */
    public void pointerLeft() {
        toolSeesPointerGone = false;
    }
}
