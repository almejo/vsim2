package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.value.Value;

/**
 * «Control de juego»: eight buttons, each 1 only while held. Like the push button it is set through {@link #setValue}
 * (a hand holding a key, the AI, the history replaying a logged input), never by a click that toggles; the value has
 * eight bits, bit 0 = right … bit 7 = start ({@link GamePadTypes#BUTTON_NAMES}), whatever the output. A restart
 * releases everything. Its state is a {@link VisibleState.SwitchState} of eight bits.
 */
final class GamePadBehavior implements Behavior {

    private static final Value RELEASED = Value.of(GamePadTypes.WIDTH, 0L);

    private final boolean onePinPerButton;
    private Value value = RELEASED;

    GamePadBehavior(boolean onePinPerButton) {
        this.onePinPerButton = onePinPerButton;
    }

    @Override
    public void initialize(BehaviorContext context) {
        drive(context);
    }

    @Override
    public void inputChanged(BehaviorContext context, int pinIndex) {
    }

    /** Drives the held buttons with delay 0; it must be eight bits wide (IllegalArgumentException). */
    @Override
    public boolean setValue(BehaviorContext context, Value newValue) {
        if (newValue.width() != GamePadTypes.WIDTH) {
            throw new IllegalArgumentException("the game pad is " + GamePadTypes.WIDTH + " bits wide, not "
                    + newValue.width());
        }
        if (!newValue.isFullyDefined()) {
            throw new IllegalArgumentException("a button is held or it is not: no Z or X in " + newValue);
        }
        value = newValue;
        drive(context);
        return true;
    }

    private void drive(BehaviorContext context) {
        if (!onePinPerButton) {
            context.drive(0, value, 0);
            return;
        }
        for (int button = 0; button < GamePadTypes.WIDTH; button++) {
            context.drive(button, Value.of(((value.bits() >> button) & 1L) == 1L), 0);
        }
    }

    @Override
    public boolean keepsValueOnRestart() {
        return false;
    }

    @Override
    public BehaviorState saveState() {
        return new ValueState(value);
    }

    @Override
    public void restoreState(BehaviorState saved) {
        value = ((ValueState) saved).value();
    }

    @Override
    public VisibleState visibleState() {
        return new VisibleState.SwitchState(value);
    }
}
