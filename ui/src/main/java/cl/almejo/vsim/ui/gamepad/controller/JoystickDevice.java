package cl.almejo.vsim.ui.gamepad.controller;

import java.util.List;
import java.util.Objects;

/**
 * A controller as Linux lists it: its name, its file in {@code /dev/input} ({@code js0}) and the kernel's code of each
 * button and axis, in the order the driver numbers them in the events of that file.
 */
record JoystickDevice(String name, String node, List<Integer> buttonCodes, List<Integer> axisCodes) {

    JoystickDevice {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(node, "node");
        buttonCodes = List.copyOf(buttonCodes);
        axisCodes = List.copyOf(axisCodes);
    }
}
