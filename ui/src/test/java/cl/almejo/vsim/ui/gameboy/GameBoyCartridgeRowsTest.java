package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.memory.MemoryLinkActions;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.GameBoyCartridgeSamples;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import cl.almejo.vsim.ui.window.EditorView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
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
 * What Propiedades shows for a «Cartucho Game Boy»: the face, the file with its buttons, the header's facts, the
 * controller's registers with their value and meaning, and the legend of the colours.
 */
class GameBoyCartridgeRowsTest {

    private OpenDocument openDocument;
    private final AtomicReference<ColorScheme> scheme = new AtomicReference<>(ColorScheme.LIGHT);
    private final AtomicReference<VisibleState> shown = new AtomicReference<>(VisibleState.NONE);
    private final List<String> calls = new ArrayList<>();
    private final MemoryLinkActions links = new MemoryLinkActions() {
        @Override
        public void link(EditorView view, ElementId componentId) {
            calls.add("link " + componentId.value());
        }

        @Override
        public void unlink(EditorView view, ElementId componentId) {
            calls.add("unlink " + componentId.value());
        }

        @Override
        public void openExternal(EditorView view, ElementId componentId) {
            calls.add("external " + componentId.value());
        }
    };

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
        GameBoyCartridgeRows rows = new GameBoyCartridgeRows(null, openDocument, scheme::get,
                opened -> new SimulationSnapshot(0, 0, 0, true, Map.of(), Map.of(part.id().value(), shown.get()),
                        List.of(), Optional.empty()), links, Optional.empty());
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

    private Component cartridge(Map<String, Object> parameters) {
        return place(openDocument, StandardComponentTypes.GAME_BOY_CARTRIDGE, 0, 0, parameters);
    }

    @Test
    void anotherComponentGetsNoRows() {
        Recorder recorder = new Recorder();
        new GameBoyCartridgeRows(null, openDocument, scheme::get, opened -> null, links, Optional.empty())
                .addRows(place(openDocument, StandardComponentTypes.AND, 0, 0, Map.of()), recorder);

        assertThat(recorder.sections).isEmpty();
        assertThat(recorder.wide).isEmpty();
    }

    @Test
    void theCartridgeGetsItsFaceTheFileTheHeaderTheRegistersAndTheLegendUnderTheirHeaders() {
        Recorder recorder = rowsOf(cartridge(Map.of()));

        assertThat(recorder.sections).containsExactly("Estado del cartucho", "Archivo", "Cabecera",
                "Registros del controlador", "Colores");
        assertThat(named(recorder, GameBoyCartridgeRows.FACE_NAME)).isNotNull();
        assertThat(named(recorder, GameBoyCartridgeRows.HEADER_NAME)).isNotNull();
        assertThat(named(recorder, GameBoyCartridgeRows.REGISTERS_NAME)).isNotNull();
        assertThat(named(recorder, GameBoyCartridgeRows.LEGEND_NAME)).isNotNull();
    }

    @Test
    void theFileLineNamesTheLinkOrSaysThereIsNone() {
        Recorder none = rowsOf(cartridge(Map.of()));
        Recorder linked = rowsOf(cartridge(Map.of(MemoryTypes.LINK, "/tmp/juego.gb", MemoryTypes.SOURCE, "juego.gb")));

        assertThat(labels((Container) named(none, GameBoyCartridgeRows.FILE_NAME))).anyMatch(text ->
                text.contains("sin archivo"));
        assertThat(labels((Container) named(linked, GameBoyCartridgeRows.FILE_NAME))).anyMatch(text ->
                text.contains("Enlazado") && text.contains("juego.gb"));
    }

    @Test
    void theButtonsLinkUnlinkAndOpenTheFileWithTheMemoriesOwnActions() {
        Component part = cartridge(Map.of(MemoryTypes.LINK, "/tmp/juego.gb"));
        Container file = (Container) named(rowsOf(part), GameBoyCartridgeRows.FILE_NAME);

        buttons(file).forEach(AbstractButton::doClick);

        assertThat(buttons(file)).extracting(AbstractButton::getName).containsExactly(
                "gameBoyCartridge.link", "gameBoyCartridge.unlink", "gameBoyCartridge.external");
        assertThat(calls).containsExactly("link " + part.id().value(), "unlink " + part.id().value(),
                "external " + part.id().value());
    }

    @Test
    void unlinkingAndOpeningExternallyNeedALink() {
        Container file = (Container) named(rowsOf(cartridge(Map.of())), GameBoyCartridgeRows.FILE_NAME);

        assertThat(buttons(file).get(0).isEnabled()).isTrue();
        assertThat(buttons(file).get(1).isEnabled()).isFalse();
        assertThat(buttons(file).get(2).isEnabled()).isFalse();
    }

    private static List<AbstractButton> buttons(Container root) {
        List<AbstractButton> found = new ArrayList<>();
        for (java.awt.Component child : root.getComponents()) {
            if (child instanceof AbstractButton button) {
                found.add(button);
            }
            if (child instanceof Container container) {
                found.addAll(buttons(container));
            }
        }
        return found;
    }

