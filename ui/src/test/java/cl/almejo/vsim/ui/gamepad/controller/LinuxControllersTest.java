package cl.almejo.vsim.ui.gamepad.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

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

    @Test
    void aNameThatIsNotTextLeavesTheOtherDevicesInTheList() throws IOException {
        byte[] list = ("N: Name=\"Cut ?\"\n\n" + JoystickDevicesTest.PLAYSTATION).getBytes(StandardCharsets.UTF_8);
        list["N: Name=\"Cut ".length()] = (byte) 0xC3; // the first half of a letter of two bytes
        Files.write(deviceList, list);
        send(event(BUTTON, 0, 1));

        controllers(Runnable::run).scan();

        assertThat(told).containsExactly("+4", "gone");
    }

    @Test
    void aSearchThatFailsDoesNotStopTheNextOnes() throws Exception {
        CountDownLatch searches = new CountDownLatch(2);
        LinuxControllers controllers = controllers(reader -> {
            searches.countDown();
            throw new IllegalStateException("no thread for it");
        });
        ScheduledExecutorService scanner = Executors.newSingleThreadScheduledExecutor();
        try {
            controllers.scanEvery(scanner, Duration.ofMillis(1));

            assertThat(searches.await(10, TimeUnit.SECONDS)).isTrue();
        } finally {
            scanner.shutdownNow();
        }
    }
}
