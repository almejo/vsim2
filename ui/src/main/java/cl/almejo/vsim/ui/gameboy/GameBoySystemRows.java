package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem.Register;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.GameBoyCoreTexts;
import cl.almejo.vsim.ui.paint.GameBoySystemInspectorFace;
import cl.almejo.vsim.ui.paint.GameBoySystemInspectorFace.Meaning;
import cl.almejo.vsim.ui.paint.GameBoySystemTexts;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import net.miginfocom.swing.MigLayout;

import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What «Propiedades» shows for a «Sistema Game Boy»: its contents live (the panels the part draws, without the chip
 * around them), a legend of its colours, the registers (FF00, FF04–FF07, FF0F, FF50) with their value and what it
 * means now, the five flags and a line saying that IE lives in the core.
 */
public final class GameBoySystemRows implements PropertiesPanel.ComponentRows {

    /** The names of the face, the legend and the registers' table, for tests. */
    public static final String FACE_NAME = "gameBoySystem.face";
    public static final String LEGEND_NAME = "gameBoySystem.legend";
    public static final String REGISTERS_NAME = "gameBoySystem.registers";

    private static final int REFRESH_MILLISECONDS = 200;
    /** The start of the keys of the accessible name's formats. */
    private static final String ACCESSIBLE_KEY_PREFIX = "gameBoySystem.inspector.";
    /** The width the explanations wrap at, before the interface size. */
    private static final int ADDRESS_DIGITS = 4;
    private static final int RGB_MASK = 0xFFFFFF;
    private static final String LEGEND_KEY = "gameBoySystem.legend.";
    private static final String RAISED_DOT = "●";
    private static final String LOWERED_DOT = "○";

    private final GameBoyRowSources sources;

    /**
     * {@code scheme} gives the colours in use each time something is painted; {@code snapshots} the simulation's state
     * to show (a fixed one in a test).
     */
    public GameBoySystemRows(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                             Function<OpenDocument, SimulationSnapshot> snapshots) {
        this(new GameBoyRowSources(openDocument, scheme, snapshots));
    }

    GameBoySystemRows(GameBoyRowSources sources) {
        this.sources = sources;
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (!component.typeId().equals(StandardComponentTypes.GAME_BOY_SYSTEM)) {
            return;
        }
        addContent(component, rows, () -> GameBoyWrappedText.note("gameBoySystem.inspector.interruptEnable"));
    }

    /**
     * The rows of the system of {@code component}; {@code interruptEnable} gives what goes under the registers about
     * IE, which the system does not hold.
     */
    void addContent(Component component, PropertiesPanel.Rows rows, Supplier<java.awt.Component> interruptEnable) {
        rows.addSection(Messages.text("gameBoySystem.inspector.section"));
        rows.addWide(face(component));
        rows.addWide(GameBoyWrappedText.note("gameBoySystem.inspector.note"));
        rows.addSection(Messages.text("gameBoySystem.inspector.registers"));
        rows.addWide(new Details(component.id()));
        rows.addWide(interruptEnable.get());
        rows.addSection(Messages.text("gameBoySystem.inspector.legend"));
        rows.addWide(GameBoyLegend.of(LEGEND_NAME, Meaning.values(),
                meaning -> GameBoySystemInspectorFace.color(meaning, sources.colors()),
                meaning -> Messages.text(LEGEND_KEY + meaning.name().toLowerCase(Locale.ROOT))));
    }

    /** The system's contents with the latest state of the simulation, drawn again while it is on screen. */
    private GameBoyInspectorFaceView face(Component component) {
        ElementId componentId = component.id();
        return new GameBoyInspectorFaceView(FACE_NAME, GameBoySystemInspectorFace.size(),
                painter -> GameBoySystemInspectorFace.paint(painter, sources.stateOf(componentId), sources.colors()),
                () -> GameBoyInspectorFaceView.accessibleName(sources.openDocument(), componentId,
                        component.typeId(), ACCESSIBLE_KEY_PREFIX,
                        GameBoySystemInspectorFace.summary(sources.stateOf(componentId))));
    }

    /** The registers, each with its value and meaning now, and the flags: refreshed while on screen. */
    final class Details extends JPanel {

        private final transient ElementId componentId;
        private final transient List<JLabel> values = new ArrayList<>();
        private final transient List<JLabel> meanings = new ArrayList<>();
        private final transient List<JLabel> flagLabels = new ArrayList<>();

        Details(ElementId componentId) {
            super(new MigLayout("insets 0, gap 8 0, wrap 3", "[][][grow]"));
            this.componentId = componentId;
            setOpaque(false);
            setName(REGISTERS_NAME);
            for (Register register : Register.values()) {
                RegisterTableRows.add(this, GameBoyCoreTexts.hex(register.address(), ADDRESS_DIGITS),
                        GameBoySystemTexts.registerName(register), values, meanings);
            }
            for (int bit = 0; bit < GameBoySystem.FLAG_COUNT; bit++) {
                JLabel flag = new JLabel();
                flagLabels.add(flag);
                add(flag, bit == 0 ? "span 3, gaptop 10" : "span 3");
            }
            refresh();
            RefreshWhileShown.attach(this, REFRESH_MILLISECONDS, this::refresh);
        }

        /** Sets every text from the latest state; colours are read from the scheme now. */
        void refresh() {
            VisibleState state = sources.stateOf(componentId);
            GameBoySystemState shown = state instanceof GameBoySystemState system ? system
                    : (GameBoySystemState) GameBoySystemInspectorFace.sampleState();
            Register[] registers = Register.values();
            for (int index = 0; index < registers.length; index++) {
                values.get(index).setText(GameBoySystemTexts.byteText(GameBoySystemTexts.value(registers[index],
                        shown)));
                meanings.get(index).setText(GameBoyWrappedText.meaning(GameBoySystemTexts.meaning(registers[index],
                        shown)));
            }
            Color raisedColor = sources.colors().wireOne();
            for (int bit = 0; bit < flagLabels.size(); bit++) {
                boolean raised = (shown.registers().flags() >> bit & 1) != 0;
                flagLabels.get(bit).setText(GameBoyWrappedText.line(String.format(
                        "<font color='#%06X'>%s</font> %d %s: %s",
                        raisedColor.getRGB() & RGB_MASK, raised ? RAISED_DOT : LOWERED_DOT, bit,
                        GameBoySystemTexts.flagName(bit), GameBoySystemTexts.flagMeaning(bit))));
            }
        }
    }
}
