package cl.almejo.vsim.ui.gamepad.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;

/** Controllers read from files as the ones Linux gives, on this thread: a file that ends is a controller gone. */
class LinuxControllersTest {

    private static final int BUTTON = 1;

    @TempDir
    Path folder;

    private final List<String> told = new ArrayList<>();
    private final List<Object> hands = new ArrayList<>();
    private Path deviceList;

    @BeforeEach
    void listAController() throws IOException {
        deviceList = folder.resolve("devices");
        Files.writeString(deviceList, JoystickDevicesTest.PLAYSTATION);
    }

    private LinuxControllers controllers(Executor readers) {
        LinuxControllers controllers = new LinuxControllers(deviceList, folder, readers, Runnable::run);
        controllers.listen(new Controllers.Listener() {
            @Override
            public void pressed(Object controller, int button) {
                told.add("+" + button);
                hands.add(controller);
            }

            @Override
            public void released(Object controller, int button) {
                told.add("-" + button);
            }

            @Override
            public void gone(Object controller) {
                told.add("gone");
            }
        });
        return controllers;
    }

    private static byte[] event(int type, int number, int value) {
        return ByteBuffer.allocate(8).order(ByteOrder.nativeOrder()).putInt(1234).putShort((short) value)
                .put((byte) type).put((byte) number).array();
    }

    private void send(byte[]... events) throws IOException {
        ByteBuffer all = ByteBuffer.allocate(events.length * 8);
        for (byte[] event : events) {
            all.put(event);
        }
        Files.write(folder.resolve("js0"), all.array());
    }

    @Test
    void whatAControllerSendsIsToldAndItsEndToo() throws IOException {
        send(event(BUTTON, 0, 1), event(BUTTON, 0, 0), event(BUTTON, 9, 1));

        controllers(Runnable::run).scan();

        assertThat(told).containsExactly("+4", "-4", "+7", "gone");
    }

    @Test
    void aControllerThatComesBackIsReadAgainAsAnotherHand() throws IOException {
        send(event(BUTTON, 0, 1));
        LinuxControllers controllers = controllers(Runnable::run);

        controllers.scan();
        controllers.scan();

        assertThat(told).containsExactly("+4", "gone", "+4", "gone");
        assertThat(hands.get(0)).isNotSameAs(hands.get(1));
    }

    @Test
    void aControllerBeingReadIsNotOpenedTwice() throws IOException {
        send(event(BUTTON, 0, 1));
        List<Runnable> readers = new ArrayList<>();
        LinuxControllers controllers = controllers(readers::add);

        controllers.scan();
        controllers.scan();

        assertThat(readers).hasSize(1);
    }

    @Test
    void aControllerThatCannotBeOpenedYetIsTriedAgain() throws IOException {
        LinuxControllers controllers = controllers(Runnable::run);

        controllers.scan();
        assertThat(told).isEmpty();

        send(event(BUTTON, 0, 1));
        controllers.scan();
        assertThat(told).containsExactly("+4", "gone");
    }

    @Test
    void withoutTheListOfDevicesThereAreNoControllers() throws IOException {
        Files.delete(deviceList);

        controllers(Runnable::run).scan();

        assertThat(told).isEmpty();
    }
}
