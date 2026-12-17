package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ParameterProfile;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import java.awt.Component;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The Pantalla de píxeles' properties: names, order, palettes by bits, profiles and refusals (spec §3.2, §3.3). */
class PixelScreenFormTest {

    private final ComponentType type = StandardComponentTypes.registry().require(StandardComponentTypes.PIXEL_SCREEN);

    @AfterEach
    void restoreSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private ParameterForm form(Map<String, Object> current) {
        return new ParameterForm(type, current);
    }

    @SuppressWarnings("unchecked")
    private static JComboBox<String> combo(ParameterForm form, String name) {
        return (JComboBox<String>) form.editor(name);
    }

    @SuppressWarnings("unchecked")
    private static String shown(JComboBox<String> box, int index) {
        String item = index < 0 ? String.valueOf(box.getSelectedItem()) : box.getItemAt(index);
        javax.swing.ListCellRenderer<Object> renderer =
                (javax.swing.ListCellRenderer<Object>) (Object) box.getRenderer();
        Component rendered = renderer.getListCellRendererComponent(new JList<>(), item, index, false, false);
        return ((JLabel) rendered).getText();
    }

    private static List<String> items(JComboBox<String> box) {
        List<String> items = new ArrayList<>();
        for (int index = 0; index < box.getItemCount(); index++) {
            items.add(box.getItemAt(index));
        }
        return items;
    }

    private static List<String> shownItems(JComboBox<String> box) {
        List<String> names = new ArrayList<>();
        for (int index = 0; index < box.getItemCount(); index++) {
            names.add(shown(box, index));
        }
        return names;
    }

    @Test
    void theWidthIsCalledAnchoNotAnchoBitsAndOtherPartsKeepTheirLabel() {
        ParameterForm form = form(Map.of());

        assertThat(form.label("width").getText()).isEqualTo("Ancho");
        assertThat(Messages.parameterName("width")).isEqualTo("Ancho (bits)");
        Messages.initialize(Locale.ENGLISH);
        assertThat(new ParameterForm(type, Map.of()).label("width").getText()).isEqualTo("Width");
        assertThat(Messages.parameterName("width")).isEqualTo("Width (bits)");
    }

    @Test
    void theRowsComeInTheGroupsOfTheSpecInOrder() {
        JPanel host = new JPanel(new java.awt.GridLayout(0, 2));
        form(Map.of()).addRowsTo(host);
        List<String> captions = new ArrayList<>();
        for (Component child : host.getComponents()) {
            if (child instanceof JLabel label) {
                captions.add(label.getText());
            }
        }

        assertThat(captions).containsSubsequence("Perfil", "Ancho", "Alto", "Bits por píxel", "Entrada",
                "Píxeles por escritura", "Flanco", "Tamaño en la hoja", "Mostrar el cursor", "Paleta");
    }

    @Test
    void theSizeOnTheSheetIsAWordFromSmallToVeryLargeAndKeepsItsStoredValues() {
        ParameterForm form = form(Map.of());
        JComboBox<String> size = combo(form, "scale");

        assertThat(shownItems(size)).containsExactly("Chica", "Mediana", "Grande", "Muy grande");
        assertThat(items(size)).containsExactly("8", "4", "2", "1");
        assertThat(size.getSelectedItem()).as("a new screen").isEqualTo("2");
        assertThat(size.getToolTipText()).isEqualTo("Solo cambia cuánto ocupa en la hoja");
        assertThat(form.label("scale").getToolTipText()).isEqualTo(size.getToolTipText());

        Messages.initialize(Locale.ENGLISH);
        ParameterForm english = new ParameterForm(type, Map.of());
        assertThat(english.label("scale").getText()).isEqualTo("Size on the sheet");
        assertThat(shownItems(combo(english, "scale"))).containsExactly("Small", "Medium", "Large", "Very large");
    }

    @Test
    void thePaletteOffersAndNamesWhatTheBitsAllow() {
        ParameterForm form = form(Map.of());
        JComboBox<String> palette = combo(form, "palette");
        assertThat(shownItems(palette)).containsExactly("Negro y blanco", "Verde", "Paleta propia");

        combo(form, "bits").setSelectedItem("2");
        assertThat(shownItems(palette)).containsExactly("Verde clásico", "Grises", "Paleta propia");
        combo(form, "bits").setSelectedItem("4");
        assertThat(shownItems(palette)).containsExactly("16 colores", "Grises", "Paleta propia");
        combo(form, "bits").setSelectedItem("8");
        assertThat(shownItems(palette)).containsExactly("256 colores", "Grises");
    }

