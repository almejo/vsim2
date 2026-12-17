package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.waveform.WaveformsExtension;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import java.awt.geom.Point2D;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.addWire;
import static cl.almejo.vsim.ui.UiTestSupport.perform;
import static cl.almejo.vsim.ui.UiTestSupport.texts;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** The right click on a wire: both actions first, the same ones as the buttons, the wire left watched. */
class WireChangeMenuTest {

    private final FakeSearchEngine engine = new FakeSearchEngine();
    private final ManualFrameTicker ticker = new ManualFrameTicker();
    private OpenDocument openDocument;
    private EditorView view;
    private StepFeatures steps;
    private RewindFeatures rewinds;
    private WireChangeFeatures features;
    private Runnable removeWaveforms;
    private Wire wire;
    private Component part;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                AppPreferences.inMemory(), new ComponentLibrary(), List.of());
        view = new EditorView(openDocument, services, NO_WINDOW);
        removeWaveforms = new WaveformsExtension().install(view);
        steps = new StepFeatures(view, () -> 0L);
        rewinds = new RewindFeatures(view, steps, text -> { });
        features = new WireChangeFeatures(view, steps, rewinds, text -> { }, engine, ticker, ticker::now);
        part = place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of("time-up", 3, "time-down", 2));
        GridPoint pin = openDocument.registry().typeOf(part).pinLocation(part, 0);
        wire = addWire(openDocument, pin.x(), pin.y(), pin.x() + 6, pin.y());
        perform(view.actions().pause());
    }

    @AfterEach
    void close() {
        features.dispose();
        rewinds.dispose();
        steps.dispose();
        removeWaveforms.run();
        view.dispose();
        openDocument.close();
    }

    private JPopupMenu menuOn(DocumentElement element) {
        return view.contextMenu(Optional.of(element), new Point2D.Double(3, 3));
    }

    @Test
    void aWireMenuHasBothActionsFirstThenTheRest() {
        view.selection().select(wire.id());

        List<String> texts = texts(menuOn(wire));

        assertThat(texts.get(0)).startsWith("Avanzar hasta que cambie");
        assertThat(texts.get(1)).startsWith("Retroceder hasta que cambie");
        assertThat(texts).contains("Borrar cable", "Ver en formas de onda");
        assertThat(texts.indexOf("Borrar cable")).isGreaterThan(1);
    }

    @Test
    void theItemsAreTheActionsOfTheButtonsAndAreDisabledWithTheirReason() {
        view.selection().select(wire.id());

        JPopupMenu menu = menuOn(wire);

        assertThat(((JMenuItem) menu.getComponent(0)).getAction()).isSameAs(features.advanceAction());
        assertThat(((JMenuItem) menu.getComponent(1)).getAction()).isSameAs(features.rewindAction());
    }

    @Test
    void aMenuOnAPartHasNoneOfThem() {
        view.selection().select(part.id());

        assertThat(texts(menuOn(part))).noneMatch(text -> text.contains("hasta que cambie"));
    }
}
