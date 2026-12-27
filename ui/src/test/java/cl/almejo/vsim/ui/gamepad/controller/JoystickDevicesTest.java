package cl.almejo.vsim.ui.gamepad.controller;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Finding the game controllers in the list Linux keeps of its input devices. */
class JoystickDevicesTest {

    /** What Linux lists for a PlayStation 4 controller, after a keyboard: three devices, only one with buttons. */
    static final String PLAYSTATION = """
            I: Bus=0011 Vendor=0001 Product=0001 Version=ab41
            N: Name="AT Translated Set 2 keyboard"
            H: Handlers=sysrq kbd event3 leds
            B: EV=120013
            B: KEY=402000000 3803078f800d001 feffffdfffefffff fffffffffffffffe

            I: Bus=0005 Vendor=054c Product=09cc Version=8100
            N: Name="Wireless Controller"
            H: Handlers=event16 js0
            B: EV=20000b
            B: KEY=7fdb000000000000 0 0 0 0
            B: ABS=3003f

            I: Bus=0005 Vendor=054c Product=09cc Version=8100
            N: Name="Wireless Controller Motion Sensors"
            H: Handlers=event17 js1
            B: EV=19
            B: ABS=3f

            I: Bus=0005 Vendor=054c Product=09cc Version=8100
            N: Name="Wireless Controller Touchpad"
            H: Handlers=mouse3 event18
            B: EV=b
            B: KEY=2420 10000 0 0 0 0
            B: ABS=260800000000003
            """;

    @Test
    void ofAPlayStationControllersThreeDevicesOnlyTheOneWithButtonsIsAController() {
        List<JoystickDevice> devices = JoystickDevices.parse(PLAYSTATION.lines().toList());

        assertThat(devices).extracting(JoystickDevice::node).containsExactly("js0");
        assertThat(devices.getFirst().name()).isEqualTo("Wireless Controller");
    }

    @Test
    void itsButtonsAndAxesComeInTheOrderTheDriverNumbersThem() {
        JoystickDevice device = JoystickDevices.parse(PLAYSTATION.lines().toList()).getFirst();

        assertThat(device.buttonCodes()).containsExactly(0x130, 0x131, 0x133, 0x134, 0x136, 0x137, 0x138, 0x139,
                0x13a, 0x13b, 0x13c, 0x13d, 0x13e);
        assertThat(device.axisCodes()).containsExactly(0, 1, 2, 3, 4, 5, 0x10, 0x11);
    }

    @Test
    void theButtonsUnderTheFirstJoystickCodeAreNumberedLast() {
        List<String> lines = List.of("N: Name=\"Odd\"", "H: Handlers=js2", "B: KEY=1 100000001 0 0 0 0");

        assertThat(JoystickDevices.parse(lines).getFirst().buttonCodes()).containsExactly(0x120, 0x140, 0x100);
    }

    @Test
    void aListThatIsNotUnderstoodHasNoControllers() {
        List<String> lines = List.of("H: Handlers=js0", "B: KEY=what is this", "nonsense", "", "B: ABS=");

        assertThat(JoystickDevices.parse(lines)).isEmpty();
    }
}
