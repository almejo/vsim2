package cl.almejo.vsim.ui.gamepad.controller;

import cl.almejo.vsim.ui.app.DaemonThreads;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.nio.file.Path;
import java.util.Locale;

/**
 * The game controllers connected to the computer, any of them and with nothing to set: what they press is told in the
 * buttons of the «Control de juego».
 */
@FunctionalInterface
public interface Controllers {

    /** Tells {@code listener}, on the EDT, what every controller does, until the returned runnable takes it back. */
    Runnable listen(Listener listener);

    /** Who is told, on the EDT. A controller is the same object from its connection to its end. */
    interface Listener {

        /** {@code controller} holds button {@code button} (its bit in the «Control de juego») down. */
        void pressed(Object controller, int button);

        void released(Object controller, int button);

        /** {@code controller} was switched off or unplugged: it holds nothing any more. */
        void gone(Object controller);
    }

    /** The real ones on Linux; none on the other systems, which only give them to native code, nor in a headless run. */
    static Controllers forEnvironment() {
        boolean linux = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("linux");
        if (!linux || GraphicsEnvironment.isHeadless()) {
            return listener -> () -> { };
        }
        LinuxControllers controllers = new LinuxControllers(Path.of("/proc/bus/input/devices"), Path.of("/dev/input"),
                DaemonThreads.asNeeded("vsim-controller"), SwingUtilities::invokeLater);
        controllers.scanEvery(DaemonThreads.scheduled("vsim-controller-scan"));
        return controllers;
    }
}
