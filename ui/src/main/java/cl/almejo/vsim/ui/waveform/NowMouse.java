package cl.almejo.vsim.ui.waveform;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import java.awt.Cursor;
import java.awt.dnd.DragSource;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Objects;

/**
 * The mouse over a part of the waveform panel where now can be grabbed (the plot or the ruler): a left press on the
 * line or its handle starts a {@link NowDrag}, and any other press is the part's own ({@link #pressedElsewhere}). The
 * pointer says over now what it can do. Both parts measure from the same left edge.
 */
abstract class NowMouse extends MouseAdapter {

    private final WaveformPanel panel;
    private final JComponent part;
    private final boolean inRuler;
    private final Cursor usualCursor;
    /** The press that took now, for a click on it: its place and its keys are the click's. */
    private MouseEvent pressOnNow;

    NowMouse(WaveformPanel panel, JComponent part, boolean inRuler, Cursor usualCursor) {
        this.panel = Objects.requireNonNull(panel, "panel");
        this.part = Objects.requireNonNull(part, "part");
        this.inRuler = inRuler;
        this.usualCursor = Objects.requireNonNull(usualCursor, "usualCursor");
        part.setCursor(usualCursor);
        part.addMouseListener(this);
        part.addMouseMotionListener(this);
    }

    /** A press that does not take now. */
    abstract void pressedElsewhere(MouseEvent press);

    /** The mouse moves after a press that did not take now. */
    void draggedElsewhere(MouseEvent event) {
    }

    /** The platform's popup trigger, on the press or on the release, never in the middle of a drag of now. */
    void popupTriggered(MouseEvent event) {
    }

    /** A press on now that was let go without dragging it, told on the release. */
    void clickedOnNow(MouseEvent press) {
    }

    @Override
    public final void mousePressed(MouseEvent event) {
        boolean left = SwingUtilities.isLeftMouseButton(event);
        if (event.isPopupTrigger() && !panel.nowDrag().isPressed()) {
            popupTriggered(event);
            return;
        }
        if (panel.nowDrag().isPressed() && !left) {
            return; // another button in the middle of the gesture
        }
        if (left && panel.grabsNow(event.getPoint(), inRuler)) {
            pressOnNow = event;
            panel.plot().requestFocusInWindow(); // so Esc comes here during the drag
            panel.nowDrag().press(event.getX());
        } else {
            pressedElsewhere(event);
        }
    }

    @Override
    public final void mouseDragged(MouseEvent event) {
        if (panel.nowDrag().isPressed()) {
            panel.nowDrag().move(event.getX());
        } else {
            draggedElsewhere(event);
        }
    }

    @Override
    public final void mouseReleased(MouseEvent event) {
        if (event.isPopupTrigger() && !panel.nowDrag().isPressed()) {
            popupTriggered(event);
            return;
        }
        if (!SwingUtilities.isLeftMouseButton(event) || !panel.nowDrag().isPressed()) {
            return;
        }
        if (panel.nowDrag().release()) {
            clickedOnNow(pressOnNow);
        }
        showWhatItDoes(event);
    }

    /** With a button down the mouse drags, so this one says that the release of a drag never came. */
    @Override
    public final void mouseMoved(MouseEvent event) {
        panel.nowDrag().stop();
        showWhatItDoes(event);
    }

    @Override
    public final void mouseExited(MouseEvent event) {
        if (!panel.nowDrag().isPressed()) {
            panel.lightNow(false);
        }
    }

    private void showWhatItDoes(MouseEvent event) {
        boolean over = panel.grabsNow(event.getPoint(), inRuler);
        panel.lightNow(over);
        part.setCursor(over ? cursorOverNow() : usualCursor);
    }

    private Cursor cursorOverNow() {
        return panel.marks().usable() ? Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR) : forbidden();
    }

    /** The platform's «not here» pointer, which AWT only has for dragging files; the plain arrow where it has none. */
    private static Cursor forbidden() {
        Cursor cursor = DragSource.DefaultMoveNoDrop;
        return cursor != null ? cursor : Cursor.getDefaultCursor();
    }
}
