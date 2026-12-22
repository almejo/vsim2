package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyVideoPartState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideo;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoEvent;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.GameBoyVideoFace;
import cl.almejo.vsim.ui.paint.GameBoyVideoTexts;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.accessibility.AccessibleContext;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What «Propiedades» shows for a «Video Game Boy» (mockup 2026-12-21): its face, live and the same as the part draws,
 * the legend of every colour it uses, and the inspector's tabs: «Registros» (FF40–FF4B, their value and what they
 * mean) and the viewers of the tiles, the background and the sprites.
 */
public final class GameBoyVideoRows implements PropertiesPanel.ComponentRows {

    /** The names of the face, the legend and the tabs, for tests. */
    public static final String FACE_NAME = "gameBoyVideo.face";
    public static final String LEGEND_NAME = "gameBoyVideo.legend";
    public static final String TABS_NAME = "gameBoyVideo.tabs";

    private static final int REFRESH_MILLISECONDS = 200;
    /** The legend's keys: this and the name of a {@link GameBoyVideoFace.Meaning}. */
    private static final String LEGEND_PREFIX = "gameBoyVideo.legend.";
    /** The keys of the «Registros» columns' headers. */
    private static final List<String> HEADERS = List.of("gameBoyVideo.registers.address",
            "gameBoyVideo.registers.name", "gameBoyVideo.registers.value", "gameBoyVideo.registers.meaning");
    /** Room around the face, before the interface size. */
    private static final int FACE_MARGIN = 6;
    /** What a part nobody simulates shows: the video as it starts. */
    private static final GameBoyVideoPartState RESTING = new GameBoyVideoPartState(GameBoyVideoEvent.NONE, 0,
            new GameBoyVideo().state());

    /**
     * Where the rows read from: the document (for the part's label), the colours in use each time something is
     * painted, and the simulation's state to show (a fixed one in a test).
     */
    private record Sources(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                           Function<OpenDocument, SimulationSnapshot> snapshots) {

        Sources {
            Objects.requireNonNull(openDocument, "openDocument");
            Objects.requireNonNull(scheme, "scheme");
            Objects.requireNonNull(snapshots, "snapshots");
        }
    }

    private final Sources sources;

    /**
     * {@code scheme} gives the colours in use each time something is painted; {@code snapshots} the simulation's state
     * to show (a fixed one in a test).
     */
    public GameBoyVideoRows(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                            Function<OpenDocument, SimulationSnapshot> snapshots) {
        sources = new Sources(openDocument, scheme, snapshots);
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (!StandardComponentTypes.GAME_BOY_VIDEO.equals(component.typeId())) {
            return;
        }
        rows.addSection(Messages.text("gameBoyVideo.inspector.section"));
        rows.addWide(new Face(component.id()));
        rows.addSection(Messages.text("gameBoyVideo.inspector.legend"));
        rows.addWide(legend());
        rows.addSection(Messages.text("gameBoyVideo.inspector.tabs"));
        JTabbedPane tabs = new JTabbedPane();
        tabs.setName(TABS_NAME);
        tabs.addTab(Messages.text("gameBoyVideo.inspector.registersTab"), new RegistersTable(component.id()));
        Supplier<GameBoyVideoState> video = () -> stateOf(component.id()).video();
        tabs.addTab(Messages.text("gameBoyVideo.inspector.tilesTab"), new GameBoyTilesTab(video, sources.scheme()));
        tabs.addTab(Messages.text("gameBoyVideo.inspector.mapTab"), new GameBoyBackgroundTab(video, sources.scheme()));
        tabs.addTab(Messages.text("gameBoyVideo.inspector.spritesTab"), new GameBoySpritesTab(video,
                sources.scheme()));
        rows.addWide(tabs);
    }

    private JPanel legend() {
        JPanel legend = new JPanel(new MigLayout("insets 0, gap 6 2, wrap 2", "[][grow]"));
        legend.setOpaque(false);
        legend.setName(LEGEND_NAME);
        for (GameBoyVideoFace.Meaning meaning : GameBoyVideoFace.Meaning.values()) {
            legend.add(new ColourSwatch(() -> GameBoyVideoFace.color(meaning, sources.scheme().get())));
            legend.add(new JLabel(Messages.text(LEGEND_PREFIX + meaning.name())));
        }
        return legend;
    }

