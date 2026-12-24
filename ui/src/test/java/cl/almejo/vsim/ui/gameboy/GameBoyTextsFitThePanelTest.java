package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.Selection;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.DmgCpuRowsSamples;
import cl.almejo.vsim.ui.paint.GameBoyCartridgeSamples;
import cl.almejo.vsim.ui.panels.PropertiesPanel;

import com.formdev.flatlaf.FlatLightLaf;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.swing.JLabel;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/** At the panel's usual width, the Game Boy parts' rows in Propiedades show their texts whole, in both languages. */
class GameBoyTextsFitThePanelTest {

    private static final int PANEL_WIDTH = 280;
    private static final int PANEL_HEIGHT = 5000;

    private static LookAndFeel previousLookAndFeel;

    private OpenDocument openDocument;

    @BeforeAll
    static void installTheLookOfTheEditor() throws Exception {
        previousLookAndFeel = UIManager.getLookAndFeel();
        UIManager.setLookAndFeel(new FlatLightLaf());
    }

    @AfterAll
    static void restoreTheLook() throws Exception {
        UIManager.setLookAndFeel(previousLookAndFeel);
    }

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
    }

    @AfterEach
    void close() {
        Messages.initialize(Messages.SPANISH);
        openDocument.close();
    }

    @ParameterizedTest
    @CsvSource({"es, game-boy-core", "en, game-boy-core", "es, game-boy-video", "en, game-boy-video",
            "es, game-boy-sound", "en, game-boy-sound", "es, game-boy-system", "en, game-boy-system",
            "es, game-boy-cartridge", "en, game-boy-cartridge", "es, dmg-cpu", "en, dmg-cpu"})
    void noTextIsCutAtTheUsualWidth(String language, String typeId) {
        Messages.initialize(Locale.forLanguageTag(language));
        Component part = UiTestSupport.place(openDocument, typeId, 0, 0, Map.of());
        Selection selection = new Selection();
        PropertiesPanel panel = new PropertiesPanel(openDocument, selection);
        Function<OpenDocument, SimulationSnapshot> snapshots = opened -> new SimulationSnapshot(0, 0, 0, true,
                Map.of(), Map.of(part.id().value(), stateOf(typeId)), List.of(), Optional.empty());
        panel.addComponentRows(new GameBoyCoreRows(openDocument, () -> ColorScheme.LIGHT, snapshots));
        panel.addComponentRows(new GameBoyVideoRows(openDocument, () -> ColorScheme.LIGHT, snapshots));
        panel.addComponentRows(new GameBoySoundRows(openDocument, () -> ColorScheme.LIGHT, snapshots));
        panel.addComponentRows(new GameBoySystemRows(openDocument, () -> ColorScheme.LIGHT, snapshots));
        panel.addComponentRows(new GameBoyCartridgeRows(null, openDocument, () -> ColorScheme.LIGHT, snapshots,
                null, Optional.empty()));
        DmgCpuRows chipRows = new DmgCpuRows(openDocument, () -> ColorScheme.LIGHT, snapshots);
        panel.addComponentRows(chipRows);
        selection.select(part.id());
        panel.setSize(PANEL_WIDTH, PANEL_HEIGHT);
        List<String> cut = new ArrayList<>();
        for (String block : List.of(DmgCpuTypes.BLOCK_CORE, DmgCpuTypes.BLOCK_VIDEO, DmgCpuTypes.BLOCK_SOUND,
                DmgCpuTypes.BLOCK_SYSTEM)) {
            chipRows.open(part.id(), block); // only the chip has them; a loose part is looked at again
            for (int pass = 0; pass < 3; pass++) { // the faces know their height only once they have a width
                UiTestSupport.layOut(panel);
            }
            cut.addAll(cutTexts(panel, panel));
        }

        assertThat(cut).isEmpty();
        panel.dispose();
    }

    private static VisibleState stateOf(String typeId) {
        DmgCpuState chip = DmgCpuRowsSamples.playing();
        return switch (typeId) {
            case StandardComponentTypes.GAME_BOY_CORE -> chip.core();
            case StandardComponentTypes.GAME_BOY_VIDEO -> chip.video();
            case StandardComponentTypes.GAME_BOY_SOUND -> chip.sound();
            case StandardComponentTypes.GAME_BOY_SYSTEM -> chip.system();
            case StandardComponentTypes.GAME_BOY_CARTRIDGE -> GameBoyCartridgeSamples.busy();
            default -> chip;
        };
    }

    /** The texts narrower than they need, or past the right side of the panel, in what is in sight. */
    private static List<String> cutTexts(Container root, Container panel) {
        List<String> cut = new ArrayList<>();
        for (java.awt.Component child : root.getComponents()) {
            if (!child.isVisible()) {
                continue;
            }
            if (child instanceof JLabel label && label.getText() != null && !label.getText().isEmpty()) {
                int right = SwingUtilities.convertPoint(label, label.getWidth(), 0, panel).x;
                if (label.getPreferredSize().width > label.getWidth() || right > panel.getWidth()) {
                    cut.add(label.getPreferredSize().width + " in " + label.getWidth() + ": " + label.getText());
                }
            }
            if (child instanceof ColourSwatch swatch && swatch.getWidth() < swatch.getPreferredSize().width) {
                cut.add("a square of the legend, " + swatch.getWidth() + " wide");
            }
            if (child instanceof Container container) {
                cut.addAll(cutTexts(container, panel));
            }
        }
        return cut;
    }
}
