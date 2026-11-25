package cl.almejo.vsim.ui.problems;

import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.netlist.Net;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.simulation.ConnectivityProblem;
import cl.almejo.vsim.core.simulation.LinkedFileProblem;
import cl.almejo.vsim.core.simulation.MachineProblem;
import cl.almejo.vsim.core.simulation.Problem;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Walks the problems of the displayed snapshot (F8 / Shift+F8) and shows each one on the canvas (spec §6.12). */
public final class ProblemNavigator {

    private final Supplier<CircuitCanvas> canvas;
    private final NetBlink blink;
    private final Predicate<Problem> shownElsewhere;
    private List<Problem> problems = List.of();
    private int current = -1;
    /** The problems {@link #next} and {@link #previous} stop at: every one, or a machine's in its tab. */
    private Predicate<Problem> walked = problem -> true;

    /** {@code canvas} is resolved at every travel: the window's active pane. */
    public ProblemNavigator(Supplier<CircuitCanvas> canvas, NetBlink blink) {
        this(canvas, blink, problem -> false);
    }

    /**
     * {@code shownElsewhere} first gets every problem to show and answers true when it showed it in another tab (a
     * problem inside a component is shown in that component's tab, spec §6.7); otherwise this canvas shows it.
     */
    public ProblemNavigator(Supplier<CircuitCanvas> canvas, NetBlink blink, Predicate<Problem> shownElsewhere) {
        this.canvas = canvas;
        this.blink = blink;
        this.shownElsewhere = shownElsewhere;
    }

    /**
     * Takes the problems of {@code snapshot} in {@link ProblemText#ordered} order, keeping the cursor on the same
     * problem ({@link #indexToKeep}).
     */
    public void showSnapshot(SimulationSnapshot snapshot) {
        List<Problem> ordered = ProblemText.ordered(snapshot.problems());
        if (ordered.equals(problems)) {
            return;
        }
        Optional<Problem> previous = current >= 0 ? Optional.of(problems.get(current)) : Optional.empty();
        problems = ordered;
        current = previous.map(problem -> indexToKeep(ordered, problem)).orElse(-1);
    }

    /**
     * Where {@code previous} is in the refreshed {@code problems}: the same problem when it is still there, else the
     * first one on its net (a short whose start time changed, a mismatch whose pins changed), else -1. Several problems
     * can share a net (every tunnel problem of a name, a mismatch on the same net), so the net alone would jump.
     */
    static int indexToKeep(List<Problem> problems, Problem previous) {
        int same = problems.indexOf(previous);
        if (same >= 0) {
            return same;
        }
        for (int index = 0; index < problems.size(); index++) {
            if (problems.get(index).netId().equals(previous.netId())) {
                return index;
            }
        }
        return -1;
    }

    public List<Problem> problems() {
        return problems;
    }

    /** From now on {@link #next} and {@link #previous} skip the problems {@code scope} does not hold for. */
    void walkOnly(Predicate<Problem> scope) {
        walked = scope;
    }

    public Optional<Problem> next() {
        return step(1);
    }

    public Optional<Problem> previous() {
        return step(-1);
    }

    /**
     * Centers the view on the net of {@code problem}, selects its wires (or its components when it has none),
     * makes the wires blink and focuses the canvas. A net that lives only inside templates (its id is hierarchical,
     * such as {@code c5/n:…}) centers on and selects the top-level instances that hold it, its drivers or its pins,
     * and stops the blink of the previous net.
     * False, with nothing changed, when neither the net nor any of those instances exists.
     */
    public boolean navigateTo(Problem problem) {
        int index = problems.indexOf(problem);
        if (index >= 0) {
            current = index;
        }
        if (shownElsewhere.test(problem)) {
            blink.stop();
            return true;
        }
        OpenDocument document = canvas.get().openDocument();
        return switch (problem) {
            case ConnectivityProblem connectivity -> arriveAt(ProblemLocator.connectivityPlace(connectivity, document));
            case LinkedFileProblem linkedFile -> arriveAt(
                    ProblemLocator.componentPlace(new ElementId(linkedFile.elementId()), document));
            case MachineProblem machine -> arriveAt(ProblemLocator.machinePlace(machine, document));
            default -> navigateToNetOrInstances(problem, document);
        };
    }

    private boolean navigateToNetOrInstances(Problem problem, OpenDocument document) {
        Optional<ProblemLocator.Place> tunnels = ProblemLocator.tunnelsPlace(problem, document);
        if (tunnels.isPresent()) {
            return arriveAt(tunnels);
        }
        Optional<Net> net = ProblemLocator.netOf(problem, document);
        if (net.isEmpty()) {
            return arriveAt(ProblemLocator.instancesPlace(problem, document));
        }
        focusNet(canvas.get(), blink, net.get());
        return true;
    }

    /** Travels to {@code place}, selects its parts, stops the blink and focuses the canvas; false without a place. */
    private boolean arriveAt(Optional<ProblemLocator.Place> place) {
        if (place.isEmpty()) {
            return false;
        }
        CircuitCanvas pane = canvas.get();
        pane.travelTo(place.get().bounds());
        pane.selection().set(place.get().parts());
        blink.stop();
        pane.requestFocusInWindow();
        return true;
    }

    /**
     * Takes {@code canvas} to {@code net} (when it has points), selects its wires (or the components of its pins
     * when it has none), makes the wires blink and focuses the canvas. Shared by problem navigation and the
     * waveforms' «Mostrar en el circuito».
     */
    public static void focusNet(CircuitCanvas canvas, NetBlink blink, Net net) {
        Bounds bounds = ProblemLocator.boundsOf(net);
        if (bounds != null) {
            canvas.travelTo(bounds);
        }
        if (net.wires().isEmpty()) {
            canvas.selection().set(net.pins().stream().map(PinRef::componentId).distinct().toList());
        } else {
            canvas.selection().set(net.wires());
        }
        blink.start(net.wires());
        canvas.requestFocusInWindow();
    }

    /**
     * Takes {@code canvas} to the top-level component {@code componentId}, selects it and focuses the canvas; a
     * blinking net stops. False when the canvas's circuit has no such component. Used by the waveforms' «Mostrar en
     * el circuito» on a machine's state row.
     */
    public static boolean focusComponent(CircuitCanvas canvas, NetBlink blink, ElementId componentId) {
        Optional<Bounds> bounds = ProblemLocator.boundsOfComponent(componentId, canvas.openDocument());
        if (bounds.isEmpty()) {
            return false;
        }
        canvas.travelTo(bounds.get());
        canvas.selection().set(List.of(componentId));
        blink.stop();
        canvas.requestFocusInWindow();
        return true;
    }

    private Optional<Problem> step(int direction) {
        int start = current >= 0 ? current : (direction > 0 ? -1 : 0);
        for (int distance = 1; distance <= problems.size(); distance++) {
            Problem problem = problems.get(Math.floorMod(start + distance * direction, problems.size()));
            if (walked.test(problem)) {
                navigateTo(problem);
                return Optional.of(problem);
            }
        }
        return Optional.empty();
    }
}
