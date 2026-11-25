package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.simulation.Problem;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.canvas.ElementBoxes;
import cl.almejo.vsim.ui.canvas.ViewState;
import cl.almejo.vsim.ui.canvas.Viewport;
import cl.almejo.vsim.ui.problems.ProblemLocator;
import cl.almejo.vsim.ui.problems.ProblemText;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * The {@link MapHost} of a circuit pane: its viewport and size, its own {@link ElementBoxes} of its document, the
 * problems of the latest simulation snapshot that have a place in the circuit ({@link ProblemLocator}), and its animated
 * {@code travelTo}. The problems are worked out again only when the snapshot or the circuit's structure changes, so a
 * repaint costs a comparison. EDT only.
 */
public final class CanvasMapHost implements MapHost {

    private final CircuitCanvas canvas;
    private final Function<CircuitCanvas, Optional<Rectangle>> presentPanel;
    private final ElementBoxes boxes;
    private SimulationSnapshot problemsFrom;
    private long problemsAtRevision = -1;
    private List<MapProblem> problems = List.of();

    /**
     * @param canvas       the pane
     * @param presentPanel where the AI's «Presentar» floating panel covers {@code canvas}, in its pixels; empty while
     *                     it is hidden ({@code pane -> Optional.empty()} where that is not wired)
     */
    public CanvasMapHost(CircuitCanvas canvas, Function<CircuitCanvas, Optional<Rectangle>> presentPanel) {
        this.canvas = Objects.requireNonNull(canvas, "canvas");
        this.presentPanel = Objects.requireNonNull(presentPanel, "presentPanel");
        this.boxes = new ElementBoxes(canvas::openDocument);
    }

    @Override
    public Viewport viewport() {
        return canvas.viewport();
    }

    @Override
    public Dimension size() {
        return canvas.getSize();
    }

    @Override
    public MapContent content() {
        return boxes;
    }

    @Override
    public List<MapProblem> problems() {
        OpenDocument document = canvas.openDocument();
        SimulationSnapshot snapshot = document.latestSnapshot();
        long revision = document.document().structureRevision();
        if (snapshot != problemsFrom || revision != problemsAtRevision) {
            List<MapProblem> located = new ArrayList<>();
            for (Problem problem : snapshot.problems()) {
                ProblemLocator.boundsOf(problem, document).ifPresent(bounds -> located.add(new MapProblem(bounds,
                        ProblemText.describe(problem, document.document(), document.registry()))));
            }
            problems = List.copyOf(located);
            problemsFrom = snapshot;
            problemsAtRevision = revision;
        }
        return problems;
    }

    @Override
    public void travelTo(Bounds bounds) {
        canvas.travelTo(bounds);
    }

    /** As the canvas's own zoom moves do: the status bar's zoom follows. */
    @Override
    public void show(ViewState state) {
        canvas.applyViewState(state);
    }

    @Override
    public void repaint() {
        canvas.repaint();
    }

    @Override
    public Optional<Rectangle> presentPanelArea() {
        return presentPanel.apply(canvas);
    }
}
