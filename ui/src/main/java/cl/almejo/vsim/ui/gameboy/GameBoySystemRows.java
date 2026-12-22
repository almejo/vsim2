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

import javax.accessibility.AccessibleContext;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What «Propiedades» shows for a «Sistema Game Boy»: its face in full, live, a legend of its colours, the registers
 * (FF00, FF04–FF07, FF0F, FF50) with their value and what it means now, the five flags and a line saying that IE
 * lives in the core.
 */
public final class GameBoySystemRows implements PropertiesPanel.ComponentRows {

    // CPD-OFF: the twin of GameBoyCoreRows (another task's file, not touched here); unify the two at merge
    /** The names of the face, the legend and the registers' table, for tests. */
    public static final String FACE_NAME = "gameBoySystem.face";
    public static final String LEGEND_NAME = "gameBoySystem.legend";
    public static final String REGISTERS_NAME = "gameBoySystem.registers";

    private static final int REFRESH_MILLISECONDS = 200;
    private static final int SWATCH_SIZE = 12;
    private static final int SWATCH_ARC = 3;
    /** The width the explanations wrap at, before the interface size. */
    private static final int NOTE_WIDTH = 220;
    private static final int UNSCALED_FACE_WIDTH = GameBoySystemInspectorFace.size().width;
    private static final int ADDRESS_DIGITS = 4;
    private static final float VALUE_FONT_SIZE = 12f;
    private static final int RGB_MASK = 0xFFFFFF;
    private static final String LEGEND_KEY = "gameBoySystem.legend.";
    private static final String RAISED_DOT = "●";
    private static final String LOWERED_DOT = "○";

    private final OpenDocument openDocument;
    private final Supplier<ColorScheme> scheme;
    private final Function<OpenDocument, SimulationSnapshot> snapshots;

