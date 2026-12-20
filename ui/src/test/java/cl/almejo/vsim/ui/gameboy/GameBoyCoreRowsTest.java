package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Core;
import cl.almejo.vsim.core.computer.sm83.Sm83Options;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.ColorSchemes;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JLabel;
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
 * What Propiedades shows for a «Núcleo Game Boy (SM83)»: the same face as the part, in full, and the legend that
 * explains every colour the face uses (changed this cycle, read, write, flag at 1, stopped).
 */
class GameBoyCoreRowsTest {

    private OpenDocument openDocument;
    private final AtomicReference<ColorScheme> scheme = new AtomicReference<>(ColorScheme.LIGHT);
    private final AtomicReference<VisibleState> shown = new AtomicReference<>(VisibleState.NONE);
    private GameBoyCoreRows rows;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        rows = new GameBoyCoreRows(openDocument, scheme::get, opened -> new SimulationSnapshot(0, 0, 0, true, Map.of(),
                Map.of("core", shown.get()), List.of(), Optional.empty()));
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

    private Recorder rowsOf(String typeId) {
        Component part = place(openDocument, typeId, 0, 0, Map.of());
        Recorder recorder = new Recorder();
        rows.addRows(part, recorder);
        return recorder;
    }

    private static java.awt.Component find(Container root, String name) {
        for (java.awt.Component child : root.getComponents()) {
            if (name.equals(child.getName())) {
                return child;
            }
            if (child instanceof Container container && find(container, name) != null) {
                return find(container, name);
            }
        }
        return null;
    }

