package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.simulation.InstancePath;
import cl.almejo.vsim.core.simulation.InstructionRequest;
import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.ui.EditorFixture;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.canvas.CpuButtons;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import cl.almejo.vsim.ui.paint.CpuButtonsFace.Control;
import cl.almejo.vsim.ui.paint.TestCpuPart;
import cl.almejo.vsim.ui.tools.SelectTool;
import cl.almejo.vsim.ui.tools.TestToolContext;
import cl.almejo.vsim.ui.window.EditorView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.Action;
import javax.swing.KeyStroke;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.addWire;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static cl.almejo.vsim.ui.UiTestSupport.waitUntil;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The buttons of a CPU part in a view, on the real simulation thread, with a test part that is no SM83: clicks,
 * tooltips, lit and off states come from its painter and its progress alone.
 */
class CpuButtonsExtensionTest {

    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    private static final GridPoint ORIGIN = new GridPoint(20, 0);
    private static final HistoryLimits LIMITS = HistoryLimits.of(16 * HistoryLimits.BYTES_PER_MEGABYTE);

    private final ManualFrameTicker ticker = new ManualFrameTicker();
    private final SelectTool tool = new SelectTool();
    private final List<Runnable> removers = new ArrayList<>();
    private EditorFixture fixture;
    private OpenDocument openDocument;
    private Component cpu;

    /** A clock wired to the CPU (of {@code type}), paused. */
    private void build(String type) {
        openDocument = OpenDocument.createEmpty(TestCpuPart.types());
        fixture = EditorFixture.around(openDocument);
        TestCpuPart.register(fixture.services().painters());
        install(fixture.view());
        openDocument.pause(); // before the clock is there, so the CPU has done nothing yet
        cpu = place(openDocument, type, ORIGIN.x(), ORIGIN.y(), Map.of());
        clockInto(openDocument, cpu);
        awaitSimulation(openDocument);
        openDocument.history().clear();
    }

    private static void clockInto(OpenDocument document, Component target) {
        GridPoint input = document.registry().typeOf(target).pinLocation(target, 0);
        Component clock = place(document, StandardComponentTypes.CLOCK, 0, 20,
                Map.of("time-up", 3, "time-down", 2));
        GridPoint output = document.registry().typeOf(clock).pinLocation(clock, 0);
        addWire(document, output.x(), output.y(), input.x(), output.y());
        addWire(document, input.x(), output.y(), input.x(), input.y());
    }

    private void install(EditorView view) {
        removers.add(new CpuButtonsExtension(() -> ticker, ticker::now).install(view));
    }

    @AfterEach
    void close() {
        removers.forEach(Runnable::run);
        if (fixture != null) {
            fixture.close();
        }
    }

    private static Point2D button(Component part, Control control) {
        return new Point2D.Double(part.position().x() + TestCpuPart.centreX(control) / UNIT,
                part.position().y() + TestCpuPart.ROW.getCenterY() / UNIT);
    }

    private void click(EditorView view, Component part, Control control) {
        Point2D at = button(part, control);
        tool.mousePressed(view.canvas(), TestToolContext.at(at.getX(), at.getY()));
        tool.mouseReleased(view.canvas(), TestToolContext.at(at.getX(), at.getY()));
    }

    private void click(Control control) {
        click(fixture.view(), cpu, control);
    }

    private NetChangeReport endedSearch(long after) {
        waitUntil(() -> openDocument.latestNetChange().map(report -> report.sequence() > after).orElse(false));
        awaitSimulation(openDocument);
        ticker.advance(100);
        return openDocument.latestNetChange().orElseThrow();
    }

    private long reports() {
        return openDocument.latestNetChange().map(NetChangeReport::sequence).orElse(0L);
    }

    private NetChangeReport search(Control control) {
        long before = reports();
        click(control);
        return endedSearch(before);
    }

    private static boolean marked(Action action) {
        return Boolean.TRUE.equals(action.getValue(Action.SELECTED_KEY));
    }

    private boolean running() {
        return awaitSimulation(openDocument).running();
    }

    private String tooltip(EditorView view, Component part, Control control) {
        CircuitCanvas canvas = view.canvas();
        Point2D at = button(part, control);
        Point2D screen = canvas.viewport().gridToScreen(at.getX(), at.getY());
        return canvas.getToolTipText(new MouseEvent(canvas, MouseEvent.MOUSE_MOVED, 0, 0, (int) screen.getX(),
                (int) screen.getY(), 0, false));
    }

    private String tooltip(Control control) {
        return tooltip(fixture.view(), cpu, control);
    }

    @Test
    void nextRunsUntilTheCpuBeginsItsNextInstructionAndLeavesItPaused() {
        build(TestCpuPart.TYPE);

        NetChangeReport report = search(Control.NEXT);

        assertThat(report.outcome()).isEqualTo(Outcome.FOUND);
        assertThat(report.request()).isEqualTo(new InstructionRequest(cpu.id().value(), "test-cpu-ui", false));
        assertThat(running()).isFalse();
        assertThat(openDocument.history().canUndo()).isFalse();
    }

