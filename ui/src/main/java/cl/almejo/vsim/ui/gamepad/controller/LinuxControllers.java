package cl.almejo.vsim.ui.gamepad.controller;

import cl.almejo.vsim.ui.app.Listeners;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * The controllers of Linux, which gives each one as a file of events ({@code /dev/input/js0}): no native code is
 * needed. It looks for new ones now and then and reads each on a thread of its own until it is
 * switched off or unplugged, when its file fails.
 */
final class LinuxControllers implements Controllers {

    private static final Logger LOGGER = LoggerFactory.getLogger(LinuxControllers.class);
    /** Soon enough for who just switched a controller on; the list it reads each time is a few kilobytes. */
    static final Duration SCAN_PERIOD = Duration.ofSeconds(2);

    private final Path deviceList;
    private final Path deviceFolder;
    private final Executor readers;
    private final Executor eventThread;
    private final Listeners<Listener> listeners = new Listeners<>();
    /** The files being read, by name. */
    private final Set<String> reading = ConcurrentHashMap.newKeySet();
    /** The files that could not be opened, told in the log once and tried again each time. */
    private final Set<String> refused = ConcurrentHashMap.newKeySet();
    /** Whether the list could not be read the last time, told in the log once. Only of the thread that searches. */
    private boolean listRefused;

    /**
     * The controllers {@code deviceList} names, with their files in {@code deviceFolder}: each read by a task of
     * {@code readers}, which waits for events, and told on {@code eventThread}.
     */
    LinuxControllers(Path deviceList, Path deviceFolder, Executor readers, Executor eventThread) {
        this.deviceList = Objects.requireNonNull(deviceList, "deviceList");
        this.deviceFolder = Objects.requireNonNull(deviceFolder, "deviceFolder");
        this.readers = Objects.requireNonNull(readers, "readers");
        this.eventThread = Objects.requireNonNull(eventThread, "eventThread");
    }

    /** Looks for controllers every {@code period} on {@code scanner}, for as long as it lives. */
    void scanEvery(ScheduledExecutorService scanner, Duration period) {
        scanner.scheduleWithFixedDelay(this::scanOrTell, 0, period.toMillis(), TimeUnit.MILLISECONDS);
    }

    @Override
    public Runnable listen(Listener listener) {
        return listeners.add(Objects.requireNonNull(listener, "listener"));
    }

    /** A search that fails is told in the log: thrown, it would silently be the last one. */
    private void scanOrTell() {
        try {
            scan();
        } catch (RuntimeException exception) {
            LOGGER.warn("The search for game controllers failed", exception);
        }
    }

    /** Starts reading every controller that is not being read yet. */
    void scan() {
        for (JoystickDevice device : connected()) {
            if (reading.add(device.node())) {
                startReading(device);
            }
        }
    }

    private void startReading(JoystickDevice device) {
        boolean started = false;
        try {
            readers.execute(() -> readUntilGone(device));
            started = true;
        } finally {
            if (!started) {
                reading.remove(device.node()); // the next search tries again
            }
        }
    }

    private List<JoystickDevice> connected() {
        try {
            // not readAllLines: a device's name is any bytes, and one that is not text would lose the whole list
            String list = new String(Files.readAllBytes(deviceList), StandardCharsets.UTF_8);
            listRefused = false;
            return JoystickDevices.parse(list.lines().toList());
        } catch (IOException exception) {
            if (!listRefused) {
                LOGGER.warn("Cannot read the list of input devices {}", deviceList, exception);
            }
            listRefused = true;
            return List.of();
        }
    }

    private void readUntilGone(JoystickDevice device) {
        try (DataInputStream events = new DataInputStream(Files.newInputStream(deviceFolder.resolve(device.node())))) {
            refused.remove(device.node());
            LOGGER.info("Game controller connected: {}", device.name());
            read(device, events);
        } catch (IOException exception) {
            if (refused.add(device.node())) {
                LOGGER.warn("Cannot open the game controller {} ({})", device.name(), device.node(), exception);
            }
        } finally {
            reading.remove(device.node());
        }
    }

    /** Tells what {@code events} says until it fails, which is how a controller goes away. */
    private void read(JoystickDevice device, DataInputStream events) {
        Object controller = new Object();
        ControllerState state = new ControllerState(device, new ToldButtons(controller));
        byte[] event = new byte[JoystickEvent.BYTES];
        try {
            while (true) {
                events.readFully(event);
                JoystickEvent.of(event).ifPresent(state::accept);
            }
        } catch (EOFException exception) {
            LOGGER.info("Game controller disconnected: {}", device.name());
        } catch (IOException exception) {
            LOGGER.info("Game controller disconnected: {} ({})", device.name(), exception.getMessage());
        } finally {
            tell(listener -> listener.gone(controller));
        }
    }

    private void tell(Consumer<Listener> what) {
        eventThread.execute(() -> listeners.fire(what));
    }

    /** What one controller holds, told to every listener. */
    private final class ToldButtons implements ControllerState.Buttons {

        private final Object controller;

        private ToldButtons(Object controller) {
            this.controller = controller;
        }

        @Override
        public void press(int button) {
            tell(listener -> listener.pressed(controller, button));
        }

        @Override
        public void release(int button) {
            tell(listener -> listener.released(controller, button));
        }
    }
}
