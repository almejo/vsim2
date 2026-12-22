package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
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

import javax.accessibility.AccessibleContext;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.Objects;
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

    private static final int REFRESH_MILLISECONDS = 200;
    private static final int SWATCH_SIZE = 12;
    private static final int SWATCH_ARC = 3;
    /** The width the explanation under the face wraps at, before the interface size. */
    private static final int NOTE_WIDTH = 220;
    private static final int UNSCALED_FACE_WIDTH = GameBoyCoreInspectorFace.size().width;

    private final OpenDocument openDocument;
    private final Supplier<ColorScheme> scheme;
    private final Function<OpenDocument, SimulationSnapshot> snapshots;

    /**
     * {@code scheme} gives the colours in use each time something is painted; {@code snapshots} the simulation's state
     * to show (a fixed one in a test).
     */
    public GameBoyCoreRows(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                           Function<OpenDocument, SimulationSnapshot> snapshots) {
        this.openDocument = Objects.requireNonNull(openDocument, "openDocument");
        this.scheme = Objects.requireNonNull(scheme, "scheme");
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (!component.typeId().equals(StandardComponentTypes.GAME_BOY_CORE)) {
            return;
        }
        rows.addSection(Messages.text("gameBoyCore.inspector.section"));
        rows.addWide(new Face(component.id()));
        JLabel note = new JLabel("<html><body style='width: " + UIScale.scale(NOTE_WIDTH) + "px'>"
                + Messages.text("gameBoyCore.inspector.note"));
        rows.addWide(note);
        if (GameBoyCoreTypes.YES.equals(openDocument.registry().typeOf(component).resolveParameters(
                component.parameters()).get(GameBoyCoreTypes.INTERNAL_HIGH_RAM))) {
            rows.addSection(Messages.text("gameBoyCore.inspector.highRam"));
            rows.addWide(new GameBoyCoreHighRamPanel(() -> snapshots.apply(openDocument).componentState(
                    component.id().value())));
        }
        rows.addSection(Messages.text("gameBoyCore.inspector.legend"));
        rows.addWide(legend());
    }

    private JPanel legend() {
        JPanel legend = new JPanel(new MigLayout("insets 0, gap 6 2, wrap 2", "[][grow]"));
        legend.setOpaque(false);
        legend.setName(LEGEND_NAME);
        for (Meaning meaning : Meaning.values()) {
            legend.add(new Swatch(meaning));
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
            Color color = GameBoyCoreInspectorFace.color(meaning, scheme.get());
            graphics.setColor(color);
            int size = UIScale.scale(SWATCH_SIZE);
            graphics.fillRoundRect(0, 0, size, size, UIScale.scale(SWATCH_ARC), UIScale.scale(SWATCH_ARC));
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
            double scale = GameBoyCoreInspectorFace.scaleFor(availableWidth, interfaceScale);
            return new Dimension(width, (int) Math.ceil(GameBoyCoreInspectorFace.size().height * scale));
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
            String typeName = Messages.componentName(StandardComponentTypes.GAME_BOY_CORE);
            String label = openDocument.document().component(componentId).map(Component::label).orElse("");
            String summary = GameBoyCoreInspectorFace.summary(state());
            getAccessibleContext().setAccessibleName(label.isBlank()
                    ? Messages.format("gameBoyCore.inspector.accessibleName", typeName, summary)
                    : Messages.format("gameBoyCore.inspector.accessibleNameLabelled", typeName, label, summary));
        }

        private void tick() {
            refresh();
            repaint();
        }

        private VisibleState state() {
            return snapshots.apply(openDocument).componentState(componentId.value());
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
            VisibleState shown = state();
            double scale = GameBoyCoreInspectorFace.scaleFor(getWidth(), UIScale.scale(1f));
            painter.scale(scale, scale);
            GameBoyCoreInspectorFace.paint(painter, shown, scheme.get());
            painter.dispose();
        }
    }
}