    private static List<String> labels(Container root) {
        List<String> texts = new ArrayList<>();
        for (java.awt.Component child : root.getComponents()) {
            if (child instanceof JLabel label) {
                texts.add(label.getText());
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
        Recorder recorder = rowsOf(StandardComponentTypes.AND);

        assertThat(recorder.sections).isEmpty();
        assertThat(recorder.wide).isEmpty();
    }

    @Test
    void theCoreGetsItsFaceAndTheLegendUnderTheirHeaders() {
        Recorder recorder = rowsOf(StandardComponentTypes.GAME_BOY_CORE);

        assertThat(recorder.sections).containsExactly("Estado del núcleo", "Colores");
        assertThat(recorder.wide).anyMatch(component -> GameBoyCoreRows.FACE_NAME.equals(component.getName()));
        assertThat(recorder.wide).anyMatch(component -> GameBoyCoreRows.LEGEND_NAME.equals(component.getName()));
    }

    @Test
    void theLegendExplainsEveryColourTheFaceUses() {
        Recorder recorder = rowsOf(StandardComponentTypes.GAME_BOY_CORE);
        Container legend = (Container) recorder.wide.stream()
                .filter(component -> GameBoyCoreRows.LEGEND_NAME.equals(component.getName())).findFirst()
                .orElseThrow();

        assertThat(labels(legend)).containsExactly("Cambió en este ciclo", "Lectura del bus (RD)",
                "Escritura en el bus (WR)", "Bandera en 1", "Detenido por un problema");
    }

    @Test
    void theLegendIsInEnglishInEnglish() {
        Messages.initialize(java.util.Locale.ENGLISH);
        Recorder recorder = rowsOf(StandardComponentTypes.GAME_BOY_CORE);
        Container legend = (Container) recorder.wide.stream()
                .filter(component -> GameBoyCoreRows.LEGEND_NAME.equals(component.getName())).findFirst()
                .orElseThrow();

        assertThat(recorder.sections).containsExactly("State of the core", "Colors");
        assertThat(labels(legend)).contains("Changed in this cycle", "Stopped by a problem");
    }

    @Test
    void eachLegendSwatchHasTheSchemesColourAtPaintTime() {
        Recorder recorder = rowsOf(StandardComponentTypes.GAME_BOY_CORE);
        JComponent legend = (JComponent) recorder.wide.stream()
                .filter(component -> GameBoyCoreRows.LEGEND_NAME.equals(component.getName())).findFirst()
                .orElseThrow();

        BufferedImage light = paint(legend);
        assertThat(contains(light, ColorScheme.LIGHT.warning())).isTrue();
        assertThat(contains(light, ColorScheme.LIGHT.memoryRead())).isTrue();
        assertThat(contains(light, ColorScheme.LIGHT.memoryWrite())).isTrue();
        assertThat(contains(light, ColorScheme.LIGHT.wireOne())).isTrue();
        assertThat(contains(light, ColorScheme.LIGHT.wireConflict())).isTrue();

        scheme.set(ColorSchemes.DARK);
        BufferedImage dark = paint(legend);

        assertThat(contains(dark, ColorSchemes.DARK.warning())).isTrue();
        assertThat(contains(dark, ColorSchemes.DARK.wireConflict())).isTrue();
        assertThat(contains(dark, ColorScheme.LIGHT.wireConflict())).isFalse();
    }

    @Test
    void theFaceIsAlwaysTheFullOneEvenWithoutRegistersOnThePart() {
        Component part = place(openDocument, StandardComponentTypes.GAME_BOY_CORE, 0, 0,
                Map.of(GameBoyCoreTypes.SHOW_REGISTERS, false));
        Recorder recorder = new Recorder();
        rows.addRows(part, recorder);
        JComponent face = (JComponent) recorder.wide.stream()
                .filter(component -> GameBoyCoreRows.FACE_NAME.equals(component.getName())).findFirst()
                .orElseThrow();

        Component full = place(openDocument, StandardComponentTypes.GAME_BOY_CORE, 0, 40, Map.of());
        Recorder fullRecorder = new Recorder();
        rows.addRows(full, fullRecorder);
        JComponent fullFace = (JComponent) fullRecorder.wide.stream()
                .filter(component -> GameBoyCoreRows.FACE_NAME.equals(component.getName())).findFirst()
                .orElseThrow();

        assertThat(face.getPreferredSize()).isEqualTo(fullFace.getPreferredSize());
        assertThat(face.getPreferredSize().height).isGreaterThan(200);
    }

    @Test
    void theFaceShowsTheStateOfThePartAndFollowsIt() {
        Component part = place(openDocument, StandardComponentTypes.GAME_BOY_CORE, 0, 0, Map.of());
        Recorder recorder = new Recorder();
        rows = new GameBoyCoreRows(openDocument, scheme::get, opened -> new SimulationSnapshot(0, 0, 0, true,
                Map.of(), Map.of(part.id().value(), shown.get()), List.of(), Optional.empty()));
        rows.addRows(part, recorder);
        JComponent face = (JComponent) recorder.wide.stream()
                .filter(component -> GameBoyCoreRows.FACE_NAME.equals(component.getName())).findFirst()
                .orElseThrow();
        GameBoyCoreState resting = new GameBoyCoreState(new Sm83Core(Sm83Options.defaults()).state(), 0,
                Sm83Access.none(0), false, false, false);
        shown.set(resting);
        BufferedImage before = paint(face);

        Sm83Core core = new Sm83Core(Sm83Options.defaults());
        core.cycle(new cl.almejo.vsim.core.computer.sm83.Sm83Bus() {
            @Override
            public int read(int address) {
                return 0x76;
            }

            @Override
            public void write(int address, int value) {
                // nothing to write in this test
            }
        }, 0);
        shown.set(new GameBoyCoreState(core.state(), 0, Sm83Access.none(0), false, false, false));
        BufferedImage after = paint(face);

        assertThat(before.getRGB(10, 10)).isEqualTo(after.getRGB(10, 10));
        assertThat(sameImage(before, after)).isFalse();
    }

    private static boolean sameImage(BufferedImage first, BufferedImage second) {
        for (int y = 0; y < first.getHeight(); y++) {
            for (int x = 0; x < first.getWidth(); x++) {
                if (first.getRGB(x, y) != second.getRGB(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Test
    void theFaceHasAnAccessibleNameWithTheInstructionAndTheBus() {
        Recorder recorder = rowsOf(StandardComponentTypes.GAME_BOY_CORE);
        JComponent face = (JComponent) recorder.wide.stream()
                .filter(component -> GameBoyCoreRows.FACE_NAME.equals(component.getName())).findFirst()
                .orElseThrow();

        assertThat(face.getAccessibleContext().getAccessibleName()).startsWith("Estado del núcleo: ");
    }
}
