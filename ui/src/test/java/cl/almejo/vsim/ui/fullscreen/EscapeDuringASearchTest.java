package cl.almejo.vsim.ui.fullscreen;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.stepping.SearchForTests;
import cl.almejo.vsim.ui.waveform.ProbeActions;
import cl.almejo.vsim.ui.waveform.WaveformFeatures;
import cl.almejo.vsim.ui.waveform.WaveformsExtension;
import cl.almejo.vsim.ui.window.EditorView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.addWire;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Esc in presentation mode while «hasta que cambie un cable» looks for a change: it stops the search and the mode
 * stays, whatever has the focus; the next Esc leaves.
 */
class EscapeDuringASearchTest {

    private FullScreenFixture fixture;
    private EditorView view;
    private SearchForTests search;

    @BeforeEach
    void create() {
        Messages.initialize(Messages.SPANISH);
        fixture = new FullScreenFixture(List.of(new WaveformsExtension(
                (parent, title, message, initialText) -> Optional.empty(), (parent, message) -> { })));
        view = fixture.addTab();
        OpenDocument openDocument = view.openDocument();
        Component clock = place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of("time-up", 3, "time-down", 2));
        GridPoint pin = openDocument.registry().typeOf(clock).pinLocation(clock, 0);
        Wire wire = addWire(openDocument, pin.x(), pin.y(), pin.x() + 6, pin.y());
        openDocument.pause();
        awaitSimulation(openDocument);
        view.selection().select(wire.id());
        new ProbeActions(openDocument).addSelection(List.of(wire.id())); // the bottom edge has something to show
        view.bottomDock().showDock();
        search = new SearchForTests(view, new ManualFrameTicker());
        fixture.features.enter();
        fixture.layOut();
    }

    @AfterEach
    void close() {
        search.dispose();
        fixture.close();
    }

    /** What the focus manager does with Esc: the dispatcher first, then the component, then the post-processor. */
    private void pressEscapeOn(java.awt.Component focused) {
        KeyEvent event = new KeyEvent(focused, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_ESCAPE,
                KeyEvent.CHAR_UNDEFINED);
        EscapeToLeave escape = fixture.features.escape();
        if (escape.dispatchKeyEvent(event)) {
            return;
        }
        if (focused instanceof CircuitCanvas canvas) {
            for (KeyListener listener : canvas.getKeyListeners()) {
                listener.keyPressed(event);
            }
        }
        if (!event.isConsumed() && SwingUtilities.processKeyBindings(event)) {
            event.consume(); // as a component does with a key one of its bindings took
        }
        escape.postProcessKeyEvent(event);
    }

    private void assertEscapeStopsTheSearchAndTheNextOneLeaves(java.awt.Component focused) {
        search.start();

        pressEscapeOn(focused);

        assertThat(search.stops()).isEqualTo(1);
        assertThat(fixture.features.isActive()).as("the mode stays").isTrue();
        search.endsStopped();
        pressEscapeOn(focused);
        assertThat(search.stops()).isEqualTo(1);
        assertThat(fixture.features.isActive()).isFalse();
    }

    @Test
    void inTheWaveformsItStopsTheSearchWithoutLeaving() {
        assertEscapeStopsTheSearchAndTheNextOneLeaves(WaveformFeatures.of(view).orElseThrow().panel());
    }

    @Test
    void onTheCanvasItStopsTheSearchWithoutLeaving() {
        assertEscapeStopsTheSearchAndTheNextOneLeaves(view.canvas());
    }

    @Test
    void onTheToolbarBehindTheTopEdgeItStopsTheSearchWithoutLeaving() {
        assertEscapeStopsTheSearchAndTheNextOneLeaves(view.toolBar());
    }

    /** The part's capture ends with the first Esc, as in the normal window; the search with the second. */
    @Test
    void withAPartThatHasTheKeyboardTheModeStaysToo() {
        Component keyboard = place(view.openDocument(), StandardComponentTypes.KEYBOARD, 10, 10, Map.of());
        search.start();
        view.keyboardCapture().capture(keyboard.id().value());

        pressEscapeOn(view.canvas());

        assertThat(view.keyboardCapture().captured()).isEmpty();
        assertThat(fixture.features.isActive()).isTrue();
        pressEscapeOn(view.canvas());
        assertThat(search.stops()).isEqualTo(1);
        assertThat(fixture.features.isActive()).isTrue();
    }
}
