package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Core;
import cl.almejo.vsim.core.computer.sm83.Sm83Options;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.ColorSchemes;
import cl.almejo.vsim.ui.paint.GameBoyCoreInspectorFace;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import com.formdev.flatlaf.util.UIScale;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JLabel;
import java.awt.Color;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
    void theHighRamViewIsOnlyThereWithThePropertyOn() {
        Component without = place(openDocument, StandardComponentTypes.GAME_BOY_CORE, 0, 0, Map.of());
        Recorder withoutRecorder = new Recorder();
        rows.addRows(without, withoutRecorder);
        Component inside = place(openDocument, StandardComponentTypes.GAME_BOY_CORE, 0, 40,
                Map.of(GameBoyCoreTypes.INTERNAL_HIGH_RAM, GameBoyCoreTypes.YES));
        Recorder insideRecorder = new Recorder();
        rows.addRows(inside, insideRecorder);

        assertThat(withoutRecorder.sections).doesNotContain("RAM alta interna (FF80–FFFE)");
        assertThat(insideRecorder.sections).contains("RAM alta interna (FF80–FFFE)");
        assertThat(insideRecorder.wide).anyMatch(component -> component instanceof GameBoyCoreHighRamPanel);
    }

    @Test
    void theAccessibleNameSaysWhenDmaHoldsTheBus() {
        Component part = placeLabelled("");
        GameBoyCoreState released = new GameBoyCoreState(after(0x00, 0).state(), 0, Sm83Access.none(1), false, false,
                false, true, false);
        GameBoyInspectorFaceView face = faceOf(part, released);

        face.refresh();

        assertThat(face.getAccessibleContext().getAccessibleName()).endsWith(", bus suelto por el DMA");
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

    private static final String TYPE_NAME = "Núcleo Game Boy (SM83)";

    /** The face of {@code part}, drawn from {@code stateOfPart}. */
    private GameBoyInspectorFaceView faceOf(Component part, VisibleState stateOfPart) {
        shown.set(stateOfPart);
        rows = new GameBoyCoreRows(openDocument, scheme::get, opened -> new SimulationSnapshot(0, 0, 0, true,
                Map.of(), Map.of(part.id().value(), shown.get()), List.of(), Optional.empty()));
        Recorder recorder = new Recorder();
        rows.addRows(part, recorder);
        return (GameBoyInspectorFaceView) recorder.wide.stream()
                .filter(component -> GameBoyCoreRows.FACE_NAME.equals(component.getName())).findFirst()
                .orElseThrow();
    }

    private Component placeLabelled(String label) {
        Component part = openDocument.registry().require(StandardComponentTypes.GAME_BOY_CORE).newComponent(
                openDocument.document().newComponentId(), new GridPoint(0, 0), Rotation.R0,
                Map.of(), label);
        openDocument.execute(new AddElementsCommand(List.of(part)));
        return part;
    }

    /** The core after one cycle that read {@code opcode}. */
    private static GameBoyCoreState after(int opcode, int operand) {
        Sm83Core core = new Sm83Core(Sm83Options.defaults());
        core.cycle(new cl.almejo.vsim.core.computer.sm83.Sm83Bus() {
            @Override
            public int read(int address) {
                return address == 0 ? opcode : operand;
            }

            @Override
            public void write(int address, int value) {
                // nothing to write in this test
            }
        }, 0);
        return new GameBoyCoreState(core.state(), 0, Sm83Access.none(1), false, false, false);
    }

    @Test
    void theAccessibleNameSaysTheTypeThenTheLabelThenTheState() {
        Component part = placeLabelled("CPU principal");
        GameBoyInspectorFaceView face = faceOf(part, after(0x3E, 0x48));

        face.refresh();

        assertThat(face.getAccessibleContext().getAccessibleName())
                .startsWith(TYPE_NAME + ", CPU principal. PC 0001, LD A,??, A 00, F 00, BC 0000, DE 0000, HL 0000, "
                        + "SP 0000, ");
    }

    @Test
    void withoutALabelTheAccessibleNameGoesFromTheTypeToTheState() {
        Component part = placeLabelled("");
        GameBoyInspectorFaceView face = faceOf(part, after(0x00, 0));

        face.refresh();

        assertThat(face.getAccessibleContext().getAccessibleName()).startsWith(TYPE_NAME + ". PC 0001, NOP, ");
    }

    @Test
    void aStoppedCoreSaysItIsStoppedAndWhy() {
        Component part = placeLabelled("CPU principal");
        GameBoyInspectorFaceView face = faceOf(part, after(0xD3, 0));

        face.refresh();

        assertThat(face.getAccessibleContext().getAccessibleName())
                .isEqualTo(TYPE_NAME + ", CPU principal. Detenido, opcode que no existe en 0000");
    }

    @Test
    void askingForTheAccessibleContextChangesNothingTheTimerDoes() {
        GameBoyInspectorFaceView face = faceOf(placeLabelled(""), after(0x00, 0));
        face.refresh();
        String atTheTimer = face.getAccessibleContext().getAccessibleName();

        shown.set(after(0xD3, 0));

        assertThat(face.getAccessibleContext().getAccessibleName()).isEqualTo(atTheTimer);
        face.refresh();
        assertThat(face.getAccessibleContext().getAccessibleName()).isNotEqualTo(atTheTimer).contains("Detenido");
    }

    @Test
    void theAccessibleNameInEnglishFollowsTheBundle() {
        Messages.initialize(Locale.ENGLISH);
        Component part = placeLabelled("Main CPU");
        GameBoyInspectorFaceView face = faceOf(part, after(0xD3, 0));

        face.refresh();

        assertThat(face.getAccessibleContext().getAccessibleName())
                .isEqualTo("Game Boy core (SM83), Main CPU. Stopped, opcode that does not exist at 0000");
    }

    @Test
    void theFaceAndTheLegendSwatchesGrowWithTheInterfaceSize() throws Exception {
        Recorder atOneHundred = rowsOf(StandardComponentTypes.GAME_BOY_CORE);
        Dimension faceAtOneHundred = named(atOneHundred, GameBoyCoreRows.FACE_NAME).getPreferredSize();
        Dimension swatchAtOneHundred = firstSwatchOf(atOneHundred).getPreferredSize();

        UiTestSupport.atDoubleUiScale(() -> {
            Recorder atTwoHundred = rowsOf(StandardComponentTypes.GAME_BOY_CORE);

            assertThat(named(atTwoHundred, GameBoyCoreRows.FACE_NAME).getPreferredSize())
                    .isEqualTo(new Dimension(2 * faceAtOneHundred.width, 2 * faceAtOneHundred.height));
            assertThat(firstSwatchOf(atTwoHundred).getPreferredSize())
                    .isEqualTo(new Dimension(2 * swatchAtOneHundred.width, 2 * swatchAtOneHundred.height));
        });
    }

    @Test
    void aFaceInANarrowPanelShrinksToFitInsteadOfBeingCut() {
        JComponent face = named(rowsOf(StandardComponentTypes.GAME_BOY_CORE), GameBoyCoreRows.FACE_NAME);
        int narrow = face.getPreferredSize().width / 2;

        face.setSize(narrow, face.getPreferredSize().height);

        assertThat(face.getPreferredSize().height).isEqualTo(GameBoyCoreInspectorFace.size().height / 2);
        int faceWidth = GameBoyCoreInspectorFace.size().width;
        assertThat(GameBoyInspectorFaceView.scaleFor(narrow, 1, faceWidth)).isEqualTo(0.5);
    }

    @Test
    void aFaceInAWidePanelGrowsToItsWidthUpToTwiceItsSize() {
        JComponent face = named(rowsOf(StandardComponentTypes.GAME_BOY_CORE), GameBoyCoreRows.FACE_NAME);
        int faceWidth = GameBoyCoreInspectorFace.size().width;

        face.setSize((int) Math.round(faceWidth * 1.5 * UIScale.scale(1f)), 10);

        assertThat(face.getPreferredSize().height)
                .isCloseTo((int) Math.round(GameBoyCoreInspectorFace.size().height * 1.5 * UIScale.scale(1f)),
                        org.assertj.core.data.Offset.offset(2));
        assertThat(GameBoyInspectorFaceView.scaleFor(faceWidth * 3 / 2, 1, faceWidth)).isEqualTo(1.5);
        assertThat(GameBoyInspectorFaceView.scaleFor(faceWidth * 4, 1, faceWidth)).isEqualTo(2);
    }

    @Test
    void theWholeFaceIsPaintedInsideANarrowPanelAtDoubleInterfaceSize() throws Exception {
        UiTestSupport.atDoubleUiScale(() -> {
            JComponent face = named(rowsOf(StandardComponentTypes.GAME_BOY_CORE), GameBoyCoreRows.FACE_NAME);
            int narrow = face.getPreferredSize().width * 2 / 3;
            face.setSize(narrow, face.getPreferredSize().height);
            face.setSize(narrow, face.getPreferredSize().height);
            BufferedImage image = new BufferedImage(narrow, face.getHeight(), BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D graphics = image.createGraphics();
            face.paint(graphics);
            graphics.dispose();

            int lastPaintedColumn = lastPaintedColumn(image);

            assertThat(lastPaintedColumn).isGreaterThan(narrow / 2).isLessThan(narrow - 1);
        });
    }

    private static int lastPaintedColumn(BufferedImage image) {
        for (int x = image.getWidth() - 1; x >= 0; x--) {
            for (int y = 0; y < image.getHeight(); y++) {
                if (image.getRGB(x, y) >>> 24 != 0) {
                    return x;
                }
            }
        }
        return -1;
    }

    private static JComponent named(Recorder recorder, String name) {
        return (JComponent) recorder.wide.stream().filter(component -> name.equals(component.getName()))
                .findFirst().orElseThrow();
    }

    private static JComponent firstSwatchOf(Recorder recorder) {
        return (JComponent) ((Container) named(recorder, GameBoyCoreRows.LEGEND_NAME)).getComponent(0);
    }
}
