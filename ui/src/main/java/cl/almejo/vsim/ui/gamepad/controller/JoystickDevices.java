package cl.almejo.vsim.ui.gamepad.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * Finds the game controllers in {@code /sys/class/input}, where Linux has a folder for each file of events
 * ({@code js0}) with the bitmaps of the codes of its device's buttons and axes. It is what the sandboxes of Flatpak and
 * Snap let a program read. A controller often comes as several devices (its touchpad, its motion sensors); only the one
 * with buttons counts.
 */
final class JoystickDevices {

    private static final String NODES = "js[0-9]*";
    /** The first code that is a button, not a key; the driver of the js files leaves the keys out. */
    private static final int FIRST_BUTTON = 0x100;
    private static final int HEXADECIMAL = 16;

    private final Path folder;

    /** The devices {@code folder} has. */
    JoystickDevices(Path folder) {
        this.folder = Objects.requireNonNull(folder, "folder");
    }

    /** The names of the files of events there are now. */
    List<String> nodes() throws IOException {
        List<String> nodes = new ArrayList<>();
        try (DirectoryStream<Path> found = Files.newDirectoryStream(folder, NODES)) {
            found.forEach(node -> nodes.add(node.getFileName().toString()));
        }
        return nodes;
    }

    /** The controller whose file of events is {@code node}; empty when that device is not a controller. */
    Optional<JoystickDevice> controller(String node) throws IOException {
        Path device = folder.resolve(node).resolve("device");
        BitSet buttons = bits(text(device.resolve("capabilities/key")));
        if (!buttons.get(ControllerLayout.BOTTOM_BUTTON) && !buttons.get(ControllerLayout.FIRST_NUMBERED_BUTTON)) {
            return Optional.empty();
        }
        List<Integer> axes = bits(text(device.resolve("capabilities/abs"))).stream().boxed().toList();
        return Optional.of(new JoystickDevice(name(device, node), node, numbered(buttons), axes));
    }

    /** The name, only for the log: the sandbox of Snap does not let it be read, and the file's serves then. */
    private static String name(Path device, String node) {
        try {
            return text(device.resolve("name"));
        } catch (IOException exception) {
            return node;
        }
    }

    /** Not readString: a device's name is any bytes, and one that is not text would lose the controller. */
    private static String text(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8).strip();
    }

    /** The buttons as the driver numbers them: from the first joystick button on, and then the ones before it. */
    private static List<Integer> numbered(BitSet buttons) {
        int firstNumbered = ControllerLayout.FIRST_NUMBERED_BUTTON;
        return IntStream.concat(buttons.stream().filter(code -> code >= firstNumbered),
                buttons.stream().filter(code -> code >= FIRST_BUTTON && code < firstNumbered)).boxed().toList();
    }

    /** The bits of a bitmap written as 64-bit words in hexadecimal, the highest first; none when it is not one. */
    private static BitSet bits(String bitmap) {
        String[] words = bitmap.split(" ");
        long[] values = new long[words.length];
        try {
            for (int index = 0; index < words.length; index++) {
                values[words.length - 1 - index] = Long.parseUnsignedLong(words[index], HEXADECIMAL);
            }
        } catch (NumberFormatException exception) {
            return new BitSet(); // not a bitmap we know: that device is not a controller for us
        }
        return BitSet.valueOf(values);
    }
}