    /** The part's state in the latest snapshot, or the resting one. */
    private GameBoyVideoPartState stateOf(ElementId componentId) {
        VisibleState state = sources.snapshots().apply(sources.openDocument()).componentState(componentId.value());
        return state instanceof GameBoyVideoPartState video ? video : RESTING;
    }

    /** The face of the part with the latest state of the simulation, drawn again while it is on screen. */
    final class Face extends JComponent {

        private final transient ElementId componentId;

        Face(ElementId componentId) {
            this.componentId = componentId;
            setName(FACE_NAME);
            setOpaque(false);
            refresh();
            RefreshWhileShown.attach(this, REFRESH_MILLISECONDS, this::tick);
        }

        @Override
        public Dimension getPreferredSize() {
            double scale = UIScale.scale(1f);
            int margin = 2 * UIScale.scale(FACE_MARGIN);
            return new Dimension((int) Math.ceil(GameBoyVideoFace.WIDTH * scale) + margin,
                    (int) Math.ceil(GameBoyVideoFace.HEIGHT * scale) + margin);
        }

        @Override
        public AccessibleContext getAccessibleContext() {
            if (accessibleContext == null) {
                accessibleContext = new AccessibleJComponent() { };
            }
            return accessibleContext;
        }

        /**
         * The accessible name: the part's type, the label the user gave it (when it has one), then «LY n, modo m».
         * Set here, by the refresh timer, and not when a reader asks for it.
         */
        void refresh() {
            String typeName = Messages.componentName(StandardComponentTypes.GAME_BOY_VIDEO);
            String label = sources.openDocument().document().component(componentId).map(Component::label).orElse("");
            String summary = GameBoyVideoTexts.summary(stateOf(componentId));
            getAccessibleContext().setAccessibleName(label.isBlank()
                    ? Messages.format("gameBoyVideo.inspector.accessibleName", typeName, summary)
                    : Messages.format("gameBoyVideo.inspector.accessibleNameLabelled", typeName, label, summary));
        }

        private void tick() {
            refresh();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D painter = (Graphics2D) graphics.create();
            painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            painter.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int margin = UIScale.scale(FACE_MARGIN);
            painter.translate(margin, margin);
            double scale = UIScale.scale(1f);
            painter.scale(scale, scale);
            GameBoyVideoFace.paint(painter, stateOf(componentId), sources.scheme().get());
            painter.dispose();
        }
    }

    /** The «Registros» tab: FF40–FF4B as a table of labels, their texts refreshed while it is on screen. */
    final class RegistersTable extends JPanel {

        private final transient ElementId componentId;
        private final transient List<JLabel[]> cells = new ArrayList<>();

        RegistersTable(ElementId componentId) {
            super(new MigLayout("insets 6, gap 8 2, wrap 4", "[][][][grow]"));
            this.componentId = componentId;
            setOpaque(false);
            for (String header : HEADERS) {
                add(new JLabel(Messages.text(header)));
            }
            List<GameBoyVideoRegisterTexts.Row> rows = GameBoyVideoRegisterTexts.rows(stateOf(componentId).video());
            for (int index = 0; index < rows.size(); index++) {
                JLabel[] row = {new JLabel(), new JLabel(), new JLabel(), new JLabel()};
                for (JLabel cell : row) {
                    add(cell);
                }
                cells.add(row);
            }
            refresh();
            RefreshWhileShown.attach(this, REFRESH_MILLISECONDS, this::refresh);
        }

        /** The texts from the latest state. */
        void refresh() {
            List<GameBoyVideoRegisterTexts.Row> rows = GameBoyVideoRegisterTexts.rows(stateOf(componentId).video());
            for (int index = 0; index < rows.size(); index++) {
                GameBoyVideoRegisterTexts.Row row = rows.get(index);
                JLabel[] labels = cells.get(index);
                labels[0].setText(row.address());
                labels[1].setText(row.name());
                labels[2].setText(row.value());
                labels[3].setText(row.meaning());
            }
        }
    }
}
