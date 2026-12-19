package cl.almejo.vsim.ui.pixels;

import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.pixels.OwnPalette;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.Selection;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.ColorSwatches;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Container;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** «Paleta propia» in Propiedades: one swatch per number, each change one undo step (spec §3.2). */
class PixelScreenRowsTest {

    private OpenDocument openDocument;
    private final Selection selection = new Selection();
    private PropertiesPanel panel;
    private Component screen;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        panel = new PropertiesPanel(openDocument, selection);
        panel.addComponentRows(new PixelScreenRows(openDocument));
    }

    @AfterEach
    void close() {
        Messages.initialize(Messages.SPANISH);
        panel.dispose();
        openDocument.close();
    }

    private void show(Map<String, Object> parameters) {
        screen = place(openDocument, StandardComponentTypes.PIXEL_SCREEN, 0, 0, parameters);
        selection.select(screen.id());
    }

    private Map<String, Object> parameters() {
        return openDocument.document().component(screen.id()).orElseThrow().parameters();
    }

    private String ownPalette() {
        return String.valueOf(openDocument.registry().typeOf(screen).resolveParameters(parameters())
                .get(PixelScreenTypes.OWN_PALETTE));
    }

    private void setBits(String bits) {
        Map<String, Object> changed = new java.util.HashMap<>(openDocument.registry().typeOf(screen)
                .resolveParameters(parameters()));
        changed.put("bits", bits);
        openDocument.execute(new cl.almejo.vsim.core.command.ChangeParametersCommand(screen.id(),
                openDocument.registry().typeOf(screen), changed));
    }

    @SuppressWarnings("unchecked")
    private ColorSwatches<Integer> find(String name) {
        return (ColorSwatches<Integer>) search(panel, name);
    }

    private static java.awt.Component search(Container root, String name) {
        for (java.awt.Component child : root.getComponents()) {
            if (name.equals(child.getName())) {
                return child;
            }
            if (child instanceof Container container && search(container, name) != null) {
                return search(container, name);
            }
        }
        return null;
    }

    @Test
    void theSwatchesAreOnlyThereWithTheOwnPalette() {
        show(Map.of("palette", "own"));
        assertThat(find(PixelScreenRows.NUMBERS_NAME)).isNotNull();

        openDocument.execute(new cl.almejo.vsim.core.command.ChangeParametersCommand(screen.id(),
                openDocument.registry().typeOf(screen), Map.of("palette", "greys")));

        assertThat(find(PixelScreenRows.NUMBERS_NAME)).isNull();
    }

    @Test
    void thereIsOneSwatchPerNumberOfTheBitsAndNoneWith16() {
        for (String bits : List.of("1", "2", "4")) {
            show(Map.of("palette", "own", "bits", bits));
            assertThat(find(PixelScreenRows.NUMBERS_NAME).values()).hasSize(1 << Integer.parseInt(bits));
            selection.clear();
        }
        show(Map.of("palette", "own", "bits", "16", "pixels-per-write", "4"));
        assertThat(find(PixelScreenRows.NUMBERS_NAME)).isNull();
    }

    @Test
    void theNumberOfEachSwatchIsReadableNotOnlyItsColour() {
        show(Map.of("palette", "own", "bits", "4"));
        ColorSwatches<Integer> numbers = find(PixelScreenRows.NUMBERS_NAME);

        for (int number = 0; number < numbers.values().size(); number++) {
            assertThat(numbers.swatch(number).getToolTipText()).startsWith("Número " + number + ":");
            assertThat(numbers.swatch(number).getAccessibleContext().getAccessibleName())
                    .startsWith("Número " + number);
        }
        Messages.initialize(Locale.ENGLISH);
        selection.clear();
        selection.select(screen.id());
        assertThat(find(PixelScreenRows.NUMBERS_NAME).swatch(3).getToolTipText()).startsWith("Number 3:");
    }

    @Test
    void pickingAColourForANumberIsOneUndoStepAndKeepsTheOthers() {
        show(Map.of("palette", "own", "bits", "2"));
        String before = ownPalette();
        find(PixelScreenRows.NUMBERS_NAME).swatch(2).doClick();
        ColorSwatches<Integer> colors = find(PixelScreenRows.COLORS_NAME);
        int target = colors.values().stream().filter(rgb -> !before.contains(String.format("%06X", rgb)))
                .findFirst().orElseThrow();

        colors.swatch(colors.values().indexOf(target)).doClick();

        List<Integer> after = OwnPalette.colors(ownPalette());
        assertThat(after.get(2)).isEqualTo(target);
        assertThat(after.subList(3, 16)).isEqualTo(OwnPalette.colors(before).subList(3, 16));
        assertThat(after.subList(0, 2)).isEqualTo(OwnPalette.colors(before).subList(0, 2));
        assertThat(openDocument.history().undoDescription()).contains("command.ownPaletteColor");

        openDocument.history().undo();
        assertThat(ownPalette()).isEqualTo(before);
        assertThat(openDocument.history().undoDescription()).contains("command.add");
    }

    @Test
    void theNumberChosenIsKeptWhileTheColourIsPicked() {
        show(Map.of("palette", "own", "bits", "4"));
        find(PixelScreenRows.NUMBERS_NAME).swatch(5).doClick();
        ColorSwatches<Integer> colors = find(PixelScreenRows.COLORS_NAME);
        colors.swatch(0).doClick();

        assertThat(find(PixelScreenRows.NUMBERS_NAME).selectedValue()).isEqualTo(5);
    }

    @Test
    void fewerBitsKeepTheColoursBeyondAndMoreBitsGetThemBack() {
        show(Map.of("palette", "own", "bits", "4"));
        find(PixelScreenRows.NUMBERS_NAME).swatch(9).doClick();
        ColorSwatches<Integer> colors = find(PixelScreenRows.COLORS_NAME);
        colors.swatch(colors.values().size() - 1).doClick();
        String chosen = ownPalette();

        setBits("2");
        assertThat(find(PixelScreenRows.NUMBERS_NAME).values()).hasSize(4);
        assertThat(ownPalette()).isEqualTo(chosen);

        setBits("4");
        assertThat(find(PixelScreenRows.NUMBERS_NAME).values()).hasSize(16);
        assertThat(ownPalette()).isEqualTo(chosen);
    }

    @Test
    void aColourOfThePaletteThatIsNotAPresetIsStillOnTheRowAndChosen() {
        show(Map.of("palette", "own", "bits", "1", "own-palette", "#123456,#FFFFFF"));

        ColorSwatches<Integer> colors = find(PixelScreenRows.COLORS_NAME);

        assertThat(colors.selectedValue()).isEqualTo(0x123456);
        assertThat(colors.values()).contains(0x123456);
        assertThat(new Color(colors.selectedValue()).getRGB() & 0xFFFFFF).isEqualTo(0x123456);
    }
}