    @Test
    void theHeaderShowsTheTitleTheTypeTheSizesAndTheControllerInUse() {
        Component part = cartridge(Map.of());
        shown.set(GameBoyCartridgeSamples.busy());

        List<String> texts = labels((Container) named(rowsOf(part), GameBoyCartridgeRows.HEADER_NAME));

        assertThat(texts).containsSubsequence("Título", "TESTROM").containsSubsequence("Tipo (0147)", "MBC1+RAM")
                .containsSubsequence("ROM", "64 KB").containsSubsequence("RAM", "8 KB")
                .containsSubsequence("Controlador en uso", "MBC1");
    }

    @Test
    void theRegistersOfAnMbc1ShowEachRangeValueAndMeaning() {
        Component part = cartridge(Map.of());
        shown.set(GameBoyCartridgeSamples.busy());

        List<String> texts = labels((Container) named(rowsOf(part), GameBoyCartridgeRows.REGISTERS_NAME));

        assertThat(texts).containsSubsequence("0000–1FFF", "0A").containsSubsequence("2000–3FFF", "03")
                .containsSubsequence("4000–5FFF", "00").containsSubsequence("6000–7FFF", "01");
        assertThat(texts).anyMatch(text -> text.contains("RAM habilitada"));
        assertThat(texts).anyMatch(text -> text.contains("banco 03 en 4000–7FFF"));
        assertThat(texts).anyMatch(text -> text.contains("modo 1"));
    }

    @Test
    void aControllerWithoutRegistersSaysSo() {
        Component part = cartridge(Map.of());
        shown.set(GameBoyCartridgeSamples.after(GameBoyCartridgeSamples.image("ROM", 0x00, 0),
                GameBoyCartridge.Choice.HEADER));

        List<String> texts = labels((Container) named(rowsOf(part), GameBoyCartridgeRows.REGISTERS_NAME));

        assertThat(texts).anyMatch(text -> text.contains("no tiene registros"));
    }

    @Test
    void theRegistersFollowTheState() {
        Component part = cartridge(Map.of());
        shown.set(GameBoyCartridgeSamples.resting());
        GameBoyCartridgeRows.Details details = (GameBoyCartridgeRows.Details) named(rowsOf(part),
                GameBoyCartridgeRows.REGISTERS_NAME);
        assertThat(labels(details)).contains("00").doesNotContain("0A");

        shown.set(GameBoyCartridgeSamples.busy());
        details.refresh();

        assertThat(labels(details)).contains("0A");
    }

    @Test
    void theLegendExplainsEveryColourTheFaceUses() {
        Recorder recorder = rowsOf(cartridge(Map.of()));

        assertThat(labels((Container) named(recorder, GameBoyCartridgeRows.LEGEND_NAME))).containsExactly(
                "Banco de ROM que se ve en 4000–7FFF", "Última escritura a un registro", "Archivo enlazado",
                "Una entrada que no se puede leer");
    }

    @Test
    void theFaceFollowsTheStateOfThePart() {
        Component part = cartridge(Map.of());
        shown.set(GameBoyCartridgeSamples.resting());
        JComponent face = (JComponent) named(rowsOf(part), GameBoyCartridgeRows.FACE_NAME);
        BufferedImage before = paint(face);

        shown.set(GameBoyCartridgeSamples.busy());
        BufferedImage after = paint(face);

        boolean differs = false;
        for (int y = 0; y < before.getHeight() && !differs; y++) {
            for (int x = 0; x < before.getWidth(); x++) {
                differs |= before.getRGB(x, y) != after.getRGB(x, y);
            }
        }
        assertThat(differs).isTrue();
    }

    private static BufferedImage paint(JComponent component) {
        Dimension size = component.getPreferredSize();
        component.setSize(size);
        BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        component.paint(graphics);
        graphics.dispose();
        return image;
    }

    @Test
    void theAccessibleNameSaysTheTypeThenTheLabelThenWhatTheLabelSays() {
        Component part = cartridge(Map.of(MemoryTypes.SOURCE, "juego.gb"));
        shown.set(GameBoyCartridgeSamples.busy());
        GameBoyInspectorFaceView face = (GameBoyInspectorFaceView) named(rowsOf(part),
                GameBoyCartridgeRows.FACE_NAME);

        face.refresh();

        assertThat(face.getAccessibleContext().getAccessibleName()).startsWith("Cartucho Game Boy. TESTROM, MBC1+RAM")
                .contains("banco 03").contains("juego.gb");
    }

    @Test
    void theHeadersAreInEnglishInEnglish() {
        Messages.initialize(java.util.Locale.ENGLISH);

        Recorder recorder = rowsOf(cartridge(Map.of()));

        assertThat(recorder.sections).containsExactly("Cartridge state", "File", "Header", "Controller registers",
                "Colors");
    }

    @Test
    void textsFromTheCircuitOrTheRomAreNeverReadAsHtml() {
        javax.swing.JLabel label = GameBoyCartridgeRows.plainText("<html><img src='http://example.invalid/x.png'>");

        assertThat(label.getClientProperty("html.disable")).isEqualTo(Boolean.TRUE);
        assertThat(label.getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey)).isNull();
    }
}
