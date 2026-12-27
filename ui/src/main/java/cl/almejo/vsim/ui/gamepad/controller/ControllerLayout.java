package cl.almejo.vsim.ui.gamepad.controller;

import cl.almejo.vsim.core.component.standard.GamePadTypes;

import java.util.Map;

/**
 * The button of the «Control de juego» each button and axis of a controller holds, by the kernel's codes, which say
 * where a button is and not what its maker wrote on it: that is why any controller works without settings.
 */
final class ControllerLayout {

    /** The bottom button of the diamond (✕ on a PlayStation's, A on an Xbox's): only a real gamepad has it. */
    static final int BOTTOM_BUTTON = 0x130;
    /** The first button of a generic controller, whose driver only knows «button 1, button 2…». */
    static final int FIRST_NUMBERED_BUTTON = 0x120;

    /**
     * A gamepad. The bottom button is A and the other three of the diamond are B: drivers do not agree on which code
     * is the left one and which the top one.
     */
    private static final Map<Integer, Integer> GAMEPAD = Map.ofEntries(
            Map.entry(BOTTOM_BUTTON, GamePadTypes.A),
            Map.entry(0x131, GamePadTypes.B), Map.entry(0x133, GamePadTypes.B), Map.entry(0x134, GamePadTypes.B),
            Map.entry(0x13a, GamePadTypes.SELECT), Map.entry(0x13b, GamePadTypes.START),
            Map.entry(0x220, GamePadTypes.UP), Map.entry(0x221, GamePadTypes.DOWN),
            Map.entry(0x222, GamePadTypes.LEFT), Map.entry(0x223, GamePadTypes.RIGHT));

    /**
     * A generic one, in the usual order of the cheap USB controllers (top, right, bottom, left, four shoulders,
     * Select, Start). A guess: some have another order.
     */
    private static final Map<Integer, Integer> NUMBERED = Map.of(
            FIRST_NUMBERED_BUTTON, GamePadTypes.B, 0x121, GamePadTypes.B, 0x122, GamePadTypes.A,
            0x123, GamePadTypes.B, 0x128, GamePadTypes.SELECT, 0x129, GamePadTypes.START);

    /** The two arrows of an axis, by its code: the left stick (0, 1) and the cross (0x10, 0x11). */
    private static final Map<Integer, Arrows> AXES = Map.of(
            0x00, Arrows.HORIZONTAL, 0x01, Arrows.VERTICAL, 0x10, Arrows.HORIZONTAL, 0x11, Arrows.VERTICAL);

    /** The arrows an axis holds towards each end; the vertical ones grow downwards. */
    enum Arrows {
        HORIZONTAL(GamePadTypes.LEFT, GamePadTypes.RIGHT),
        VERTICAL(GamePadTypes.UP, GamePadTypes.DOWN);

        private final int negative;
        private final int positive;

        Arrows(int negative, int positive) {
            this.negative = negative;
            this.positive = positive;
        }

        int negative() {
            return negative;
        }

        int positive() {
            return positive;
        }
    }

    private ControllerLayout() {
    }

    /** What the buttons of {@code device} hold, by code; a code that is not here holds nothing. */
    static Map<Integer, Integer> buttonsOf(JoystickDevice device) {
        return device.buttonCodes().contains(BOTTOM_BUTTON) ? GAMEPAD : NUMBERED;
    }

    /** What the axes of any controller hold, by code. */
    static Map<Integer, Arrows> axes() {
        return AXES;
    }
}
