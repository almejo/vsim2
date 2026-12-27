package cl.almejo.vsim.ui.gamepad.controller;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;

/**
 * One event of a js file of Linux: button {@code number} went down (1) or up (0), or axis {@code number} moved to
 * {@code value}, from −32767 to 32767 whatever the controller. {@code stateOnly} is what the driver says of how
 * everything is, when the file is opened and when it lost events, not something that was just done.
 */
record JoystickEvent(Kind kind, int number, int value, boolean stateOnly) {

    /** Eight bytes: the time (4), the value (2), the kind (1) and the number (1), in the computer's byte order. */
    static final int BYTES = 8;

    private static final int VALUE_AT = 4;
    private static final int KIND_AT = 6;
    private static final int NUMBER_AT = 7;
    private static final int BUTTON_BIT = 0x01;
    private static final int AXIS_BIT = 0x02;
    private static final int STATE_BIT = 0x80;

    /** What the event is about. */
    enum Kind { BUTTON, AXIS }

    /** The event in {@code bytes}; empty for a kind that is not known. */
    static Optional<JoystickEvent> of(byte[] bytes) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder());
        int kindBits = buffer.get(KIND_AT);
        int number = Byte.toUnsignedInt(buffer.get(NUMBER_AT));
        boolean stateOnly = (kindBits & STATE_BIT) != 0;
        return kindOf(kindBits).map(kind -> new JoystickEvent(kind, number, buffer.getShort(VALUE_AT), stateOnly));
    }

    private static Optional<Kind> kindOf(int kindBits) {
        return switch (kindBits & ~STATE_BIT & 0xFF) {
            case BUTTON_BIT -> Optional.of(Kind.BUTTON);
            case AXIS_BIT -> Optional.of(Kind.AXIS);
            default -> Optional.empty();
        };
    }
}
