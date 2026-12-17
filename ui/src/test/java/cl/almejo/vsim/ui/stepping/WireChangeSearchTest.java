package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.simulation.NetChangeRequest;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.waveform.ProbeActions;
import cl.almejo.vsim.ui.waveform.WaveformFeatures;
import cl.almejo.vsim.ui.waveform.WaveformPanel;
import cl.almejo.vsim.ui.waveform.WaveformsExtension;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.addWire;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.perform;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** A search that lasts, with a simulation thread by hand: Esc, the button, the notices and taking it all back. */
class WireChangeSearchTest {

    private final List<String> notices = new ArrayList<>();
    private final FakeSearchEngine engine = new FakeSearchEngine();
    private final ManualFrameTicker ticker = new ManualFrameTicker();
    private OpenDocument openDocument;
    private EditorView view;
    private StepFeatures steps;
    private RewindFeatures rewinds;
    private WireChangeFeatures features;
    private Wire wire;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                AppPreferences.inMemory(), new ComponentLibrary(),
                List.of(new WaveformsExtension((parent, title, message, initialText) -> Optional.empty(),
                        (parent, message) -> { })));
        view = new EditorView(openDocument, services, NO_WINDOW);
        steps = new StepFeatures(view, () -> 0L);
        rewinds = new RewindFeatures(view, steps, notices::add);
        features = new WireChangeFeatures(view, steps, rewinds, notices::add, engine, ticker, ticker::now);
        Component clock = place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of("time-up", 3, "time-down", 2));
        GridPoint pin = openDocument.registry().typeOf(clock).pinLocation(clock, 0);
        wire = addWire(openDocument, pin.x(), pin.y(), pin.x() + 6, pin.y());
        perform(view.actions().pause());
        awaitSimulation(openDocument);
        view.selection().select(wire.id());
        SimulationSnapshot snapshot = openDocument.latestSnapshot();
        steps.snapshotPublished(snapshot);
        rewinds.snapshotPublished(snapshot);
        features.snapshotPublished(snapshot);
    }

    @AfterEach
    void close() {
        features.dispose();
        rewinds.dispose();
        steps.dispose();
        view.dispose();
        openDocument.close();
    }

    private NetChangeRequest startedSearch() {
        perform(features.advanceAction());
        assertThat(engine.asked()).hasSize(1);
        NetChangeRequest request = engine.asked().get(0);
        engine.goesOn(request, 50);
        ticker.advance(100);
        return request;
    }

    /** Esc as the editor delivers it: to every key listener of the pane, its own first. */
    private void pressEscape(CircuitCanvas pane) {
        KeyEvent escape = new KeyEvent(pane, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED);
        for (KeyListener listener : pane.getKeyListeners()) {
            listener.keyPressed(escape);
        }
    }

    @Test
    void theActionAsksForTheNetOfTheWireWithItsWaveformNameAndRemembersTheWire() {
        NetChangeRequest request = startedSearch();

        assertThat(request.backward()).isFalse();
        assertThat(request.netId()).isEqualTo(
                openDocument.netlist().netForWire(wire.id()).orElseThrow().id().value());
        assertThat(request.label()).isNotBlank();
    }

    @Test
    void escOnlyBelongsToTheSearchWhileOneGoesOn() {
        for (CircuitCanvas pane : view.panes()) {
            assertThat(pane.isEscapeClaimed()).isFalse();
        }

        startedSearch();

        for (CircuitCanvas pane : view.panes()) {
            assertThat(pane.isEscapeClaimed()).isTrue();
        }
        engine.ends(engine.asked().get(0), Outcome.STABLE, 60);
        ticker.advance(100);
        for (CircuitCanvas pane : view.panes()) {
            assertThat(pane.isEscapeClaimed()).isFalse();
        }
    }

    @Test
    void escStopsTheSearchAndSaysSoOnceKeepingTheSelection() {
        NetChangeRequest request = startedSearch();

        pressEscape(view.canvas());
        engine.ends(request, Outcome.STOPPED, 80);
        ticker.advance(200);

        assertThat(engine.stops()).isEqualTo(1);
        assertThat(notices).singleElement().asString().contains("Detuviste la búsqueda en t = 80");
        assertThat(view.selection().contains(wire.id())).isTrue();
    }

    /** Esc as Swing delivers it once {@code focused}'s key listeners let it by; true when something took it. */
    private static boolean pressEscapeElsewhere(java.awt.Component focused) {
        return SwingUtilities.processKeyBindings(new KeyEvent(focused, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_ESCAPE,
                KeyEvent.CHAR_UNDEFINED));
    }

    @Test
    void escInTheWaveformsStopsTheSearchBeforeDeselectingARow() {
        String row = new ProbeActions(openDocument).addSelection(List.of(wire.id())).addedIds().getFirst();
        WaveformPanel panel = WaveformFeatures.of(view).orElseThrow().panel();
        panel.selectRow(row);
        NetChangeRequest request = startedSearch();

        assertThat(pressEscapeElsewhere(panel)).isTrue();

        assertThat(engine.stops()).isEqualTo(1);
        engine.ends(request, Outcome.STOPPED, 80);
        ticker.advance(200);
        assertThat(pressEscapeElsewhere(panel)).as("the row was still selected: now it is not").isTrue();
        assertThat(pressEscapeElsewhere(panel)).as("nothing left for Esc").isFalse();
        assertThat(engine.stops()).isEqualTo(1);
    }

    @Test
    void escInTheWaveformsWithNoRowSelectedStopsTheSearchToo() {
        startedSearch();

        assertThat(pressEscapeElsewhere(WaveformFeatures.of(view).orElseThrow().panel())).isTrue();

        assertThat(engine.stops()).isEqualTo(1);
    }

    /** The window hangs the toolbar above its tabs, out of the view. */
    @Test
    void escInTheToolbarStopsTheSearchAndWithoutOneIsLeftAlone() {
        assertThat(pressEscapeElsewhere(view.toolBar())).isFalse();
        startedSearch();

        assertThat(pressEscapeElsewhere(view.toolBar())).isTrue();

        assertThat(engine.stops()).isEqualTo(1);
    }

    @Test
    void escInATreeOfTheLeftColumnStopsTheSearch() {
        startedSearch();

        view.escapeToCanvas();

        assertThat(engine.stops()).isEqualTo(1);
    }

    @Test
    void anEditOrAStartThatEndsTheSearchGivesNoNotice() {
        NetChangeRequest request = startedSearch();

        engine.ends(request, Outcome.STOPPED, 80);
        ticker.advance(200);

        assertThat(notices).isEmpty();
    }

    @Test
    void aFinalNoticeIsSaidOnceInTheView() {
        NetChangeRequest request = startedSearch();

        engine.ends(request, Outcome.STABLE, 90);
        ticker.advance(500);

        assertThat(notices).singleElement().asString().contains("no cambió: el circuito quedó estable");
    }

    @Test
    void whileItGoesOnTheActionsAreOffBecauseTheSimulationRuns() {
        startedSearch();

        assertThat(engine.asked()).hasSize(1);
        perform(features.advanceAction());
        assertThat(engine.asked()).as("a held key never piles up").hasSize(1);
    }

    @Test
    void disposeStopsTheSearchAndTakesTheEscClaimBack() {
        startedSearch();

        features.dispose();

        assertThat(engine.stops()).isEqualTo(1);
        assertThat(ticker.isRunning()).isFalse();
        for (CircuitCanvas pane : view.panes()) {
            assertThat(pane.isEscapeClaimed()).isFalse();
        }
    }
}
