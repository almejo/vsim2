package cl.almejo.vsim.ui.cpu6502;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.gameboy.GameBoyInspectorFaceView;
import cl.almejo.vsim.ui.gameboy.GameBoyLegend;
import cl.almejo.vsim.ui.gameboy.GameBoyRowSources;
import cl.almejo.vsim.ui.gameboy.GameBoyWrappedText;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.Cpu6502InspectorFace;
import cl.almejo.vsim.ui.paint.Cpu6502InspectorFace.Meaning;
import cl.almejo.vsim.ui.panels.PropertiesPanel;

import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What «Propiedades» shows for a «CPU 6502 (W65C02S)»: its panels live and in full, whatever the part shows, and what
 * every colour of them means.
 */
public final class Cpu6502Rows implements PropertiesPanel.ComponentRows {

    /** The names of the face and of the legend, for tests. */
    public static final String FACE_NAME = "cpu6502.face";
    public static final String LEGEND_NAME = "cpu6502.legend";
    private static final String LEGEND_PREFIX = "cpu6502.legend.";

    private final GameBoyRowSources sources;

    /**
     * {@code scheme} gives the colours in use each time something is painted; {@code snapshots} the simulation's state
     * to show (a fixed one in a test).
     */
    public Cpu6502Rows(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                       Function<OpenDocument, SimulationSnapshot> snapshots) {
        sources = new GameBoyRowSources(openDocument, scheme, snapshots);
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (!component.typeId().equals(StandardComponentTypes.CPU_6502)) {
            return;
        }
        rows.addSection(Messages.text("cpu6502.inspector.section"));
        rows.addWide(new GameBoyInspectorFaceView(FACE_NAME, Cpu6502InspectorFace.size(),
                painter -> Cpu6502InspectorFace.paint(painter, sources.stateOf(component.id()), sources.colors()),
                () -> GameBoyInspectorFaceView.accessibleName(sources.openDocument(), component.id(),
                        component.typeId(), "cpu6502.inspector.",
                        Cpu6502InspectorFace.summary(sources.stateOf(component.id())))));
        rows.addWide(GameBoyWrappedText.note("cpu6502.inspector.note"));
        rows.addSection(Messages.text("cpu6502.inspector.legend"));
        rows.addWide(GameBoyLegend.of(LEGEND_NAME, Meaning.values(),
                meaning -> Cpu6502InspectorFace.color(meaning, sources.colors()),
                meaning -> Messages.text(LEGEND_PREFIX + meaning.name())));
    }
}
