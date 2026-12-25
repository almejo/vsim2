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
import cl.almejo.vsim.ui.panels.RefreshWhileShown;
import net.miginfocom.swing.MigLayout;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;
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

    private final GameBoyRowSources sources;

    /**
     * {@code scheme} gives the colours in use each time something is painted; {@code snapshots} the simulation's state
     * to show (a fixed one in a test).
     */
    public GameBoyVideoRows(OpenDocument openDocument, Supplier<ColorScheme> scheme,
                            Function<OpenDocument, SimulationSnapshot> snapshots) {
        this(new GameBoyRowSources(openDocument, scheme, snapshots));
    }

    GameBoyVideoRows(GameBoyRowSources sources) {
        this.sources = sources;
    }

    @Override
    public void addRows(Component component, PropertiesPanel.Rows rows) {
        if (!StandardComponentTypes.GAME_BOY_VIDEO.equals(component.typeId())) {
            return;
        }
        addContent(component, rows);
    }

    /** The rows of the video of {@code component}; gives the tabs of its viewers, for the chosen one to be kept. */
    JTabbedPane addContent(Component component, PropertiesPanel.Rows rows) {
        rows.addSection(Messages.text("gameBoyVideo.inspector.section"));
        rows.addWide(face(component));
        rows.addSection(Messages.text("gameBoyVideo.inspector.legend"));
        rows.addWide(GameBoyLegend.of(LEGEND_NAME, GameBoyVideoFace.Meaning.values(),
                meaning -> GameBoyVideoFace.color(meaning, sources.scheme().get()),
                meaning -> Messages.text(LEGEND_PREFIX + meaning.name())));
        rows.addSection(Messages.text("gameBoyVideo.inspector.tabs"));
        JTabbedPane tabs = new GameBoyInspectorTabs();
        tabs.setName(TABS_NAME);
        tabs.addTab(Messages.text("gameBoyVideo.inspector.registersTab"), new RegistersTable(component.id()));
        Supplier<GameBoyVideoState> video = () -> stateOf(component.id()).video();
        tabs.addTab(Messages.text("gameBoyVideo.inspector.tilesTab"), new GameBoyTilesTab(video, sources.scheme()));
        tabs.addTab(Messages.text("gameBoyVideo.inspector.mapTab"), new GameBoyBackgroundTab(video, sources.scheme()));
        tabs.addTab(Messages.text("gameBoyVideo.inspector.spritesTab"), new GameBoySpritesTab(video,
                sources.scheme()));
        rows.addWide(tabs);
        return tabs;
    }

    /** The part's face with the latest state, at the panel's width; named «LY n, modo m» for a screen reader. */
    private GameBoyInspectorFaceView face(Component component) {
        ElementId componentId = component.id();
        Dimension size = new Dimension((int) Math.ceil(GameBoyVideoFace.WIDTH) + 2 * FACE_MARGIN,
                (int) Math.ceil(GameBoyVideoFace.HEIGHT) + 2 * FACE_MARGIN);
        return new GameBoyInspectorFaceView(FACE_NAME, size, painter -> {
            painter.translate(FACE_MARGIN, FACE_MARGIN);
            GameBoyVideoFace.paint(painter, stateOf(componentId), sources.scheme().get());
        }, () -> GameBoyInspectorFaceView.accessibleName(sources.openDocument(), componentId,
                component.typeId(), "gameBoyVideo.inspector.",
                GameBoyVideoTexts.summary(stateOf(componentId))));
    }

    /** The part's state in the latest snapshot, or the resting one. */
    private GameBoyVideoPartState stateOf(ElementId componentId) {
        VisibleState state = sources.stateOf(componentId);
        return state instanceof GameBoyVideoPartState video ? video : RESTING;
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
                labels[3].setText(GameBoyWrappedText.cell(row.meaning()));
            }
        }
    }
}