    @Test
    void backGoesBackToTheInstructionBefore() {
        build(TestCpuPart.TYPE);
        openDocument.setHistory(true, LIMITS);
        long first = search(Control.NEXT).time();
        search(Control.NEXT);
        long third = search(Control.NEXT).time();

        NetChangeReport report = search(Control.BACK);

        assertThat(report.outcome()).isEqualTo(Outcome.FOUND);
        assertThat(report.request().backward()).isTrue();
        assertThat(report.time()).isBetween(first + 1, third - 1);
        assertThat(running()).isFalse();
    }

    @Test
    void whileRunningNextPausesAndThenGoesThere() {
        build(TestCpuPart.TYPE);
        openDocument.resume();
        awaitSimulation(openDocument);

        NetChangeReport report = search(Control.NEXT);

        assertThat(report.outcome()).isEqualTo(Outcome.FOUND);
        assertThat(running()).isFalse();
    }

    @Test
    void pauseAndPlayAreTheToolbarsButtons() {
        build(TestCpuPart.TYPE);

        click(Control.PLAY);
        assertThat(running()).isTrue();
        assertThat(marked(fixture.view().actions().start())).isTrue();

        click(Control.PAUSE);
        assertThat(running()).isFalse();
        assertThat(marked(fixture.view().actions().pause())).isTrue();
        assertThat(openDocument.userPauses()).isEqualTo(1);
        assertThat(openDocument.history().canUndo()).isFalse();
    }

    @Test
    void eachButtonHasItsOwnTooltip() {
        build(TestCpuPart.TYPE);
        openDocument.setHistory(true, LIMITS);
        search(Control.NEXT);

        assertThat(tooltip(Control.BACK)).isEqualTo("Volver a la instrucción anterior");
        assertThat(tooltip(Control.PAUSE)).isEqualTo("Pausar la simulación");
        assertThat(tooltip(Control.PLAY)).isEqualTo("Iniciar la simulación");
        assertThat(tooltip(Control.NEXT)).isEqualTo("Hasta la siguiente instrucción");
    }

    @Test
    void pauseAndPlayShowTheKeyOfTheToolbarAction() {
        build(TestCpuPart.TYPE);
        fixture.view().actions().pause().putValue(Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke("F8"));
        fixture.view().actions().start().putValue(Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke("F9"));

        assertThat(tooltip(Control.PAUSE)).isEqualTo("Pausar la simulación (F8)");
        assertThat(tooltip(Control.PLAY)).isEqualTo("Iniciar la simulación (F9)");
    }

    @Test
    void aButtonAnswersForTheFaceOnScreenNotForASnapshotNotDrawnYet() {
        build(TestCpuPart.STOPPING);
        fixture.view().canvas().refreshSnapshot(); // the face on screen: the CPU has not stopped
        search(Control.NEXT);
        search(Control.NEXT);
        assertThat(search(Control.NEXT).outcome()).isEqualTo(Outcome.CPU_STOPPED);

        assertThat(tooltip(Control.NEXT)).isEqualTo("Hasta la siguiente instrucción");
        fixture.view().canvas().refreshSnapshot();
        assertThat(tooltip(Control.NEXT)).isEqualTo(
                "Hasta la siguiente instrucción — el procesador está detenido por un problema");
    }

    @Test
    void anOffButtonSaysWhy() {
        build(TestCpuPart.STOPPING);
        assertThat(tooltip(Control.BACK)).isEqualTo(
                "Volver a la instrucción anterior — enciende la historia para volver atrás");

        search(Control.NEXT);
        search(Control.NEXT);
        assertThat(search(Control.NEXT).outcome()).isEqualTo(Outcome.CPU_STOPPED);
        fixture.view().canvas().refreshSnapshot(); // the frame a shown pane draws by itself

        assertThat(tooltip(Control.NEXT)).isEqualTo(
                "Hasta la siguiente instrucción — el procesador está detenido por un problema");
        long before = reports();
        click(Control.NEXT);
        awaitSimulation(openDocument);
        assertThat(reports()).isEqualTo(before);
    }

    @Test
    void backSaysThereIsNothingEarlierYet() {
        build(TestCpuPart.TYPE);
        openDocument.setHistory(true, LIMITS);
        awaitSimulation(openDocument);

        assertThat(tooltip(Control.BACK))
                .isEqualTo("Volver a la instrucción anterior — no hay nada anterior guardado");
    }

