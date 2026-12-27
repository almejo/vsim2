package cl.almejo.vsim.ui.gamepad;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.ui.paint.GamePadLayout;
import cl.almejo.vsim.ui.paint.PartTransform;
import cl.almejo.vsim.ui.tools.ToolContext;

import java.awt.geom.Point2D;
import java.util.OptionalInt;

/**
 * The mouse of one pane on a «Control de juego»: a press on a drawn button holds it until the release, wherever that
 * happens. The rest of the part (its title bar, the space between the buttons, the pins' side) is not pressable: the
 * part is selected and moved from there.
 */
public final class GamePadMouse {

    private boolean holding;

    /** Whether {@code component} is a control. */
    public static boolean isGamePad(Component component) {
        return component.typeId().equals(StandardComponentTypes.GAME_PAD);
    }

    /** Whether {@code id} is a control of {@code document}. */
    public static boolean isGamePad(CircuitDocument document, ElementId id) {
        return document.component(id).filter(GamePadMouse::isGamePad).isPresent();
    }

    /** The button of {@code component} drawn at {@code gridPosition}; empty when it is not a control or none is. */
    public static OptionalInt buttonAt(ToolContext context, Component component, Point2D gridPosition) {
        if (!isGamePad(component)) {
            return OptionalInt.empty();
        }
        ComponentType type = context.openDocument().registry().typeOf(component);
        return GamePadLayout.of(type).buttonAt(PartTransform.toLocal(type, component, gridPosition));
    }

    /** Holds {@code button} of {@code pad} down; the part is selected and takes the keyboard, as on any click. */
    public void press(ToolContext context, Component pad, int button) {
        holding = true;
        context.openDocument().pressGamePad(pad.id(), this, button);
        context.selection().select(pad.id());
        context.captureKeyboard(pad);
    }

    /** Whether the mouse holds a button now. */
    public boolean isHolding() {
        return holding;
    }

    /** Lets go of the button the mouse holds, if any; what the keys hold stays. */
    public void release(ToolContext context) {
        if (holding) {
            holding = false;
            context.openDocument().releaseGamePads(this);
        }
    }
}
