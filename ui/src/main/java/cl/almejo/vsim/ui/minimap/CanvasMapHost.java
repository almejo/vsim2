package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.simulation.Problem;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.canvas.ElementBoxes;
import cl.almejo.vsim.ui.canvas.ViewState;
import cl.almejo.vsim.ui.canvas.Viewport;
import cl.almejo.vsim.ui.problems.ProblemLocator;
import cl.almejo.vsim.ui.problems.ProblemText;
import cl.almejo.vsim.ui.tools.FloatingSelectionTool;
import cl.almejo.vsim.ui.tools.Tool;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * The {@link MapHost} of a circuit pane: its viewport and size, its own {@link ElementBoxes} of its document, the
 * problems of the latest simulation snapshot that have a place in the circuit ({@link ProblemLocator}), and its animated
 * {@code travelTo}. The problems are worked out again only when they or the circuit's structure change
 * ({@link LocatedProblems}), so a repaint while simulating costs a comparison. EDT only.
 */
public final class CanvasMapHost implements MapHost {

    private final CircuitCanvas canvas;
    private final Function<CircuitCanvas, Optional<Rectangle>> presentPanel;
    private final ElementBoxes boxes;
    private final LocatedProblems<Problem> problems = new LocatedProblems<>();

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
        return problems.of(document.latestSnapshot().problems(), document.document().structureRevision(),
                problem -> locate(problem, document));
    }

    private static Optional<MapProblem> locate(Problem problem, OpenDocument document) {
        return ProblemLocator.boundsOf(problem, document).map(bounds -> new MapProblem(bounds,
                ProblemText.describe(problem, document.document(), document.registry())));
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

    /** A part from the palette or a pasted fragment follows the pointer, or a wire is drawn click by click. */
    @Override
    public boolean toolOwnsThePointer() {
        Tool tool = canvas.tool();
        return tool.placesFromPalette() || tool instanceof FloatingSelectionTool || canvas.drawsBetweenClicks();
    }

    @Override
    public Optional<Rectangle> presentPanelArea() {
        return presentPanel.apply(canvas);
    }
}
