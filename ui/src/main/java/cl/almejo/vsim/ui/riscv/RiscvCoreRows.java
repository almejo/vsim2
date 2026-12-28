package cl.almejo.vsim.ui.riscv;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.gameboy.GameBoyLegend;
import cl.almejo.vsim.ui.gameboy.GameBoyRowSources;
import cl.almejo.vsim.ui.gameboy.GameBoyWrappedText;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PanelColor;
import cl.almejo.vsim.ui.paint.RiscvCoreInspectorFace;
import cl.almejo.vsim.ui.paint.RiscvCoreInspectorFace.Meaning;
import cl.almejo.vsim.ui.panels.PropertiesPanel;

import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What «Propiedades» shows for a «CPU RISC-V»: the panels of the part live, every control register with its value, and
 * a legend that says what every colour means.
 */
public final class RiscvCoreRows implements PropertiesPanel.ComponentRows {

    /** The name of the face, for tests. */
    public static final String FACE_NAME = "riscvCore.face";
    /** The name of the legend, for tests. */
    public static final String LEGEND_NAME = "riscvCore.legend";

    /** The start of the keys of the accessible name's formats. */
    private static final String ACCESSIBLE_KEY_PREFIX = "riscvCore.inspector.";
    private static final String LEGEND_PREFIX = "riscvCore.legend.";

    private final GameBoyRowSources sources;

    /**
     * {@code scheme} gives the colours in use each time something is painted; {@code snapshots} the simulation's state
     * to show (a fixed one in a test).
     */
    public RiscvCoreRows(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                         Function<OpenDocument, SimulationSnapshot> snapshots) {
        sources = new GameBoyRowSources(openDocument, scheme, snapshots);
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (!component.typeId().equals(StandardComponentTypes.RISCV_CORE)) {
            return;
        }
        rows.addSection(Messages.text("riscvCore.inspector.section"));
        rows.addWide(sources.viewOf(component, new GameBoyRowSources.Face(FACE_NAME, RiscvCoreInspectorFace.size(),
                RiscvCoreInspectorFace::paint, ACCESSIBLE_KEY_PREFIX, RiscvCoreInspectorFace::summary)));
        rows.addWide(GameBoyWrappedText.note("riscvCore.inspector.note"));
        rows.addSection(Messages.text("riscvCore.inspector.csr"));
        rows.addWide(new CsrTable(() -> sources.stateOf(component.id())));
        rows.addSection(Messages.text("riscvCore.inspector.legend"));
        rows.addWide(GameBoyLegend.of(LEGEND_NAME, Meaning.values(),
                meaning -> meaning.panelColor().color(sources.colors()),
                meaning -> Messages.text(PanelColor.legendKey(LEGEND_PREFIX, meaning))));
    }
}