    /** A definition with a clock and a CPU inside, and one piece of it. */
    private Component pieceWithACpu() {
        openDocument = OpenDocument.createEmpty(TestCpuPart.types());
        OpenDocument scratch = OpenDocument.createEmpty(TestCpuPart.types());
        Component inner = place(scratch, TestCpuPart.TYPE, ORIGIN.x(), ORIGIN.y(), Map.of());
        clockInto(scratch, inner);
        List<Component> parts = scratch.document().components();
        List<Wire> wires = scratch.document().wires();
        openDocument.execute(new PutDefinitionsCommand(List.of(new ComponentDefinition("with-cpu", "Con CPU", "",
                new cl.almejo.vsim.core.geometry.GridSize(4, 4), List.of(),
                new CircuitFragment(parts, wires, List.of()), Optional.empty(), 1))));
        scratch.close();
        cpu = inner;
        return place(openDocument, SubcircuitTypes.typeIdOf("with-cpu"), 0, 0, Map.of());
    }

    @Test
    void insideATabTheCpuIsThatOfTheChosenPiece() {
        Component piece = pieceWithACpu();
        OpenDocument body = openDocument.openBody("with-cpu", Optional.of(piece.id().value()));
        fixture = EditorFixture.around(body);
        TestCpuPart.register(fixture.services().painters());
        install(fixture.view());
        openDocument.pause();
        awaitSimulation(openDocument);

        NetChangeReport report = search(Control.NEXT);

        assertThat(report.outcome()).isEqualTo(Outcome.FOUND);
        assertThat(((InstructionRequest) report.request()).componentId())
                .isEqualTo(InstancePath.child(piece.id().value(), cpu.id().value()));
    }

    @Test
    void insideATabWithoutAPieceTheArrowsAreOff() {
        pieceWithACpu();
        OpenDocument body = openDocument.openBody("with-cpu", Optional.empty());
        fixture = EditorFixture.around(body);
        TestCpuPart.register(fixture.services().painters());
        install(fixture.view());
        openDocument.pause();
        awaitSimulation(openDocument);

        long before = reports();
        click(Control.NEXT);
        awaitSimulation(openDocument);

        assertThat(reports()).isEqualTo(before);
        assertThat(tooltip(Control.NEXT)).contains("Sin valores");
        assertThat(tooltip(Control.BACK)).contains("Sin valores");
    }

    /** A CPU with no clock while a clock runs elsewhere: its instruction never comes, the search goes on. */
    private void buildEndless() {
        openDocument = OpenDocument.createEmpty(TestCpuPart.types());
        fixture = EditorFixture.around(openDocument);
        TestCpuPart.register(fixture.services().painters());
        install(fixture.view());
        cpu = place(openDocument, TestCpuPart.TYPE, ORIGIN.x(), ORIGIN.y(), Map.of());
        Component clock = place(openDocument, StandardComponentTypes.CLOCK, 0, 20,
                Map.of("time-up", 3, "time-down", 2));
        GridPoint pin = openDocument.registry().typeOf(clock).pinLocation(clock, 0);
        addWire(openDocument, pin.x(), pin.y(), pin.x() + 6, pin.y());
        openDocument.pause();
        awaitSimulation(openDocument);
    }

    private void pressEscape(CircuitCanvas canvas) {
        KeyEvent escape = new KeyEvent(canvas, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_ESCAPE,
                KeyEvent.CHAR_UNDEFINED);
        for (KeyListener listener : canvas.getKeyListeners()) {
            listener.keyPressed(escape);
        }
    }

    private void startEndlessSearch(EditorView view) {
        click(view, cpu, Control.NEXT);
        waitUntil(() -> openDocument.netChangeProgress().isPresent());
    }

    @Test
    void escStopsTheSearch() {
        buildEndless();
        startEndlessSearch(fixture.view());

        pressEscape(fixture.view().canvas());

        assertThat(endedSearch(0).outcome()).isEqualTo(Outcome.STOPPED);
    }

    @Test
    void playMeanwhileLeavesTheSimulationRunning() {
        buildEndless();
        startEndlessSearch(fixture.view());

        click(Control.PLAY);

        assertThat(endedSearch(0).outcome()).isEqualTo(Outcome.STOPPED);
        assertThat(running()).isTrue();
    }

    @Test
    void bothViewsLightTheButtonAndClosingTheOtherLeavesTheSearch() {
        buildEndless();
        EditorView other = fixture.otherView();
        List<Runnable> first = new ArrayList<>(removers);
        install(other);
        startEndlessSearch(fixture.view());

        CpuButtons status = CpuButtons.of(openDocument, openDocument.latestSnapshot());
        assertThat(status.lookFor(cpu.id().value(), false).lit()).contains(Control.NEXT);

        removers.get(first.size()).run();
        removers.remove(first.size());
        assertThat(openDocument.netChangeProgress()).isPresent();
        pressEscape(fixture.view().canvas());
        endedSearch(0);
    }

    @Test
    void theButtonsFollowTheSimulation() {
        build(TestCpuPart.TYPE);
        String id = cpu.id().value();
        assertThat(CpuButtons.of(openDocument, openDocument.latestSnapshot()).lookFor(id, false).lit())
                .contains(Control.PAUSE);

        openDocument.resume();
        awaitSimulation(openDocument);

        assertThat(CpuButtons.of(openDocument, openDocument.latestSnapshot()).lookFor(id, false).lit())
                .contains(Control.PLAY);
    }
}
