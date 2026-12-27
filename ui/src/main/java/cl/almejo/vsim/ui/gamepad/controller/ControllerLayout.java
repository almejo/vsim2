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

    private static final int RIGHT_BUTTON = 0x131;
    /** The left and the top one, in the order of each driver. */
    private static final int THIRD_BUTTON = 0x133;
    private static final int FOURTH_BUTTON = 0x134;
    private static final int SELECT_BUTTON = 0x13a;
    private static final int START_BUTTON = 0x13b;
    private static final int CROSS_UP = 0x220;
    private static final int CROSS_DOWN = 0x221;
    private static final int CROSS_LEFT = 0x222;
    private static final int CROSS_RIGHT = 0x223;

    private static final int NUMBERED_RIGHT = 0x121;
    private static final int NUMBERED_BOTTOM = 0x122;
    private static final int NUMBERED_LEFT = 0x123;
    private static final int NUMBERED_SELECT = 0x128;
    private static final int NUMBERED_START = 0x129;

    private static final int STICK_HORIZONTAL = 0x00;
    private static final int STICK_VERTICAL = 0x01;
    private static final int CROSS_HORIZONTAL = 0x10;
    private static final int CROSS_VERTICAL = 0x11;

    /**
     * A gamepad. The bottom button is A and the other three of the diamond are B: drivers do not agree on which code
     * is the left one and which the top one.
     */
    private static final Map<Integer, Integer> GAMEPAD = Map.ofEntries(
            Map.entry(BOTTOM_BUTTON, GamePadTypes.A),
            Map.entry(RIGHT_BUTTON, GamePadTypes.B),
            Map.entry(THIRD_BUTTON, GamePadTypes.B), Map.entry(FOURTH_BUTTON, GamePadTypes.B),
            Map.entry(SELECT_BUTTON, GamePadTypes.SELECT), Map.entry(START_BUTTON, GamePadTypes.START),
            Map.entry(CROSS_UP, GamePadTypes.UP), Map.entry(CROSS_DOWN, GamePadTypes.DOWN),
            Map.entry(CROSS_LEFT, GamePadTypes.LEFT), Map.entry(CROSS_RIGHT, GamePadTypes.RIGHT));

    /**
     * A generic one, in the usual order of the cheap USB controllers (top, right, bottom, left, four shoulders,
     * Select, Start). A guess: some have another order.
     */
    private static final Map<Integer, Integer> NUMBERED = Map.of(
            FIRST_NUMBERED_BUTTON, GamePadTypes.B, NUMBERED_RIGHT, GamePadTypes.B,
            NUMBERED_BOTTOM, GamePadTypes.A, NUMBERED_LEFT, GamePadTypes.B,
            NUMBERED_SELECT, GamePadTypes.SELECT, NUMBERED_START, GamePadTypes.START);

    /** The two arrows of an axis, by its code: the left stick and the cross. */
    private static final Map<Integer, Arrows> AXES = Map.of(
            STICK_HORIZONTAL, Arrows.HORIZONTAL, STICK_VERTICAL, Arrows.VERTICAL,
            CROSS_HORIZONTAL, Arrows.HORIZONTAL, CROSS_VERTICAL, Arrows.VERTICAL);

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
