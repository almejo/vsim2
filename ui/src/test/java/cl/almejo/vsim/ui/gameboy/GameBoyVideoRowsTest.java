package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.ColorSchemes;
import cl.almejo.vsim.ui.paint.GameBoyVideoSamples;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTabbedPane;
import java.awt.Color;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * What Propiedades shows for a «Video Game Boy»: its face, the legend of its colours and the inspector with its
 * tabs («Registros»: FF40–FF4B, value and meaning; the viewers have their own test), and the face's accessible name.
 */
class GameBoyVideoRowsTest {

    private OpenDocument openDocument;
    private final AtomicReference<ColorScheme> scheme = new AtomicReference<>(ColorScheme.LIGHT);
    private final AtomicReference<VisibleState> shown = new AtomicReference<>(VisibleState.NONE);

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
    }

    @AfterEach
    void close() {
        Messages.initialize(Messages.SPANISH);
        openDocument.close();
    }

    /** A recorder of what the rows add. */
    private static final class Recorder implements PropertiesPanel.Rows {
        private final List<String> sections = new ArrayList<>();
        private final List<java.awt.Component> wide = new ArrayList<>();

        @Override
        public void add(String caption, java.awt.Component editor) {
            wide.add(editor);
        }

        @Override
        public void addWide(java.awt.Component content) {
            wide.add(content);
        }

        @Override
        public void addSection(String title) {
            sections.add(title);
        }
    }

    private Recorder rowsOf(Component part) {
        GameBoyVideoRows rows = new GameBoyVideoRows(openDocument, scheme::get, opened -> new SimulationSnapshot(0, 0,
                0, true, Map.of(), Map.of(part.id().value(), shown.get()), List.of(), Optional.empty()));
        Recorder recorder = new Recorder();
        rows.addRows(part, recorder);
        return recorder;
    }

    private Component video() {
        return place(openDocument, StandardComponentTypes.GAME_BOY_VIDEO, 0, 0, Map.of());
    }

    private static <T> T named(Recorder recorder, String name, Class<T> kind) {
        return recorder.wide.stream().filter(component -> name.equals(component.getName())).map(kind::cast)
                .findFirst().orElseThrow();
    }

    private static List<String> labels(Container root) {
        List<String> texts = new ArrayList<>();
        for (java.awt.Component child : root.getComponents()) {
            if (child instanceof JLabel label) {
                texts.add(WrappedTexts.words(label.getText()));
            }
            if (child instanceof Container container) {
                texts.addAll(labels(container));
            }
        }
        return texts;
    }

    private static BufferedImage paint(JComponent component) {
        Dimension size = component.getPreferredSize();
        component.setSize(size);
        component.doLayout();
        BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D graphics = image.createGraphics();
        component.paint(graphics);
        graphics.dispose();
        return image;
    }

    private static boolean contains(BufferedImage image, Color color) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) == color.getRGB()) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    void anotherComponentGetsNoRows() {
        Component and = place(openDocument, StandardComponentTypes.AND, 0, 0, Map.of());

        Recorder recorder = rowsOf(and);

        assertThat(recorder.sections).isEmpty();
        assertThat(recorder.wide).isEmpty();
    }

    @Test
    void theVideoGetsItsFaceTheLegendAndTheFourTabs() {
        Recorder recorder = rowsOf(video());

        assertThat(recorder.sections).containsExactly("Estado del video", "Colores", "Inspector");
        JTabbedPane tabs = named(recorder, GameBoyVideoRows.TABS_NAME, JTabbedPane.class);
        assertThat(tabs.getTabCount()).isEqualTo(4);
        assertThat(tabs.getTitleAt(0)).isEqualTo("Registros");
        assertThat(tabs.getTitleAt(1)).isEqualTo("Fichas");
        assertThat(tabs.getTitleAt(2)).isEqualTo("Fondo");
        assertThat(tabs.getTitleAt(3)).isEqualTo("Sprites");
        assertThat(labels(named(recorder, GameBoyVideoRows.LEGEND_NAME, JComponent.class)))
                .contains("Línea actual (LY)", "Lectura del bus (RD o DMA)", "Escritura en el bus (WR)",
                        "Acceso bloqueado", "Pedido de interrupción");
    }

    @Test
    void theRegistersTabListsFf40ToFf4bWithValueAndMeaningAndFollowsTheState() {
        Component part = video();
        shown.set(GameBoyVideoSamples.readingLy());
        Recorder recorder = rowsOf(part);
        JTabbedPane tabs = named(recorder, GameBoyVideoRows.TABS_NAME, JTabbedPane.class);

        List<String> texts = labels((Container) tabs.getComponentAt(0));

        assertThat(texts).contains("FF40", "LCDC", "91", "FF44", "LY", "57", "línea actual (87)", "FF4B", "WX",
                "FF46", "DMA", "sin copia");
        assertThat(texts.stream().filter(text -> text.matches("FF4[0-9A-B]"))).hasSize(12);

        shown.set(GameBoyVideoSamples.copying());
        ((GameBoyVideoRows.RegistersTable) tabs.getComponentAt(0)).refresh();

        assertThat(labels((Container) tabs.getComponentAt(0))).contains("copiando desde C000 (90 de 160)");
    }

    @Test
    void theFacesAccessibleNameIsTheTypeTheLabelAndLyAndMode() {
        Component part = video();
        shown.set(GameBoyVideoSamples.readingLy());
        JComponent face = named(rowsOf(part), GameBoyVideoRows.FACE_NAME, JComponent.class);

        assertThat(face.getAccessibleContext().getAccessibleName()).isEqualTo("Video Game Boy. LY 87, modo 0");

        Component labelled = openDocument.registry().require(StandardComponentTypes.GAME_BOY_VIDEO).newComponent(
                openDocument.document().newComponentId(), new GridPoint(0, 40), Rotation.R0, Map.of(), "Pantalla");
        openDocument.execute(new AddElementsCommand(List.of(labelled)));
        JComponent labelledFace = named(rowsOf(labelled), GameBoyVideoRows.FACE_NAME, JComponent.class);

        assertThat(labelledFace.getAccessibleContext().getAccessibleName())
                .isEqualTo("Video Game Boy, Pantalla. LY 87, modo 0");
    }

    @Test
    void theLegendsSwatchesAreReadFromTheSchemeWhenPainted() {
        Recorder recorder = rowsOf(video());
        JComponent legend = named(recorder, GameBoyVideoRows.LEGEND_NAME, JComponent.class);

        assertThat(contains(paint(legend), ColorScheme.LIGHT.memoryRead())).isTrue();
        scheme.set(ColorSchemes.DARK);

        assertThat(contains(paint(legend), ColorSchemes.DARK.memoryRead())).isTrue();
    }

    @Test
    void theFaceIsPaintedFromTheState() {
        Component part = video();
        shown.set(GameBoyVideoSamples.readingLy());
        JComponent face = named(rowsOf(part), GameBoyVideoRows.FACE_NAME, JComponent.class);

        assertThat(contains(paint(face), ColorScheme.LIGHT.warning())).isTrue();
    }
}
