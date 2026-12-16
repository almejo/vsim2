package cl.almejo.vsim.ui;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.AddWireCommand;
import cl.almejo.vsim.core.command.Command;
import cl.almejo.vsim.core.command.InsideEditRefusedException;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Frame;
import cl.almejo.vsim.core.document.FrameTint;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.theme.FlatLafInstaller;
import cl.almejo.vsim.ui.window.WindowCommands;

import javax.swing.Action;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Container;
import java.awt.SecondaryLoop;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

public final class UiTestSupport {

    private static final long TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(5);
    private static final long SIMULATION_TIMEOUT_SECONDS = 30;

    /** A window that does nothing: for editors under test that never open, save or close anything. */
    public static final WindowCommands NO_WINDOW = new WindowCommands() {
        @Override public void newDocument() { }
        @Override public void open() { }
        @Override public void save() { }
        @Override public void saveAs() { }
        @Override public void closeWindow() { }
        @Override public void exit() { }
    };

    private UiTestSupport() {
    }

    /**
     * Runs {@code work} on the event thread and waits for it. A failed assertion in it is thrown as itself; any other
     * exception is wrapped in an {@link AssertionError}.
     */
    public static void onEventThread(Runnable work) {
        try {
            SwingUtilities.invokeAndWait(work);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        } catch (InvocationTargetException exception) {
            if (exception.getCause() instanceof AssertionError failure) {
                throw failure;
            }
            throw new AssertionError(exception.getCause());
        }
    }

    /** A test body that may throw. */
    @FunctionalInterface
    public interface Body {
        void run() throws Exception;
    }

    /**
     * Runs {@code body} under FlatLaf Light at a UI scale of 2 (what a 200 % screen or a big default font does: FlatLaf
     * then scales every pixel size), and puts the scale and the look and feel back afterwards.
     */
    public static void atDoubleUiScale(Body body) throws Exception {
        LookAndFeel original = UIManager.getLookAndFeel();
        try {
            System.setProperty("flatlaf.uiScale", "2");
            UIManager.setLookAndFeel(FlatLafInstaller.lookAndFeel("linux", false));
            body.run();
        } finally {
            System.clearProperty("flatlaf.uiScale");
            UIManager.setLookAndFeel(original);
        }
    }

