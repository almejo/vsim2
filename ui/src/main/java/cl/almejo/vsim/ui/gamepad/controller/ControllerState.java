package cl.almejo.vsim.ui.gamepad.controller;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * What one controller holds of the «Control de juego», from its events. A button of the control held in two ways (the
 * right arrow with the cross and with the stick) is let go with the last one. Used by the thread that reads it.
 */
final class ControllerState {

    /** How far a stick goes to hold its arrow, of 32767: halfway. */
    private static final int HOLD_AT = 16_384;
    /** How near the centre it comes back to let go: less than {@link #HOLD_AT}, so a trembling hand does not. */
    private static final int LET_GO_AT = 12_288;

    /** Who is told what the controller holds: a press for each new way of holding a button, one release at the end. */
    interface Buttons {

        void press(int button);

        void release(int button);
    }

    /** A way of holding a button: a button of the controller, or an axis towards one end. */
    private record Source(JoystickEvent.Kind kind, int number, int holds) {
    }

    private final JoystickDevice device;
    private final Map<Integer, Integer> buttonsByCode;
    private final Buttons buttons;
    /** The button of the control each way in use holds. */
    private final Map<Source, Integer> held = new HashMap<>();

    ControllerState(JoystickDevice device, Buttons buttons) {
        this.device = Objects.requireNonNull(device, "device");
        this.buttons = Objects.requireNonNull(buttons, "buttons");
        this.buttonsByCode = ControllerLayout.buttonsOf(device);
    }

    void accept(JoystickEvent event) {
        switch (event.kind()) {
            case BUTTON -> buttonChanged(event);
            case AXIS -> axisMoved(event);
        }
    }

    private void buttonChanged(JoystickEvent event) {
        if (event.number() >= device.buttonCodes().size()) {
            return;
        }
        Integer button = buttonsByCode.get(device.buttonCodes().get(event.number()));
        if (button != null) {
            hold(event, button, event.value() != 0);
        }
    }

    private void axisMoved(JoystickEvent event) {
        if (event.number() >= device.axisCodes().size()) {
            return;
        }
        ControllerLayout.Arrows arrows = ControllerLayout.axes().get(device.axisCodes().get(event.number()));
        if (arrows == null) {
            return;
        }
        boolean towardsPositive = isPast(event, arrows.positive(), event.value());
        boolean towardsNegative = isPast(event, arrows.negative(), -event.value());
        // the end it leaves first, so opposite arrows are never held together by one axis
        if (towardsPositive) {
            hold(event, arrows.negative(), false);
            hold(event, arrows.positive(), true);
        } else {
            hold(event, arrows.positive(), false);
            hold(event, arrows.negative(), towardsNegative);
        }
    }

    /** Whether an axis {@code distance} away from the centre holds {@code arrow}. */
    private boolean isPast(JoystickEvent event, int arrow, int distance) {
        boolean holding = held.containsKey(new Source(event.kind(), event.number(), arrow));
        return distance >= (holding ? LET_GO_AT : HOLD_AT);
    }

    /**
     * The event's button or axis holds {@code button} or not. What only says the state never presses: some controllers
     * say their sticks are at one end until they first move. Each new way presses, also when another one holds the
     * button: leaving the window may have let go of it meanwhile.
     */
    private void hold(JoystickEvent event, int button, boolean holds) {
        Source source = new Source(event.kind(), event.number(), button);
        if (holds && !event.stateOnly()) {
            if (held.put(source, button) == null) {
                buttons.press(button);
            }
        } else if (!holds && held.remove(source) != null && !held.containsValue(button)) {
            buttons.release(button);
        }
    }
}
