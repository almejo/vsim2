package cl.almejo.vsim.ui.gamepad.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** Finding the game controllers in the folders Linux has for its input devices. */
class JoystickDevicesTest {

    @TempDir
    Path folder;

    /** What Linux has for the buttons of a PlayStation 4 controller. */
    static void addPlayStation(Path folder, String node) throws IOException {
        add(folder, node, "Wireless Controller", "7fdb000000000000 0 0 0 0", "3003f");
    }

    static void add(Path folder, String node, String name, String buttons, String axes) throws IOException {
        Path device = folder.resolve(node).resolve("device");
        Files.createDirectories(device.resolve("capabilities"));
        Files.writeString(device.resolve("name"), name + "\n");
        Files.writeString(device.resolve("capabilities/key"), buttons + "\n");
        Files.writeString(device.resolve("capabilities/abs"), axes + "\n");
    }

    private JoystickDevices devices() {
        return new JoystickDevices(folder);
    }

    @Test
    void onlyTheFilesOfAControllersEventsAreLookedAt() throws IOException {
        addPlayStation(folder, "js0");
        addPlayStation(folder, "js12");
        Files.createDirectories(folder.resolve("event16/device"));
        Files.createDirectories(folder.resolve("mouse3/device"));

        assertThat(devices().nodes()).containsExactlyInAnyOrder("js0", "js12");
    }

    @Test
    void ofAPlayStationControllersDevicesTheMotionSensorsAreNoController() throws IOException {
        addPlayStation(folder, "js0");
        add(folder, "js1", "Wireless Controller Motion Sensors", "0", "3f");

        assertThat(devices().controller("js0")).get().extracting(JoystickDevice::name)
                .isEqualTo("Wireless Controller");
        assertThat(devices().controller("js1")).isEmpty();
    }

    @Test
    void itsButtonsAndAxesComeInTheOrderTheDriverNumbersThem() throws IOException {
        addPlayStation(folder, "js0");

        JoystickDevice device = devices().controller("js0").orElseThrow();

        assertThat(device.buttonCodes()).containsExactly(0x130, 0x131, 0x133, 0x134, 0x136, 0x137, 0x138, 0x139,
                0x13a, 0x13b, 0x13c, 0x13d, 0x13e);
        assertThat(device.axisCodes()).containsExactly(0, 1, 2, 3, 4, 5, 0x10, 0x11);
    }

    @Test
    void theButtonsUnderTheFirstJoystickCodeAreNumberedLast() throws IOException {
        add(folder, "js2", "Odd", "1 100000001 0 0 0 0", "0");

        assertThat(devices().controller("js2").orElseThrow().buttonCodes()).containsExactly(0x120, 0x140, 0x100);
    }

    @Test
    void aDeviceThatIsNotUnderstoodIsNoController() throws IOException {
        add(folder, "js0", "Odd", "what is this", "");

        assertThat(devices().controller("js0")).isEmpty();
    }

    @Test
    void aNameThatIsMissingOrIsNotTextDoesNotLoseTheController() throws IOException {
        addPlayStation(folder, "js0");
        Path name = folder.resolve("js0/device/name");
        byte[] cut = "Cut ?".getBytes(StandardCharsets.UTF_8);
        cut[cut.length - 1] = (byte) 0xC3; // the first half of a letter of two bytes
        Files.write(name, cut);
        assertThat(devices().controller("js0").orElseThrow().name()).startsWith("Cut ");

        Files.delete(name);
        assertThat(devices().controller("js0").orElseThrow().name()).isEqualTo("js0");
    }
}
