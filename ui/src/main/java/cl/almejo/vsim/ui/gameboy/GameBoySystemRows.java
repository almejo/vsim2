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
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Font;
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
    private static final int NOTE_WIDTH = 220;
    private static final int ADDRESS_DIGITS = 4;
    private static final float VALUE_FONT_SIZE = 12f;
    private static final int MEANING_WIDTH = 200;
    private static final float MEANING_FONT_SHARE = 0.92f;
    private static final double DIM_SHARE = 0.4;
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
        sources = new GameBoyRowSources(openDocument, scheme, snapshots);
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (!component.typeId().equals(StandardComponentTypes.GAME_BOY_SYSTEM)) {
            return;
        }
        rows.addSection(Messages.text("gameBoySystem.inspector.section"));
        rows.addWide(face(component.id()));
        rows.addWide(note("gameBoySystem.inspector.note"));
        rows.addSection(Messages.text("gameBoySystem.inspector.registers"));
        rows.addWide(new Details(component.id()));
        rows.addWide(note("gameBoySystem.inspector.interruptEnable"));
        rows.addSection(Messages.text("gameBoySystem.inspector.legend"));
        rows.addWide(legend());
    }

    private static JLabel note(String key) {
        return new JLabel("<html><body style='width: " + UIScale.scale(NOTE_WIDTH) + "px'>" + Messages.text(key));
    }

    private JPanel legend() {
        JPanel legend = new JPanel(new MigLayout("insets 0, gap 6 2, wrap 2", "[][grow]"));
        legend.setOpaque(false);
        legend.setName(LEGEND_NAME);
        for (Meaning meaning : Meaning.values()) {
            legend.add(new ColourSwatch(() -> GameBoySystemInspectorFace.color(meaning, sources.colors())));
            legend.add(new JLabel(Messages.text(LEGEND_KEY + meaning.name().toLowerCase(
                    Locale.ROOT))));
        }
        return legend;
    }

    /** The system's contents with the latest state of the simulation, drawn again while it is on screen. */
    private GameBoyInspectorFaceView face(ElementId componentId) {
        return new GameBoyInspectorFaceView(FACE_NAME, GameBoySystemInspectorFace.size(),
                painter -> GameBoySystemInspectorFace.paint(painter, sources.stateOf(componentId), sources.colors()),
                () -> GameBoyInspectorFaceView.accessibleName(sources.openDocument(), componentId,
                        StandardComponentTypes.GAME_BOY_SYSTEM, ACCESSIBLE_KEY_PREFIX,
                        GameBoySystemInspectorFace.summary(sources.stateOf(componentId))));
    }

    /** The registers, each with its value and meaning now, and the flags: refreshed while on screen. */
    final class Details extends JPanel {

        private final transient ElementId componentId;
        private final transient List<JLabel> values = new ArrayList<>();
        private final transient List<JLabel> meanings = new ArrayList<>();
        private final transient List<JLabel> flagLabels = new ArrayList<>();
        private final Timer refresh = new Timer(REFRESH_MILLISECONDS, event -> refresh());

        Details(ElementId componentId) {
            super(new MigLayout("insets 0, gap 8 0, wrap 3", "[][][grow]"));
            this.componentId = componentId;
            setOpaque(false);
            setName(REGISTERS_NAME);
            Font monospaced = new Font(Font.MONOSPACED, Font.PLAIN, UIScale.scale(Math.round(VALUE_FONT_SIZE)));
            for (Register register : Register.values()) {
                JLabel address = new DimLabel(GameBoyCoreTexts.hex(register.address(), ADDRESS_DIGITS));
                address.setFont(monospaced);
                add(address, "gaptop 4");
                add(new JLabel(GameBoySystemTexts.registerName(register)), "gaptop 4");
                JLabel value = new JLabel();
                value.setFont(monospaced.deriveFont(Font.BOLD));
                values.add(value);
                add(value, "gaptop 4");
                JLabel meaning = new DimLabel("");
                meaning.setFont(meaning.getFont().deriveFont(meaning.getFont().getSize2D() * MEANING_FONT_SHARE));
                meanings.add(meaning);
                add(meaning, "skip 1, span 2");
            }
            for (int bit = 0; bit < GameBoySystem.FLAG_COUNT; bit++) {
                JLabel flag = new JLabel();
                flagLabels.add(flag);
                add(flag, bit == 0 ? "span 3, gaptop 10" : "span 3");
            }
            refresh();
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
                meanings.get(index).setText("<html><body style='width: " + UIScale.scale(MEANING_WIDTH) + "px'>"
                        + GameBoySystemTexts.meaning(registers[index], shown));
            }
            Color raisedColor = sources.colors().wireOne();
            for (int bit = 0; bit < flagLabels.size(); bit++) {
                boolean raised = (shown.registers().flags() >> bit & 1) != 0;
                flagLabels.get(bit).setText(String.format("<html><font color='#%06X'>%s</font> %d %s: %s",
                        raisedColor.getRGB() & RGB_MASK, raised ? RAISED_DOT : LOWERED_DOT, bit,
                        GameBoySystemTexts.flagName(bit), GameBoySystemTexts.flagMeaning(bit)));
            }
        }

        @Override
        public void addNotify() {
            super.addNotify();
            refresh.start();
        }

        @Override
        public void removeNotify() {
            refresh.stop();
            super.removeNotify();
        }
    }

    /** A label in a quieter colour: halfway to the background, read from the look and feel when painted. */
    private static final class DimLabel extends JLabel {

        DimLabel(String text) {
            super(text);
        }

        @Override
        public Color getForeground() {
            Color text = UIManager.getColor("Label.foreground");
            Color background = UIManager.getColor("Panel.background");
            if (text == null || background == null) {
                return super.getForeground();
            }
            return new Color(mix(text.getRed(), background.getRed()), mix(text.getGreen(), background.getGreen()),
                    mix(text.getBlue(), background.getBlue()));
        }

        private static int mix(int text, int background) {
            return (int) Math.round(text + (background - text) * DIM_SHARE);
        }
    }
}
