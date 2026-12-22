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
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.JLabel;
import javax.swing.JPanel;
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
    private static final int NOTE_WIDTH = 220;

    private final GameBoyRowSources sources;

    /**
     * {@code scheme} gives the colours in use each time something is painted; {@code snapshots} the simulation's state
     * to show (a fixed one in a test).
     */
    public GameBoyCoreRows(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                           Function<OpenDocument, SimulationSnapshot> snapshots) {
        sources = new GameBoyRowSources(openDocument, scheme, snapshots);
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (!component.typeId().equals(StandardComponentTypes.GAME_BOY_CORE)) {
            return;
        }
        rows.addSection(Messages.text("gameBoyCore.inspector.section"));
        rows.addWide(face(component.id()));
        JLabel note = new JLabel("<html><body style='width: " + UIScale.scale(NOTE_WIDTH) + "px'>"
                + Messages.text("gameBoyCore.inspector.note"));
        rows.addWide(note);
        if (GameBoyCoreTypes.YES.equals(sources.openDocument().registry().typeOf(component).resolveParameters(
                component.parameters()).get(GameBoyCoreTypes.INTERNAL_HIGH_RAM))) {
            rows.addSection(Messages.text("gameBoyCore.inspector.highRam"));
            rows.addWide(new GameBoyCoreHighRamPanel(() -> sources.stateOf(component.id())));
        }
        rows.addSection(Messages.text("gameBoyCore.inspector.legend"));
        rows.addWide(legend());
    }

    private JPanel legend() {
        JPanel legend = new JPanel(new MigLayout("insets 0, gap 6 2, wrap 2", "[][grow]"));
        legend.setOpaque(false);
        legend.setName(LEGEND_NAME);
        for (Meaning meaning : Meaning.values()) {
            legend.add(new ColourSwatch(() -> GameBoyCoreInspectorFace.color(meaning, sources.colors())));
            legend.add(new JLabel(Messages.text(legendKey(meaning))));
        }
        return legend;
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
    private GameBoyInspectorFaceView face(ElementId componentId) {
        return new GameBoyInspectorFaceView(FACE_NAME, GameBoyCoreInspectorFace.size(),
                painter -> GameBoyCoreInspectorFace.paint(painter, sources.stateOf(componentId), sources.colors()),
                () -> GameBoyInspectorFaceView.accessibleName(sources.openDocument(), componentId,
                        StandardComponentTypes.GAME_BOY_CORE, ACCESSIBLE_KEY_PREFIX,
                        GameBoyCoreInspectorFace.summary(sources.stateOf(componentId))));
    }
}