    public static void waitUntil(BooleanSupplier condition) {
        long deadline = System.nanoTime() + TIMEOUT_NANOS;
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("condition not met within 5 s");
            }
            try {
                Thread.sleep(5);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new AssertionError("interrupted while waiting", exception);
            }
        }
    }

    /**
     * Waits until every simulation request {@code document} made so far is applied and published, and returns that
     * snapshot; the step, next event time and pending components read afterwards are at least as new. Prefer it to
     * {@link #waitUntil} after a request: no polling for a state the simulation may move past, and no reading of the
     * fields written before the snapshot while it is still being built. The timeout only guards against a hang.
     */
    public static SimulationSnapshot awaitSimulation(OpenDocument document) {
        try {
            return document.simulationPublished().get(SIMULATION_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError("interrupted while waiting for the simulation", exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new AssertionError("the simulation did not publish within " + SIMULATION_TIMEOUT_SECONDS + " s",
                    exception);
        }
    }

    public static Component place(OpenDocument document, String typeId, int x, int y, Map<String, Object> parameters) {
        ComponentType type = document.registry().require(typeId);
        Component component = type.newComponent(document.document().newComponentId(), new GridPoint(x, y),
                Rotation.R0, parameters, "");
        document.execute(new AddElementsCommand(List.of(component)));
        return component;
    }

    /** Every item of {@code menu} and of its submenus, depth first (submenus included, separators not). */
    public static List<JMenuItem> itemsDeep(JMenu menu) {
        List<JMenuItem> items = new ArrayList<>();
        for (java.awt.Component child : menu.getMenuComponents()) {
            if (child instanceof JMenuItem item) {
                items.add(item);
                if (item instanceof JMenu submenu) {
                    items.addAll(itemsDeep(submenu));
                }
            }
        }
        return items;
    }

    /** The first item called {@code text} in {@code menu} or its submenus: the menus nest since 0.9. */
    public static Optional<JMenuItem> itemDeep(JMenu menu, String text) {
        return itemsDeep(menu).stream().filter(item -> text.equals(item.getText())).findFirst();
    }

    /** The text of each item of {@code menu}, {@code "---"} for a separator. */
    public static List<String> texts(JMenu menu) {
        List<String> texts = new ArrayList<>();
        for (java.awt.Component child : menu.getMenuComponents()) {
            texts.add(child instanceof JMenuItem item ? item.getText() : "---");
        }
        return texts;
    }

    /** The text of each item of {@code menu}, {@code "---"} for a separator. */
    public static List<String> texts(JPopupMenu menu) {
        List<String> texts = new ArrayList<>();
        for (java.awt.Component child : menu.getComponents()) {
            texts.add(child instanceof JMenuItem item ? item.getText() : "---");
        }
        return texts;
    }

    /** Runs {@code action} as if its button had been clicked. */
    public static void perform(Action action) {
        action.actionPerformed(new ActionEvent(new Object(), ActionEvent.ACTION_PERFORMED, ""));
    }

    /**
     * Lets the Swing thread run what is waiting for it, twice over (what that work queues in turn, such as a resize's
     * event and then the refresh it asks for). From the Swing thread itself (a test {@link OnTheSwingThread}) it
     * dispatches the queued events in place; from another thread it waits for them.
     */
    public static void settle() throws Exception {
        for (int round = 0; round < 2; round++) {
            if (SwingUtilities.isEventDispatchThread()) {
                SecondaryLoop loop = Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop();
                SwingUtilities.invokeLater(loop::exit);
                loop.enter();
            } else {
                SwingUtilities.invokeAndWait(() -> { });
            }
        }
    }

    /** Runs {@code work} on the Swing thread and returns its result; its exception is rethrown here. */
    public static <T> T onEditor(Callable<T> work) throws Exception {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Exception> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                result.set(work.call());
            } catch (Exception exception) {
                failure.set(exception);
            }
        });
        if (failure.get() != null) {
            throw failure.get();
        }
        return result.get();
    }

    /** Presses the primary button on {@code canvas} at (20, 20), delivering the event to its mouse listeners. */
    public static void press(CircuitCanvas canvas) {
        MouseEvent event = new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 0, 0, 20, 20, 1, false,
                MouseEvent.BUTTON1);
        for (var listener : canvas.getMouseListeners()) {
            listener.mousePressed(event);
        }
    }

    /** Lays out {@code container} and, recursively, every container inside it. */
    public static void layOut(Container container) {
        container.doLayout();
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof Container nested) {
                layOut(nested);
            }
        }
    }

    /** A free loopback port (probed, then released). */
    public static int freePort() throws IOException {
        try (ServerSocket probe = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            return probe.getLocalPort();
        }
    }

    /** The WCAG relative luminance of {@code color}, from 0 (black) to 1 (white). */
    public static double luminance(Color color) {
        return 0.2126 * channel(color.getRed()) + 0.7152 * channel(color.getGreen())
                + 0.0722 * channel(color.getBlue());
    }

    private static double channel(int value) {
        double scaled = value / 255.0;
        return scaled <= 0.03928 ? scaled / 12.92 : Math.pow((scaled + 0.055) / 1.055, 2.4);
    }

    /** Draws a wire from (startX, startY) to (endX, endY) through {@code document}'s undo history; returns it. */
    public static Wire addWire(OpenDocument document, int startX, int startY, int endX, int endY) {
        Wire wire = new Wire(document.document().newWireId(), new GridPoint(startX, startY),
                new GridPoint(endX, endY));
        document.execute(new AddWireCommand(wire));
        return wire;
    }

    /**
     * Places an inverting buffer whose output pin lies at ({@code x}, {@code y}), its body to the left, and forgets
     * the placement in the undo history: a pin to start a wire from in Selección (no Cable tool since 2026-11-09).
     */
    public static Component pinAt(OpenDocument document, int x, int y) {
        ComponentType type = document.registry().require(StandardComponentTypes.BUFFER);
        Map<String, Object> inverting = Map.of(StandardComponentTypes.NEGATE, true);
        Component probe = type.newComponent(document.document().newComponentId(), new GridPoint(0, 0), Rotation.R0,
                inverting, "");
        GridPoint output = type.pinLocation(probe, 1);
        Component placed = place(document, type.id(), x - output.x(), y - output.y(), inverting);
        document.history().clear();
        return placed;
    }

    /** The explanation of {@link #refusedInside()}'s refusal, as the place bar and the status line say it. */
    public static final String REFUSED_INSIDE_TEXT = "No se puede usar dentro de sí mismo";

    /**
     * An edit that is refused while it applies, with nothing changed (an {@link InsideEditRefusedException} with the
     * key {@code inside.cannotNestItself}): what a component tab explains instead of failing.
     */
    public static Command refusedInside() {
        return new Command() {
            @Override
            public void apply(CircuitDocument document) {
                throw new InsideEditRefusedException("inside.cannotNestItself", List.of());
            }

            @Override
            public void revert(CircuitDocument document) {
            }

            @Override
            public String description() {
                return "command.add";
            }
        };
    }

    /** Adds an unlocked frame to {@code document} straight away and returns it. */
    public static Frame frame(CircuitDocument document, int x, int y, int width, int height, String title,
                              FrameTint tint) {
        Frame frame = new Frame(document.newFrameId(), new GridPoint(x, y), width, height, title, tint, false);
        document.add(frame);
        return frame;
    }
}
