package cl.almejo.vsim.ui.gamepad.controller;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * Finds the game controllers in {@code /proc/bus/input/devices}, where Linux lists every input device: a paragraph for
 * each, with its files ({@code H: Handlers=event16 js0}) and a bitmap of the codes of its buttons and its axes. A
 * controller often comes as several devices (its touchpad, its motion sensors); only the one with buttons counts.
 */
final class JoystickDevices {

    private static final Pattern NAME = Pattern.compile("N: Name=\"(.*)\"");
    private static final Pattern NODE = Pattern.compile("H: Handlers=.*\\b(js\\d+)\\b.*");
    private static final Pattern BUTTONS = Pattern.compile("B: KEY=(.*)");
    private static final Pattern AXES = Pattern.compile("B: ABS=(.*)");
    /** The first code that is a button, not a key; the driver of the js files leaves the keys out. */
    private static final int FIRST_BUTTON = 0x100;
    private static final int HEXADECIMAL = 16;

    private JoystickDevices() {
    }

    /** The controllers among the devices {@code lines} lists. */
    static List<JoystickDevice> parse(List<String> lines) {
        List<JoystickDevice> devices = new ArrayList<>();
        List<String> paragraph = new ArrayList<>();
        for (String line : lines) {
            if (line.isBlank()) {
                controller(paragraph).ifPresent(devices::add);
                paragraph.clear();
            } else {
                paragraph.add(line);
            }
        }
        controller(paragraph).ifPresent(devices::add);
        return devices;
    }

    private static Optional<JoystickDevice> controller(List<String> paragraph) {
        BitSet buttons = bits(find(paragraph, BUTTONS));
        if (!buttons.get(ControllerLayout.BOTTOM_BUTTON) && !buttons.get(ControllerLayout.FIRST_NUMBERED_BUTTON)) {
            return Optional.empty();
        }
        List<Integer> axes = bits(find(paragraph, AXES)).stream().boxed().toList();
        return find(paragraph, NODE).map(node -> new JoystickDevice(find(paragraph, NAME).orElse(node), node,
                numbered(buttons), axes));
    }

    /** The buttons as the driver numbers them: from the first joystick button on, and then the ones before it. */
    private static List<Integer> numbered(BitSet buttons) {
        int firstNumbered = ControllerLayout.FIRST_NUMBERED_BUTTON;
        return IntStream.concat(buttons.stream().filter(code -> code >= firstNumbered),
                buttons.stream().filter(code -> code >= FIRST_BUTTON && code < firstNumbered)).boxed().toList();
    }

    private static Optional<String> find(List<String> paragraph, Pattern pattern) {
        return paragraph.stream().map(pattern::matcher).filter(Matcher::matches).map(matcher -> matcher.group(1))
                .findFirst();
    }

    /** The bits of a bitmap written as 64-bit words in hexadecimal, the highest first; none when it is not one. */
    private static BitSet bits(Optional<String> bitmap) {
        String[] words = bitmap.orElse("0").strip().split(" ");
        long[] values = new long[words.length];
        try {
            for (int index = 0; index < words.length; index++) {
                values[words.length - 1 - index] = Long.parseUnsignedLong(words[index], HEXADECIMAL);
            }
        } catch (NumberFormatException exception) {
            return new BitSet(); // not a list we know: that device is not a controller for us
        }
        return BitSet.valueOf(values);
    }
}
