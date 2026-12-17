package cl.almejo.vsim.ui.app;

import java.util.Locale;
import java.util.Properties;

/**
 * How Java draws on Linux: with the plain X11 calls instead of the XRender ones it uses by default. With XRender every
 * antialiased shape and every enlarged image goes to the X server as a mask of its own, and a repaint of the canvas
 * took about twice as long (measured with the pixel screen, 2026-12-17). The property means nothing to Windows and
 * macOS, where nothing is set.
 */
final class LinuxDrawing {

    static final String XRENDER = "sun.java2d.xrender";

    private LinuxDrawing() {
    }

    /**
     * Chooses it in {@code properties}, the system's: before any AWT class loads, which read it once. A value given
     * at the start ({@code -Dsun.java2d.xrender=true}) wins.
     */
    static void choose(Properties properties) {
        boolean linux = properties.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("linux");
        if (linux && properties.getProperty(XRENDER) == null) {
            properties.setProperty(XRENDER, "false");
        }
    }
}
