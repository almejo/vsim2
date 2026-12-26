package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySoundState;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySound;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.GameBoySoundFace;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JSlider;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * What Propiedades shows for a «Sonido Game Boy»: the scopes, the listening controls (each change one undo step and
 * only a parameter), the registers with their meaning and the wave RAM.
 */
class GameBoySoundRowsTest {

    private OpenDocument openDocument;
    private GameBoySoundRows rows;
    private Component part;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        part = place(openDocument, StandardComponentTypes.GAME_BOY_SOUND, 0, 0, Map.of());
        VisibleState state = new GameBoySoundState(runningChip(), false, false, false, false);
        rows = new GameBoySoundRows(openDocument, () -> ColorScheme.LIGHT, opened -> new SimulationSnapshot(0, 0, 0,
                true, Map.of(), Map.of(part.id().value(), state), List.of(), Optional.empty()));
    }

    @AfterEach
    void close() {
        Messages.initialize(Messages.SPANISH);
        openDocument.close();
    }

    private static GameBoySound.State runningChip() {
        GameBoySound sound = new GameBoySound();
        sound.write(0xFF26, 0x80);
        sound.write(0xFF25, 0x11);
        sound.write(0xFF24, 0x77);
        sound.write(0xFF12, 0xF0);
        sound.write(0xFF11, 0x80);
        sound.write(0xFF13, 0x00);
        sound.write(0xFF14, 0x87);
        for (int cycle = 0; cycle < 50_000; cycle++) {
            sound.step();
        }
        return sound.state();
    }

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

    private Recorder recorded() {
        Recorder recorder = new Recorder();
        rows.addRows(part, recorder);
        return recorder;
    }

    private static <T extends java.awt.Component> T find(java.awt.Component root, String name, Class<T> type) {
        if (type.isInstance(root) && name.equals(root.getName())) {
            return type.cast(root);
        }
        if (root instanceof Container container) {
            for (java.awt.Component child : container.getComponents()) {
                T found = find(child, name, type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private <T extends java.awt.Component> T control(String name, Class<T> type) {
        for (java.awt.Component component : recorded().wide) {
            T found = find(component, name, type);
            if (found != null) {
                return found;
            }
        }
        throw new AssertionError("no control named " + name);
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

    private static int colouredPixels(BufferedImage image, int background) {
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                count += image.getRGB(x, y) != background ? 1 : 0;
            }
        }
        return count;
    }

    @Test
    void anotherComponentGetsNoRows() {
        Recorder recorder = new Recorder();
        rows.addRows(place(openDocument, StandardComponentTypes.AND, 20, 0, Map.of()), recorder);

        assertThat(recorder.sections).isEmpty();
        assertThat(recorder.wide).isEmpty();
    }

    @Test
    void theSoundPartGetsItsScopesItsListeningItsRegistersAndItsWaveRamUnderTheirHeaders() {
        Recorder recorder = recorded();

        assertThat(recorder.sections).containsExactly("Sonido", "Qué se escucha", "Registros",
                "RAM de onda (32 muestras)");
        assertThat(recorder.wide).extracting(java.awt.Component::getName).contains(GameBoySoundRows.FACE_NAME,
                GameBoySoundRows.LISTENING_NAME, GameBoySoundRows.REGISTERS_NAME, GameBoySoundRows.WAVE_NAME);
    }

    @Test
    void theScopesAreDrawnWhereTheChipIsPlaying() {
        GameBoyInspectorFaceView face = (GameBoyInspectorFaceView) recorded().wide.stream()
                .filter(component -> GameBoySoundRows.FACE_NAME.equals(component.getName())).findFirst().orElseThrow();

        BufferedImage image = paint(face);

        assertThat(colouredPixels(image, image.getRGB(0, 0))).isGreaterThan(500);
    }

    @Test
    void theRegistersShowTheirValueAndMeaningNow() {
        JComponent details = (JComponent) recorded().wide.stream()
                .filter(component -> GameBoySoundRows.REGISTERS_NAME.equals(component.getName())).findFirst()
                .orElseThrow();
        List<String> texts = new ArrayList<>();
        collect(details, texts);

        assertThat(texts).contains("NR10", "NR52", "FF26", "F0").anyMatch(text -> text.contains("pulso de 50 %"))
                .anyMatch(text -> text.contains("izquierdo 8, derecho 8"));
    }

    private static void collect(Container root, List<String> texts) {
        for (java.awt.Component child : root.getComponents()) {
            if (child instanceof JLabel label) {
                texts.add(label.getText());
            }
            if (child instanceof Container container) {
                collect(container, texts);
            }
        }
    }

    @Test
    void theSwitchOfAChannelSilencesItWithOneEditThatUndoTakesBack() {
        JCheckBox sounds = control(GameBoySoundRows.CHANNEL_PREFIX + "3" + GameBoySoundRows.SWITCH_SUFFIX,
                JCheckBox.class);
        assertThat(sounds.isSelected()).isTrue();

        sounds.doClick();

        assertThat(openDocument.document().component(part.id()).orElseThrow().parameters())
                .containsEntry(GameBoySoundTypes.channelMuted(2), true);
        assertThat(openDocument.history().undoCommand()).isPresent();
        openDocument.history().undo();
        assertThat(openDocument.document().component(part.id()).orElseThrow().parameters())
                .doesNotContainEntry(GameBoySoundTypes.channelMuted(2), true);
    }

    @Test
    void aVolumeIsOneEditWhenTheSliderIsLetGoNotWhileItMoves() {
        JSlider slider = control(GameBoySoundRows.PART_PREFIX + GameBoySoundRows.SLIDER_SUFFIX, JSlider.class);

        slider.setValueIsAdjusting(true);
        slider.setValue(30);
        slider.setValue(40);
        assertThat(openDocument.document().component(part.id()).orElseThrow().parameters())
                .containsEntry(GameBoySoundTypes.VOLUME, 100);
        slider.setValueIsAdjusting(false);

        assertThat(openDocument.document().component(part.id()).orElseThrow().parameters())
                .containsEntry(GameBoySoundTypes.VOLUME, 40);
    }

    @Test
    void continuousSoundIsACheckBoxUnderTheWholePartOnByDefaultOneEditThatUndoTakesBack() {
        JCheckBox continuous = control(GameBoySoundRows.CONTINUOUS_NAME, JCheckBox.class);
        assertThat(continuous.isSelected()).isTrue();
        assertThat(continuous.getText()).isEqualTo("Sonido continuo");

        continuous.doClick();

        assertThat(openDocument.document().component(part.id()).orElseThrow().parameters())
                .containsEntry(GameBoySoundTypes.CONTINUOUS, false);
        openDocument.history().undo();
        assertThat(openDocument.document().component(part.id()).orElseThrow().parameters())
                .doesNotContainEntry(GameBoySoundTypes.CONTINUOUS, false);
    }

    @Test
    void continuousSoundIsGreyedWhileThePartIsSilentAndKeepsWhatWasChosen() {
        String tip = control(GameBoySoundRows.CONTINUOUS_NAME, JCheckBox.class).getToolTipText();

        control(GameBoySoundRows.PART_PREFIX + GameBoySoundRows.SWITCH_SUFFIX, JCheckBox.class).doClick();
        JCheckBox silent = control(GameBoySoundRows.CONTINUOUS_NAME, JCheckBox.class);

        assertThat(silent.isEnabled()).isFalse();
        assertThat(silent.isSelected()).isTrue();
        assertThat(silent.getToolTipText()).startsWith("Sin efecto mientras el sonido está en silencio");
        control(GameBoySoundRows.PART_PREFIX + GameBoySoundRows.SWITCH_SUFFIX, JCheckBox.class).doClick();
        JCheckBox sounding = control(GameBoySoundRows.CONTINUOUS_NAME, JCheckBox.class);
        assertThat(sounding.isEnabled()).isTrue();
        assertThat(sounding.getToolTipText()).isEqualTo(tip);
    }

    @Test
    void aClickOnTheGreyedSwitchOfTheFaceChangesNothing() {
        GameBoySoundControls.setMuted(openDocument, part, true);
        Component muted = openDocument.document().component(part.id()).orElseThrow();

        GameBoySoundControls.click(openDocument, muted, GameBoySoundFace.Control.CONTINUOUS);

        assertThat(openDocument.document().component(part.id()).orElseThrow().parameters())
                .doesNotContainEntry(GameBoySoundTypes.CONTINUOUS, false);
    }
}
