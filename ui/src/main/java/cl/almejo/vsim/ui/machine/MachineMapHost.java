package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.machine.MachineChecks;
import cl.almejo.vsim.core.machine.MachineFinding;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.canvas.Viewport;
import cl.almejo.vsim.ui.minimap.MapContent;
import cl.almejo.vsim.ui.minimap.MapHost;
import cl.almejo.vsim.ui.minimap.MapProblem;
import cl.almejo.vsim.ui.problems.MachineProblemText;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The {@link MapHost} of a machine's diagram, so the edge arrows and the map serve a machine tab like a circuit pane:
 * its viewport and size, the {@link MachineBoxes} of its states and transitions, and as problems the machine's own
 * checks ({@link MachineChecks}, the findings that name a state or an arrow, such as «Falla» no arrow reaches). They
 * are worked out again only when the machine changes. EDT only.
 */
final class MachineMapHost implements MapHost {

    private final MachineCanvas canvas;
    private final MachineBoxes boxes;
    private long problemsAtRevision = -1;
    private List<MapProblem> problems = List.of();

    MachineMapHost(MachineCanvas canvas) {
        this.canvas = Objects.requireNonNull(canvas, "canvas");
        this.boxes = new MachineBoxes(canvas::machine);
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
        if (boxes.revision() != problemsAtRevision) {
            problemsAtRevision = boxes.revision();
            problems = canvas.machine().map(MachineMapHost::locate).orElse(List.of());
        }
        return problems;
    }

    private static List<MapProblem> locate(StateMachine machine) {
        MachineDiagramGeometry geometry = MachineDiagramGeometry.of(machine);
        return MachineChecks.check(machine).stream()
                .flatMap(finding -> locate(finding, machine, geometry).stream()).toList();
    }

    /** The finding at the box around the states and arrows it names that still exist; empty when none does. */
    private static Optional<MapProblem> locate(MachineFinding finding, StateMachine machine,
                                               MachineDiagramGeometry geometry) {
        Stream<Rectangle2D> states = finding.stateIds().stream().filter(id -> machine.state(id).isPresent())
                .map(id -> geometry.circle(id).getBounds2D());
        Stream<Rectangle2D> arrows = finding.transitionIds().stream()
                .filter(id -> machine.transition(id).isPresent())
                .map(id -> geometry.arrow(id).path().getBounds2D());
        return Stream.concat(states, arrows).reduce(Rectangle2D::createUnion)
                .map(area -> new MapProblem(MachineBoxes.gridBounds(area),
                        MachineProblemText.sentence(finding, machine)));
    }

    /** Shows {@code bounds} (grid units) in the middle, keeping the zoom unless they would not fit in it. */
    @Override
    public void travelTo(Bounds bounds) {
        double unit = GridPoint.PIXELS_PER_UNIT;
        canvas.travelTo(new Rectangle2D.Double(bounds.x() * unit, bounds.y() * unit, bounds.width() * unit,
                bounds.height() * unit));
    }

    @Override
    public void repaint() {
        canvas.repaint();
    }

    /** A machine's tab has no «Presentar» panel over it. */
    @Override
    public Optional<Rectangle> presentPanelArea() {
        return Optional.empty();
    }
}
