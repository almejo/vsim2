package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.GameBoyCoreInspectorFace;
import cl.almejo.vsim.ui.paint.GameBoyCoreInspectorFace.Meaning;
import cl.almejo.vsim.ui.panels.PropertiesPanel;

import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What «Propiedades» shows for a «Núcleo Game Boy (SM83)»: its contents live (the panels the part draws, in full,
 * without the chip around them), the «RAM alta interna» when it has one, and a legend that says what every colour of
 * it means (changed this cycle, read, write, flag at 1, stopped).
 */
public final class GameBoyCoreRows implements PropertiesPanel.ComponentRows {

    /** The name of the face, for tests. */
    public static final String FACE_NAME = "gameBoyCore.face";
    /** The name of the legend, for tests. */
    public static final String LEGEND_NAME = "gameBoyCore.legend";

    /** The start of the keys of the accessible name's formats. */
    private static final String ACCESSIBLE_KEY_PREFIX = "gameBoyCore.inspector.";
    /** The width the explanation under the face wraps at, before the interface size. */

    private final GameBoyRowSources sources;

    /**
     * {@code scheme} gives the colours in use each time something is painted; {@code snapshots} the simulation's state
     * to show (a fixed one in a test).
     */
    public GameBoyCoreRows(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                           Function<OpenDocument, SimulationSnapshot> snapshots) {
        this(new GameBoyRowSources(openDocument, scheme, snapshots));
    }

    GameBoyCoreRows(GameBoyRowSources sources) {
        this.sources = sources;
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (!component.typeId().equals(StandardComponentTypes.GAME_BOY_CORE)) {
            return;
        }
        addContent(component, rows, GameBoyCoreTypes.YES.equals(sources.openDocument().registry().typeOf(component)
                .resolveParameters(component.parameters()).get(GameBoyCoreTypes.INTERNAL_HIGH_RAM)));
    }

    /** The rows of the core of {@code component}, with the «RAM alta interna» when {@code highRam}. */
    void addContent(Component component, PropertiesPanel.Rows rows, boolean highRam) {
        rows.addSection(Messages.text("gameBoyCore.inspector.section"));
        rows.addWide(face(component));
        rows.addWide(GameBoyWrappedText.note("gameBoyCore.inspector.note"));
        if (highRam) {
            rows.addSection(Messages.text("gameBoyCore.inspector.highRam"));
            rows.addWide(new GameBoyCoreHighRamPanel(() -> sources.stateOf(component.id())));
        }
        rows.addSection(Messages.text("gameBoyCore.inspector.legend"));
        rows.addWide(GameBoyLegend.of(LEGEND_NAME, Meaning.values(),
                meaning -> GameBoyCoreInspectorFace.color(meaning, sources.colors()),
                meaning -> Messages.text(legendKey(meaning))));
    }

    private static String legendKey(Meaning meaning) {
        return switch (meaning) {
            case CHANGED -> "gameBoyCore.legend.changed";
            case READ -> "gameBoyCore.legend.read";
            case WRITE -> "gameBoyCore.legend.write";
            case FLAG -> "gameBoyCore.legend.flag";
            case STOPPED -> "gameBoyCore.legend.stopped";
        };
    }

    /** The core's contents with the latest state of the simulation, drawn again while it is on screen. */
    private GameBoyInspectorFaceView face(Component component) {
        ElementId componentId = component.id();
        return new GameBoyInspectorFaceView(FACE_NAME, GameBoyCoreInspectorFace.size(),
                painter -> GameBoyCoreInspectorFace.paint(painter, sources.stateOf(componentId), sources.colors()),
                () -> GameBoyInspectorFaceView.accessibleName(sources.openDocument(), componentId,
                        component.typeId(), ACCESSIBLE_KEY_PREFIX,
                        GameBoyCoreInspectorFace.summary(sources.stateOf(componentId))));
    }
}
