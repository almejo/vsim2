package cl.almejo.vsim.ui.gamepad;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.paint.GamePadLayout;
import cl.almejo.vsim.ui.paint.PartTransform;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;
import cl.almejo.vsim.ui.tools.TestToolContext;

import javax.swing.SwingUtilities;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.geom.Point2D;

import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static org.assertj.core.api.Assertions.assertThat;

/** A hand on a control: its keys and clicks on a canvas as Swing sends them, and what the circuit gets. */
public final class PlayingFixture {

    static final int RIGHT = 0;
    static final int UP = 2;
    static final int A = 4;
    static final int B = 5;

    private PlayingFixture() {
    }

    /** Where button {@code button} of {@code pad} is drawn, in grid units. */
    static Point2D placeOf(OpenDocument document, Component pad, int button) {
        ComponentType type = document.registry().typeOf(pad);
        return PartTransform.toDocumentGrid(type, pad, GamePadLayout.of(type).centreOf(button));
    }

    static CanvasMouseEvent on(OpenDocument document, Component pad, int button) {
        Point2D place = placeOf(document, pad, button);
        return TestToolContext.at(place.getX(), place.getY());
    }

    /** A point of the title bar of {@code pad}, unturned: no button is there. */
    static CanvasMouseEvent onTheBody(Component pad) {
        return TestToolContext.at(pad.position().x() + 6, pad.position().y() + 1);
    }

    static void click(CircuitCanvas canvas, CanvasMouseEvent event) {
        canvas.tool().mousePressed(canvas, event);
        canvas.tool().mouseReleased(canvas, event);
    }

    static KeyEvent press(CircuitCanvas canvas, int keyCode, int modifiers, long when) {
        KeyEvent event = new KeyEvent(canvas, KeyEvent.KEY_PRESSED, when, modifiers, keyCode,
                KeyEvent.CHAR_UNDEFINED);
        for (KeyListener listener : canvas.getKeyListeners()) {
            listener.keyPressed(event);
        }
        if (!event.isConsumed()) {
            SwingUtilities.processKeyBindings(event);
        }
        return event;
    }

    static void release(CircuitCanvas canvas, int keyCode, long when) {
        KeyEvent event = new KeyEvent(canvas, KeyEvent.KEY_RELEASED, when, 0, keyCode, KeyEvent.CHAR_UNDEFINED);
        for (KeyListener listener : canvas.getKeyListeners()) {
            listener.keyReleased(event);
        }
    }

    static void loseFocus(CircuitCanvas canvas, java.awt.Component opposite) {
        FocusEvent event = new FocusEvent(canvas, FocusEvent.FOCUS_LOST, false, opposite);
        for (FocusListener listener : canvas.getFocusListeners()) {
            listener.focusLost(event);
        }
    }

    static void regainFocus(CircuitCanvas canvas) {
        FocusEvent event = new FocusEvent(canvas, FocusEvent.FOCUS_GAINED);
        for (FocusListener listener : canvas.getFocusListeners()) {
            listener.focusGained(event);
        }
    }

    /** The circuit gets exactly {@code buttons} held, once everything asked so far was served. */
    public static void expectHeld(OpenDocument document, Component pad, int... buttons) {
        long held = 0;
        for (int button : buttons) {
            held |= 1L << button;
        }
        awaitSimulation(document);
        assertThat(document.latestSnapshot().componentState(pad.id().value()))
                .isEqualTo(new VisibleState.SwitchState(Value.of(8, held)));
    }
}