    /**
     * {@code scheme} gives the colours in use each time something is painted; {@code snapshots} the simulation's state
     * to show (a fixed one in a test).
     */
    public GameBoySystemRows(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                             Function<OpenDocument, SimulationSnapshot> snapshots) {
        this.openDocument = Objects.requireNonNull(openDocument, "openDocument");
        this.scheme = Objects.requireNonNull(scheme, "scheme");
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (!component.typeId().equals(StandardComponentTypes.GAME_BOY_SYSTEM)) {
            return;
        }
        rows.addSection(Messages.text("gameBoySystem.inspector.section"));
        rows.addWide(new Face(component.id()));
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
            legend.add(new Swatch(meaning));
            legend.add(new JLabel(Messages.text(LEGEND_KEY + meaning.name().toLowerCase(
                    Locale.ROOT))));
        }
        return legend;
    }

    private VisibleState stateOf(ElementId componentId) {
        return snapshots.apply(openDocument).componentState(componentId.value());
    }

    /** A little square in the colour of {@code meaning}, read from the scheme each time it is painted. */
    private final class Swatch extends JComponent {

        private final transient Meaning meaning;

        Swatch(Meaning meaning) {
            this.meaning = meaning;
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(UIScale.scale(SWATCH_SIZE), UIScale.scale(SWATCH_SIZE));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Color color = GameBoySystemInspectorFace.color(meaning, scheme.get());
            graphics.setColor(color);
            int size = UIScale.scale(SWATCH_SIZE);
            graphics.fillRoundRect(0, 0, size, size, UIScale.scale(SWATCH_ARC), UIScale.scale(SWATCH_ARC));
        }
    }

    /** The registers, each with its value and meaning now, and the flags: refreshed while on screen. */
    final class Details extends JPanel {

        private final transient ElementId componentId;
        private final transient List<JLabel> values = new ArrayList<>();
        private final transient List<JLabel> meanings = new ArrayList<>();
        private final transient List<JLabel> flagLabels = new ArrayList<>();
        private final Timer refresh = new Timer(REFRESH_MILLISECONDS, event -> refresh());

        Details(ElementId componentId) {
            super(new MigLayout("insets 0, gap 6 0, wrap 2", "[][grow, right]"));
            this.componentId = componentId;
            setOpaque(false);
            setName(REGISTERS_NAME);
            for (Register register : Register.values()) {
                add(new JLabel(GameBoyCoreTexts.hex(register.address(), ADDRESS_DIGITS) + "  "
                        + GameBoySystemTexts.registerName(register)));
                JLabel value = new JLabel();
                value.setFont(new Font(Font.MONOSPACED, Font.BOLD, UIScale.scale(Math.round(VALUE_FONT_SIZE))));
                values.add(value);
                add(value);
                JLabel meaning = new JLabel();
                meanings.add(meaning);
                add(meaning, "span 2, gapbottom 4");
            }
            for (int bit = 0; bit < GameBoySystem.FLAG_COUNT; bit++) {
                JLabel flag = new JLabel();
                flagLabels.add(flag);
                add(flag, bit == 0 ? "span 2, gaptop 8" : "span 2");
            }
            refresh();
        }

        /** Sets every text from the latest state; colours are read from the scheme now. */
        void refresh() {
            VisibleState state = stateOf(componentId);
            GameBoySystemState shown = state instanceof GameBoySystemState system ? system
                    : (GameBoySystemState) GameBoySystemInspectorFace.sampleState();
            Register[] registers = Register.values();
            for (int index = 0; index < registers.length; index++) {
                values.get(index).setText(GameBoySystemTexts.byteText(GameBoySystemTexts.value(registers[index],
                        shown)));
                meanings.get(index).setText("<html><body style='width: " + UIScale.scale(NOTE_WIDTH) + "px'>"
                        + GameBoySystemTexts.meaning(registers[index], shown));
            }
            Color raisedColor = scheme.get().wireOne();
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

    /** The face of the part with the latest state of the simulation, drawn again while it is on screen. */
    final class Face extends JComponent {

        private final transient ElementId componentId;
        private final Timer refresh = new Timer(REFRESH_MILLISECONDS, event -> tick());

        Face(ElementId componentId) {
            this.componentId = componentId;
            setName(FACE_NAME);
            setOpaque(false);
            refresh();
        }

        /** As wide as the face is at the interface's size and as tall as it needs to be at the width it was given. */
        @Override
        public Dimension getPreferredSize() {
            double interfaceScale = UIScale.scale(1f);
            int width = (int) Math.round(UNSCALED_FACE_WIDTH * interfaceScale);
            int availableWidth = getWidth() > 0 ? getWidth() : width;
            double scale = GameBoySystemInspectorFace.scaleFor(availableWidth, interfaceScale);
            return new Dimension(width, (int) Math.ceil(GameBoySystemInspectorFace.size().height * scale));
        }

        @Override
        public void setBounds(int x, int y, int width, int height) {
            boolean widthChanged = width != getWidth();
            super.setBounds(x, y, width, height);
            if (widthChanged) {
                revalidate();
            }
        }

        @Override
        public AccessibleContext getAccessibleContext() {
            if (accessibleContext == null) {
                accessibleContext = new AccessibleJComponent() { };
            }
            return accessibleContext;
        }

        /**
         * The accessible name: the part's type, then the label the user gave it (when it has one), then its state. Set
         * here, by the refresh timer, and not when a reader asks for it.
         */
        void refresh() {
            String typeName = Messages.componentName(StandardComponentTypes.GAME_BOY_SYSTEM);
            String label = openDocument.document().component(componentId).map(Component::label).orElse("");
            String summary = GameBoySystemInspectorFace.summary(stateOf(componentId));
            getAccessibleContext().setAccessibleName(label.isBlank()
                    ? Messages.format("gameBoySystem.inspector.accessibleName", typeName, summary)
                    : Messages.format("gameBoySystem.inspector.accessibleNameLabelled", typeName, label, summary));
        }

        private void tick() {
            refresh();
            repaint();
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

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D painter = (Graphics2D) graphics.create();
            painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            painter.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            double scale = GameBoySystemInspectorFace.scaleFor(getWidth(), UIScale.scale(1f));
            painter.scale(scale, scale);
            GameBoySystemInspectorFace.paint(painter, Messages.text("gameBoySystem.inspector.section"),
                    stateOf(componentId), scheme.get());
            painter.dispose();
        }
    }
    // CPD-ON
}
