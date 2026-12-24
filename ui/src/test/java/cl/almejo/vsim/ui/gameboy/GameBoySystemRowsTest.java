package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem.Cycle;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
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
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * What Propiedades shows for a «Sistema Game Boy»: the face as the part draws it, the legend of its colours, the
 * registers with their value and meaning, the flags and the line about IE.
 */
class GameBoySystemRowsTest {

    private static final String TYPE_NAME = "Sistema Game Boy";

    private OpenDocument openDocument;
    private final AtomicReference<ColorScheme> scheme = new AtomicReference<>(ColorScheme.LIGHT);
    private final AtomicReference<VisibleState> shown = new AtomicReference<>(VisibleState.NONE);
    private GameBoySystemRows rows;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        rows = rowsFor("none");
    }

    @AfterEach
    void close() {
        Messages.initialize(Messages.SPANISH);
        openDocument.close();
    }

    private GameBoySystemRows rowsFor(String componentId) {
        return new GameBoySystemRows(openDocument, scheme::get, opened -> new SimulationSnapshot(0, 0, 0, true,
                Map.of(), Map.of(componentId, shown.get()), List.of(), Optional.empty()));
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
        rows = rowsFor(part.id().value());
        Recorder recorder = new Recorder();
        rows.addRows(part, recorder);
        return recorder;
    }

    private static java.awt.Component named(Recorder recorder, String name) {
        return recorder.wide.stream().filter(component -> name.equals(component.getName())).findFirst()
                .orElseThrow();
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
        Graphics2D graphics = image.createGraphics();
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

    private Component placeLabelled(String label) {
        Component part = openDocument.registry().require(StandardComponentTypes.GAME_BOY_SYSTEM).newComponent(
                openDocument.document().newComponentId(), new GridPoint(0, 0), Rotation.R0, Map.of(), label);
        openDocument.execute(new AddElementsCommand(List.of(part)));
        return part;
    }

    /** TMA 33, TIMA 77, the timer on at 16384 Hz, flags 2 and 4 raised and the buttons selected. */
    private static GameBoySystemState state() {
        GameBoySystem system = new GameBoySystem();
        system.reset(true);
        system.step(new Cycle(0xFF06, 0x33, false, true, 0, 0));
        system.step(new Cycle(0xFF05, 0x77, false, true, 0, 0));
        system.step(new Cycle(0xFF07, 0x07, false, true, 0, 0));
        system.step(new Cycle(0xFF00, 0x10, false, true, 0, 0));
        system.requestInterrupts(0x04);
        system.step(new Cycle(0, 0, false, false, 0, 0x10));
        return new GameBoySystemState(system.state(), 0x10, false, false, false);
    }

    @Test
    void anotherComponentGetsNoRows() {
        Recorder recorder = new Recorder();
        rows.addRows(place(openDocument, StandardComponentTypes.AND, 0, 0, Map.of()), recorder);

        assertThat(recorder.sections).isEmpty();
        assertThat(recorder.wide).isEmpty();
    }

    @Test
    void theSystemGetsItsFaceItsRegistersAndTheLegendUnderTheirHeaders() {
        Recorder recorder = rowsOf(place(openDocument, StandardComponentTypes.GAME_BOY_SYSTEM, 0, 0, Map.of()));

        assertThat(recorder.sections).containsExactly("Estado del sistema", "Registros", "Colores");
        assertThat(named(recorder, GameBoySystemRows.FACE_NAME)).isNotNull();
        assertThat(named(recorder, GameBoySystemRows.REGISTERS_NAME)).isNotNull();
        assertThat(named(recorder, GameBoySystemRows.LEGEND_NAME)).isNotNull();
    }

    @Test
    void theRegistersShowEachAddressNameValueAndMeaningNow() {
        Component part = place(openDocument, StandardComponentTypes.GAME_BOY_SYSTEM, 0, 0, Map.of());
        shown.set(state());
        Recorder recorder = rowsOf(part);

        List<String> texts = labels((Container) named(recorder, GameBoySystemRows.REGISTERS_NAME));

        assertThat(texts).containsSubsequence("FF00", "P1", "DE").containsSubsequence("FF04", "DIV", "00")
                .containsSubsequence("FF05", "TIMA", "77").containsSubsequence("FF06", "TMA", "33")
                .containsSubsequence("FF07", "TAC", "FF").containsSubsequence("FF0F", "IF", "F4")
                .containsSubsequence("FF50", "BIOS", "FE");
        assertThat(texts).anyMatch(text -> text.contains("lee A, B, Select y Start (0 = apretado)"));
        assertThat(texts).anyMatch(text -> text.contains("temporizador: 16384 Hz"));
        assertThat(texts).anyMatch(text -> text.contains("banderas pendientes: tiempo, botones"));
        assertThat(texts).anyMatch(text -> text.contains("la BIOS está puesta"));
    }

    @Test
    void theFiveFlagsAreListedWithWhatEachMeansAndWhichAreRaised() {
        Component part = place(openDocument, StandardComponentTypes.GAME_BOY_SYSTEM, 0, 0, Map.of());
        shown.set(state());
        Recorder recorder = rowsOf(part);

        List<String> texts = labels((Container) named(recorder, GameBoySystemRows.REGISTERS_NAME));

        assertThat(texts).anyMatch(text -> text.contains("○") && text.contains("0 cuadro")
                && text.contains("el video terminó el cuadro"));
        assertThat(texts).anyMatch(text -> text.contains("●") && text.contains("2 tiempo"));
        assertThat(texts).anyMatch(text -> text.contains("●") && text.contains("4 botones"));
    }

    @Test
    void theRegistersFollowTheState() {
        Component part = place(openDocument, StandardComponentTypes.GAME_BOY_SYSTEM, 0, 0, Map.of());
        shown.set(state());
        GameBoySystemRows.Details details = (GameBoySystemRows.Details) named(rowsOf(part),
                GameBoySystemRows.REGISTERS_NAME);
        assertThat(labels(details)).contains("77");

        shown.set(GameBoySystemSamplesForRows.resting());
        details.refresh();

        assertThat(labels(details)).doesNotContain("77");
    }

    @Test
    void aLineSaysThatIeLivesInTheCore() {
        Recorder recorder = rowsOf(place(openDocument, StandardComponentTypes.GAME_BOY_SYSTEM, 0, 0, Map.of()));

        assertThat(recorder.wide).filteredOn(JLabel.class::isInstance).extracting(component ->
                ((JLabel) component).getText()).anyMatch(text -> text.contains("IE vive en el núcleo (FFFF)"));
    }

    @Test
    void theLegendExplainsEveryColourTheFaceUses() {
        Recorder recorder = rowsOf(place(openDocument, StandardComponentTypes.GAME_BOY_SYSTEM, 0, 0, Map.of()));

        assertThat(labels((Container) named(recorder, GameBoySystemRows.LEGEND_NAME))).containsExactly(
                "Bandera levantada", "Bandera que el núcleo atendió (IACK)", "Última lectura de un registro",
                "Última escritura en un registro", "Una entrada que no se puede leer");
    }

    @Test
    void eachLegendSwatchHasTheSchemesColourAtPaintTime() {
        Recorder recorder = rowsOf(place(openDocument, StandardComponentTypes.GAME_BOY_SYSTEM, 0, 0, Map.of()));
        JComponent legend = (JComponent) named(recorder, GameBoySystemRows.LEGEND_NAME);

        BufferedImage light = paint(legend);
        assertThat(contains(light, ColorScheme.LIGHT.wireOne())).isTrue();
        assertThat(contains(light, ColorScheme.LIGHT.warning())).isTrue();
        assertThat(contains(light, ColorScheme.LIGHT.memoryRead())).isTrue();
        assertThat(contains(light, ColorScheme.LIGHT.memoryWrite())).isTrue();
        assertThat(contains(light, ColorScheme.LIGHT.wireConflict())).isTrue();

        scheme.set(ColorSchemes.DARK);
        BufferedImage dark = paint(legend);

        assertThat(contains(dark, ColorSchemes.DARK.wireConflict())).isTrue();
        assertThat(contains(dark, ColorScheme.LIGHT.wireConflict())).isFalse();
    }

    @Test
    void theFaceFollowsTheStateOfThePart() {
        Component part = place(openDocument, StandardComponentTypes.GAME_BOY_SYSTEM, 0, 0, Map.of());
        shown.set(GameBoySystemSamplesForRows.resting());
        JComponent face = (JComponent) named(rowsOf(part), GameBoySystemRows.FACE_NAME);
        BufferedImage before = paint(face);

        shown.set(state());
        BufferedImage after = paint(face);

        assertThat(before.getRGB(10, 10)).isEqualTo(after.getRGB(10, 10));
        assertThat(contains(before, ColorScheme.LIGHT.wireOne())).isFalse();
        assertThat(contains(after, ColorScheme.LIGHT.wireOne())).isTrue();
    }

    @Test
    void theAccessibleNameSaysTheTypeThenTheLabelThenTheFlags() {
        Component part = placeLabelled("Sistema principal");
        shown.set(state());
        GameBoyInspectorFaceView face = (GameBoyInspectorFaceView) named(rowsOf(part), GameBoySystemRows.FACE_NAME);

        face.refresh();

        assertThat(face.getAccessibleContext().getAccessibleName()).isEqualTo(TYPE_NAME
                + ", Sistema principal. IF tiempo, botones, DIV 00, TIMA 77, TMA 33, temporizador 16384 Hz, "
                + "WR FF00 ← 10");
    }

    @Test
    void withoutALabelTheAccessibleNameGoesFromTheTypeToTheFlags() {
        Component part = placeLabelled("");
        shown.set(GameBoySystemSamplesForRows.resting());
        GameBoyInspectorFaceView face = (GameBoyInspectorFaceView) named(rowsOf(part), GameBoySystemRows.FACE_NAME);

        face.refresh();

        assertThat(face.getAccessibleContext().getAccessibleName()).startsWith(TYPE_NAME + ". IF ninguna, DIV 00");
    }

    @Test
    void theHeadersAndLegendAreInEnglishInEnglish() {
        Messages.initialize(java.util.Locale.ENGLISH);
        Recorder recorder = rowsOf(place(openDocument, StandardComponentTypes.GAME_BOY_SYSTEM, 0, 0, Map.of()));

        assertThat(recorder.sections).containsExactly("System state", "Registers", "Colors");
        assertThat(labels((Container) named(recorder, GameBoySystemRows.LEGEND_NAME))).contains("Flag raised");
    }

    /** A system after a reset, for the tests that only need a quiet one. */
    private static final class GameBoySystemSamplesForRows {

        static GameBoySystemState resting() {
            GameBoySystem system = new GameBoySystem();
            system.reset(true);
            return new GameBoySystemState(system.state(), 0, false, false, false);
        }
    }
}
