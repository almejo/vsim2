package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.io.CircuitFormat;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.DmgCpuRowsSamples;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import cl.almejo.vsim.ui.canvas.Selection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JSlider;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import java.awt.Container;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * What Propiedades shows for a «DMG-CPU»: its parameters, the «BIOS» still to come and the four tabs, each with what
 * the loose part of that block shows (the floor of the spec's §6, one assertion per item of its «In Propiedades»
 * column).
 */
class DmgCpuRowsTest {

    private OpenDocument openDocument;
    private Selection selection;
    private PropertiesPanel panel;
    private DmgCpuRows rows;
    private final Map<String, VisibleState> states = new HashMap<>();
    private Component chip;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        chip = chipAt(0);
        selection = new Selection();
        panel = new PropertiesPanel(openDocument, selection);
        java.util.function.Function<OpenDocument, SimulationSnapshot> snapshots = opened -> new SimulationSnapshot(0,
                0, 0, true, Map.of(), Map.copyOf(states), List.of(), Optional.empty());
        rows = new DmgCpuRows(openDocument, () -> ColorScheme.LIGHT, snapshots);
        panel.addComponentRows(rows);
        panel.addComponentRows(new GameBoySoundRows(openDocument, () -> ColorScheme.LIGHT, snapshots));
        selection.select(chip.id());
    }

    @AfterEach
    void close() {
        Messages.initialize(Messages.SPANISH);
        panel.dispose();
        openDocument.close();
    }

    private Component chipAt(int x) {
        Component placed = place(openDocument, StandardComponentTypes.DMG_CPU, x, 0, Map.of());
        states.put(placed.id().value(), DmgCpuRowsSamples.playing());
        return placed;
    }

    private static java.awt.Component find(Container root, String name) {
        for (java.awt.Component child : root.getComponents()) {
            if (name.equals(child.getName())) {
                return child;
            }
            if (child instanceof Container container) {
                java.awt.Component found = find(container, name);
                if (found != null) {
                    return found;
                }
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

    private JTabbedPane tabs() {
        return (JTabbedPane) find(panel, DmgCpuRows.TABS_NAME);
    }

    private Container tab(String block) {
        return (Container) find(tabs(), DmgCpuRows.TAB_PREFIX + block);
    }

    private <T> T in(String block, String name, Class<T> kind) {
        return kind.cast(find(tab(block), name));
    }

    private String accessibleNameOf(String block, String name) {
        return in(block, name, JComponent.class).getAccessibleContext().getAccessibleName();
    }

    private Object parameter(Component part, String name) {
        Component latest = openDocument.document().component(part.id()).orElseThrow();
        return openDocument.registry().typeOf(latest).resolveParameters(latest.parameters()).get(name);
    }

    @Test
    void theChipHasFourTabsCoreVideoSoundAndSystem() {
        JTabbedPane tabs = tabs();

        assertThat(tabs.getTabCount()).isEqualTo(4);
        assertThat(List.of(tabs.getTitleAt(0), tabs.getTitleAt(1), tabs.getTitleAt(2), tabs.getTitleAt(3)))
                .containsExactly("Núcleo", "Video", "Sonido", "Sistema");
    }

    @Test
    void theCoreTabShowsTheCoreOfTheChipAsTheLooseCoreDoes() {
        assertThat(accessibleNameOf(DmgCpuTypes.BLOCK_CORE, GameBoyCoreRows.FACE_NAME))
                .startsWith("DMG-CPU. PC ");
        assertThat(find(tab(DmgCpuTypes.BLOCK_CORE), GameBoyCoreRows.LEGEND_NAME)).isNotNull();
    }

    @Test
    void theCoreTabShowsTheHighRam() {
        JTable grid = in(DmgCpuTypes.BLOCK_CORE, GameBoyCoreHighRamPanel.GRID_NAME, JTable.class);

        assertThat(grid.getValueAt(0, 6)).isEqualTo("3C");
    }

    @Test
    void theVideoTabShowsTheTiles() {
        assertThat(find(tab(DmgCpuTypes.BLOCK_VIDEO), GameBoyTilesTab.NAME)).isNotNull();
    }

    @Test
    void theVideoTabShowsTheSprites() {
        assertThat(find(tab(DmgCpuTypes.BLOCK_VIDEO), GameBoySpritesTab.NAME)).isNotNull();
    }

    @Test
    void theVideoTabShowsTheBackgroundAndTheWindow() {
        assertThat(find(tab(DmgCpuTypes.BLOCK_VIDEO), GameBoyBackgroundTab.NAME)).isNotNull();
        assertThat(find(tab(DmgCpuTypes.BLOCK_VIDEO), GameBoyBackgroundTab.WINDOW_SWITCH_NAME)).isNotNull();
    }

    @Test
    void theVideoTabShowsItsFaceAndTheRegisterRowsOfTheChip() {
        assertThat(find(tab(DmgCpuTypes.BLOCK_VIDEO), GameBoyVideoRows.FACE_NAME)).isNotNull();
        Container registers = (Container) find(tab(DmgCpuTypes.BLOCK_VIDEO), GameBoyVideoRows.TABS_NAME);

        assertThat(labels(registers)).containsSubsequence("FF43", "SCX", "5A");
    }

    @Test
    void theVideoTabShowsTheColours() {
        assertThat(find(tab(DmgCpuTypes.BLOCK_VIDEO), GameBoyVideoRows.LEGEND_NAME)).isNotNull();
    }

    @Test
    void theSoundTabHasSilenceAndVolumeForEachChannelAndTheWhole() {
        for (String row : List.of(GameBoySoundRows.CHANNEL_PREFIX + 1, GameBoySoundRows.CHANNEL_PREFIX + 2,
                GameBoySoundRows.CHANNEL_PREFIX + 3, GameBoySoundRows.CHANNEL_PREFIX + 4,
                GameBoySoundRows.PART_PREFIX)) {
            assertThat(in(DmgCpuTypes.BLOCK_SOUND, row + GameBoySoundRows.SWITCH_SUFFIX, JCheckBox.class))
                    .as(row).isNotNull();
            assertThat(in(DmgCpuTypes.BLOCK_SOUND, row + GameBoySoundRows.SLIDER_SUFFIX, JSlider.class))
                    .as(row).isNotNull();
        }
    }

    @Test
    void theSoundTabHasContinuousSound() {
        assertThat(in(DmgCpuTypes.BLOCK_SOUND, GameBoySoundRows.CONTINUOUS_NAME, JCheckBox.class).isSelected())
                .isTrue();
    }

    @Test
    void theSoundTabShowsTheRegistersOfTheChip() {
        assertThat(labels(in(DmgCpuTypes.BLOCK_SOUND, GameBoySoundRows.REGISTERS_NAME, Container.class)))
                .containsSubsequence("FF13", "NR13", "4D");
    }

    @Test
    void theSoundTabShowsTheWaveRam() {
        assertThat(find(tab(DmgCpuTypes.BLOCK_SOUND), GameBoySoundRows.WAVE_NAME)).isNotNull();
    }

    @Test
    void theSystemTabShowsTheSystemOfTheChipAsTheLooseSystemDoes() {
        assertThat(accessibleNameOf(DmgCpuTypes.BLOCK_SYSTEM, GameBoySystemRows.FACE_NAME))
                .startsWith("DMG-CPU. IF ").contains("TMA C0");
        assertThat(find(tab(DmgCpuTypes.BLOCK_SYSTEM), GameBoySystemRows.LEGEND_NAME)).isNotNull();
    }

    @Test
    void theSystemTabShowsTheRegisters() {
        assertThat(labels(in(DmgCpuTypes.BLOCK_SYSTEM, GameBoySystemRows.REGISTERS_NAME, Container.class)))
                .containsSubsequence("FF06", "TMA", "C0");
    }

    @Test
    void theSystemTabNamesTheEnabledInterruptsOfTheCoreInside() {
        assertThat(labels(tab(DmgCpuTypes.BLOCK_SYSTEM)))
                .contains("IE, interrupciones habilitadas (FFFF)")
                .anyMatch(text -> text.startsWith("bit 2 · "))
                .noneMatch(text -> text.contains("panel del núcleo"));
    }

    @Test
    void onlyTheChosenTabIsVisibleSoOnlyItsViewersRun() {
        assertThat(tab(DmgCpuTypes.BLOCK_CORE).isVisible()).isTrue();
        assertThat(tab(DmgCpuTypes.BLOCK_VIDEO).isVisible()).isFalse();
        assertThat(tab(DmgCpuTypes.BLOCK_SOUND).isVisible()).isFalse();
        assertThat(tab(DmgCpuTypes.BLOCK_SYSTEM).isVisible()).isFalse();

        tabs().setSelectedIndex(1);

        assertThat(tab(DmgCpuTypes.BLOCK_CORE).isVisible()).isFalse();
        assertThat(tab(DmgCpuTypes.BLOCK_VIDEO).isVisible()).isTrue();
    }

    @Test
    void aTabCanBeOpenedFromOutside() {
        rows.open(chip.id(), DmgCpuTypes.BLOCK_SOUND);

        assertThat(tab(DmgCpuTypes.BLOCK_SOUND).isVisible()).isTrue();
        assertThat(tabs().getSelectedIndex()).isEqualTo(2);
    }

    @Test
    void aTabOpenedBeforeTheChipIsSelectedShowsWhenItIs() {
        Component other = chipAt(100);

        rows.open(other.id(), DmgCpuTypes.BLOCK_SYSTEM);
        assertThat(tabs().getSelectedIndex()).isZero();
        selection.select(other.id());

        assertThat(tabs().getSelectedIndex()).isEqualTo(3);
    }

    @Test
    void theChosenTabAndViewerStayWhenAnEditBuildsThePanelAgain() {
        tabs().setSelectedIndex(1);
        ((JTabbedPane) find(tabs(), GameBoyVideoRows.TABS_NAME)).setSelectedIndex(3);

        GameBoySoundControls.setMuted(openDocument, chip, true);

        assertThat(tabs().getSelectedIndex()).isEqualTo(1);
        assertThat(((JTabbedPane) find(tabs(), GameBoyVideoRows.TABS_NAME)).getSelectedIndex()).isEqualTo(3);
    }

    @Test
    void channelSilenceAndVolumeActOnTheSelectedChipAloneOneUndoStepEach() {
        Component other = chipAt(100);
        selection.select(other.id());
        String channel = GameBoySoundRows.CHANNEL_PREFIX + 2;

        in(DmgCpuTypes.BLOCK_SOUND, channel + GameBoySoundRows.SWITCH_SUFFIX, JCheckBox.class).doClick();

        assertThat(parameter(other, GameBoySoundTypes.channelMuted(1))).isEqualTo(true);
        assertThat(parameter(chip, GameBoySoundTypes.channelMuted(1))).isEqualTo(false);
        openDocument.history().undo();
        assertThat(parameter(other, GameBoySoundTypes.channelMuted(1))).isEqualTo(false);

        in(DmgCpuTypes.BLOCK_SOUND, channel + GameBoySoundRows.SLIDER_SUFFIX, JSlider.class).setValue(40);

        assertThat(parameter(other, GameBoySoundTypes.channelVolume(1))).isEqualTo(40);
        assertThat(parameter(chip, GameBoySoundTypes.channelVolume(1))).isEqualTo(100);
        openDocument.history().undo();
        assertThat(parameter(other, GameBoySoundTypes.channelVolume(1))).isEqualTo(100);
    }

    @Test
    void aChipAndALooseSoundInOneCircuitKeepTheirOwnControls() {
        Component sound = place(openDocument, StandardComponentTypes.GAME_BOY_SOUND, 200, 0, Map.of());
        String whole = GameBoySoundRows.PART_PREFIX + GameBoySoundRows.SWITCH_SUFFIX;

        in(DmgCpuTypes.BLOCK_SOUND, whole, JCheckBox.class).doClick();

        assertThat(parameter(chip, GameBoySoundTypes.MUTED)).isEqualTo(true);
        assertThat(parameter(sound, GameBoySoundTypes.MUTED)).isEqualTo(false);

        selection.select(sound.id());
        assertThat(tabs()).isNull();
        ((JCheckBox) find(panel, whole)).doClick();

        assertThat(parameter(sound, GameBoySoundTypes.MUTED)).isEqualTo(true);
        assertThat(parameter(chip, GameBoySoundTypes.MUTED)).isEqualTo(true);
    }

    @Test
    void theNormalParametersAreListedAndTheOpenRowIsNot() {
        assertThat(find(panel, DmgCpuTypes.FORM)).isNotNull();
        assertThat(find(panel, "show-buttons")).isNotNull();
        assertThat(find(panel, "unanswered-read")).isNotNull();
        assertThat(find(panel, DmgCpuTypes.OPEN_BLOCK)).isNull();
    }

    @Test
    void biosIsInSightDisabledAndSaysNotYet() {
        JComboBox<?> bios = (JComboBox<?>) find(panel, DmgCpuRows.BIOS_NAME);

        assertThat(labels(panel)).contains("BIOS");
        assertThat(bios.getSelectedItem()).isEqualTo("Sin BIOS");
        assertThat(bios.getItemCount()).isEqualTo(1);
        assertThat(bios.isEnabled()).isFalse();
        assertThat(bios.getToolTipText()).startsWith("Todavía no");
    }

    @Test
    void biosSaysNotYetInEnglishToo() {
        Messages.initialize(java.util.Locale.ENGLISH);
        selection.clear();
        selection.select(chip.id());

        JComboBox<?> bios = (JComboBox<?>) find(panel, DmgCpuRows.BIOS_NAME);

        assertThat(bios.getSelectedItem()).isEqualTo("No BIOS");
        assertThat(bios.getToolTipText()).startsWith("Not yet");
    }

    @Test
    void nothingAboutTheBiosIsSavedInTheCircuit() {
        String saved = new CircuitFormat(openDocument.registry()).write(openDocument.document());

        assertThat(saved).contains(StandardComponentTypes.DMG_CPU).doesNotContainIgnoringCase("bios");
    }

    @Test
    void anotherPartGetsNoRowsFromTheChip() {
        Component core = place(openDocument, StandardComponentTypes.GAME_BOY_CORE, 100, 0, Map.of());

        selection.select(core.id());

        assertThat(find(panel, DmgCpuRows.TABS_NAME)).isNull();
        assertThat(find(panel, DmgCpuRows.BIOS_NAME)).isNull();
    }
}