    @Test
    void with16BitsThePaletteRowIsDisabledNotHiddenAndSaysWhy() {
        ParameterForm form = form(Map.of("bits", "16", "pixels-per-write", "2"));
        JComboBox<String> palette = combo(form, "palette");

        assertThat(palette.isEnabled()).isFalse();
        assertThat(form.rowShown("palette")).isTrue();
        assertThat(palette.getToolTipText()).contains("16 bits").contains("color");
        assertThat(form.label("palette").getToolTipText()).isEqualTo(palette.getToolTipText());
        assertThat(shown(palette, -1)).isEqualTo("No hace falta");

        combo(form, "bits").setSelectedItem("8");
        assertThat(palette.isEnabled()).isTrue();
        assertThat(palette.getToolTipText()).isNull();
    }

    @Test
    void aChangeOfBitsThatLeavesThePaletteInvalidChoosesAndSaysWhatItChose() {
        ParameterForm form = form(Map.of("bits", "2", "palette", "greens", "width", 40, "height", 24));
        List<String> commits = new ArrayList<>();
        form.addCommitListener(() -> commits.add(form.commitDescription()));

        combo(form, "bits").setSelectedItem("4");

        assertThat(combo(form, "palette").getSelectedItem()).isEqualTo("colors");
        assertThat(form.takeNotice()).hasValueSatisfying(notice -> assertThat(notice)
                .contains("Verdes").contains("4 bits").contains("16 colores"));
        assertThat(form.takeNotice()).as("said once").isEmpty();
        assertThat(form.validationError()).isEmpty();
        assertThat(form.rawValues()).containsEntry("bits", "4").containsEntry("palette", "colors")
                .containsEntry("width", 40).containsEntry("height", 24);
        assertThat(commits.get(commits.size() - 1)).isEqualTo("command.configure");
    }

    @Test
    void aPaletteThatStillSuitsStaysAndSaysNothing() {
        ParameterForm form = form(Map.of("bits", "2", "palette", "own"));

        combo(form, "bits").setSelectedItem("4");

        assertThat(combo(form, "palette").getSelectedItem()).isEqualTo("own");
        assertThat(form.takeNotice()).isEmpty();
    }

    @Test
    void aValueThatDoesNotFitIsRefusedWithItsReasonAndTheNearestWidths() {
        ParameterForm form = form(Map.of("pixels-per-write", "8"));
        ((JSpinner) form.editor("width")).setValue(30);

        assertThat(form.validationError()).hasValueSatisfying(message -> assertThat(message)
                .contains("30").contains("24").contains("32"));
    }

    @Test
    void everyProfileCanBeChosenFromEveryOtherInOneCommitWithItsValuesAndNothingElseChanged() {
        for (ParameterProfile from : type.profiles()) {
            for (ParameterProfile to : type.profiles()) {
                Map<String, Object> start = new LinkedHashMap<>(type.resolveParameters(Map.of()));
                start.put("profile", from.name());
                start.putAll(from.values());
                start.put("edge", "falling");
                start.put("show-cursor", true);
                ParameterForm form = form(start);
                List<String> commits = new ArrayList<>();
                form.addCommitListener(() -> commits.add(form.commitDescription()));

                combo(form, "profile").setSelectedItem(to.name());

                String step = from.name() + " to " + to.name();
                assertThat(commits).as(step).containsExactly("command.applyProfile");
                assertThat(form.validationError()).as(step).isEmpty();
                Map<String, Object> resolved = type.resolveParameters(form.rawValues());
                to.values().forEach((name, value) -> assertThat(String.valueOf(resolved.get(name)))
                        .as(step + " " + name).isEqualTo(String.valueOf(value)));
                assertThat(resolved).as(step).containsEntry("edge", "falling").containsEntry("show-cursor", true);
                assertThat(form.takeNotice()).as(step + ": a profile says nothing of its own").isEmpty();
            }
        }
    }

    @Test
    void aValueThatDiffersFromTheProfileIsMarkedAsInTheTerminal() {
        ParameterForm form = form(Map.of("profile", "game-boy", "width", 160, "height", 144, "bits", "2",
                "pixels-per-write", "8", "palette", "greens", "scale", "4"));
        assertThat(form.label("palette").getText()).isEqualTo("Paleta");

        combo(form, "palette").setSelectedItem("greys");

        assertThat(form.label("palette").getText()).isEqualTo("● Paleta");
        assertThat(form.label("width").getText()).isEqualTo("Ancho");
        assertThat(items(combo(form, "palette"))).contains("greys");
    }
}
