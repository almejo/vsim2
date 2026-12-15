package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.simulation.history.HistoryOverride;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.Selection;
import cl.almejo.vsim.ui.window.InspectorPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.layOut;
import static org.assertj.core.api.Assertions.assertThat;

/** «Historia para volver atrás» in the circuit's properties: its own memory and photo interval, or Preferencias'. */
class HistorySettingsRowsTest {

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final OpenDocument openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
    private final Selection selection = new Selection();
    private PropertiesPanel panel;

    @BeforeEach
    void create() {
        panel = new PropertiesPanel(openDocument, selection);
        panel.showHistorySettings(preferences);
    }

    @AfterEach
    void close() {
        panel.dispose();
        openDocument.close();
    }

    private JCheckBox useDefaults() {
        return panel.historyRows().useDefaults();
    }

    private JSpinner megabytes() {
        return panel.historyRows().megabytes();
    }

    private JSpinner eventsPerPhoto() {
        return panel.historyRows().eventsPerPhoto();
    }

    @Test
    void withNothingSelectedTheGroupFollowsThePreferencesByDefault() {
        assertThat(panel.sectionTitles()).contains("Historia para volver atrás");
        assertThat(useDefaults().getText()).isEqualTo("Usar los valores de Preferencias");
        assertThat(useDefaults().isSelected()).isTrue();
        assertThat(megabytes().isEnabled()).isFalse();
        assertThat(eventsPerPhoto().isEnabled()).isFalse();
        assertThat(megabytes().getValue()).isEqualTo(64);
        assertThat(eventsPerPhoto().getValue()).isEqualTo(100_000);
        assertThat(openDocument.isModified()).isFalse();
    }

    @Test
    void thePreferencesValuesShownFollowAPreferenceChangeLive() {
        preferences.setHistoryMegabytes(256);
        preferences.setEventsPerPhoto(20_000);

        assertThat(megabytes().getValue()).isEqualTo(256);
        assertThat(eventsPerPhoto().getValue()).isEqualTo(20_000);
        assertThat(openDocument.isModified()).as("showing them is no edit").isFalse();
    }

    @Test
    void uncheckingStartsWithTheCurrentPreferenceValuesAsOneUndoStep() {
        preferences.setHistoryMegabytes(128);

        useDefaults().doClick();

        assertThat(openDocument.historyOverride()).contains(new HistoryOverride(128, 100_000));
        assertThat(megabytes().isEnabled()).isTrue();
        assertThat(eventsPerPhoto().isEnabled()).isTrue();
        assertThat(openDocument.isModified()).isTrue();
        openDocument.history().undo();
        assertThat(openDocument.historyOverride()).isEmpty();
        assertThat(useDefaults().isSelected()).isTrue();
        assertThat(megabytes().isEnabled()).isFalse();
        openDocument.history().redo();
        assertThat(useDefaults().isSelected()).isFalse();
        assertThat(megabytes().isEnabled()).isTrue();
        assertThat(megabytes().getValue()).isEqualTo(128);
    }

    @Test
    void editingAValueIsOneUndoStepAndKeepsTheOtherOne() {
        useDefaults().doClick();

        megabytes().setValue(512);

        assertThat(openDocument.historyOverride()).contains(new HistoryOverride(512, 100_000));
        eventsPerPhoto().setValue(5_000);
        assertThat(openDocument.historyOverride()).contains(new HistoryOverride(512, 5_000));
        openDocument.history().undo();
        assertThat(openDocument.historyOverride()).contains(new HistoryOverride(512, 100_000));
        assertThat(eventsPerPhoto().getValue()).as("the controls follow an undo").isEqualTo(100_000);
    }

    @Test
    void checkingAgainGoesBackToThePreferencesAndAPreferenceChangeDoesNotTouchAnOwnSetting() {
        useDefaults().doClick();
        megabytes().setValue(512);
        preferences.setHistoryMegabytes(16);
        assertThat(megabytes().getValue()).as("its own value stays").isEqualTo(512);

        useDefaults().doClick();

        assertThat(openDocument.historyOverride()).isEmpty();
        assertThat(megabytes().getValue()).isEqualTo(16);
        assertThat(megabytes().isEnabled()).isFalse();
    }

    @Test
    void theGroupComesFromAFileWithItsOwnSettingsAlreadyUnchecked() {
        openDocument.document().setHistoryOverride(Optional.of(new HistoryOverride(32, 3_000)));
        panel.refresh();

        assertThat(useDefaults().isSelected()).isFalse();
        assertThat(megabytes().getValue()).isEqualTo(32);
        assertThat(eventsPerPhoto().getValue()).isEqualTo(3_000);
    }

    @Test
    void theSpinnersUseTheBoundsOfPreferenciasAndHaveAccessibleNames() {
        javax.swing.SpinnerNumberModel megabyteModel = (javax.swing.SpinnerNumberModel) megabytes().getModel();
        javax.swing.SpinnerNumberModel photoModel = (javax.swing.SpinnerNumberModel) eventsPerPhoto().getModel();
        assertThat(megabyteModel.getMinimum()).isEqualTo(AppPreferences.MINIMUM_HISTORY_MEGABYTES);
        assertThat(megabyteModel.getMaximum()).isEqualTo(AppPreferences.MAXIMUM_HISTORY_MEGABYTES);
        assertThat(photoModel.getMinimum()).isEqualTo(AppPreferences.MINIMUM_EVENTS_PER_PHOTO);
        assertThat(photoModel.getMaximum()).isEqualTo(AppPreferences.MAXIMUM_EVENTS_PER_PHOTO);
        assertThat(megabytes().getAccessibleContext().getAccessibleName()).isEqualTo("Memoria (MB)");
        assertThat(eventsPerPhoto().getAccessibleContext().getAccessibleName()).isEqualTo("Eventos por foto");
    }

    @Test
    void theNumbersAreExplainedOverTheirNamesAndTheirBoxes() {
        assertThat(megabytes().getToolTipText()).startsWith("<html>").contains("memoria");
        assertThat(eventsPerPhoto().getToolTipText()).startsWith("<html>").contains("una copia completa");
        assertThat(labelOf(megabytes()).getToolTipText()).isEqualTo(megabytes().getToolTipText());
        assertThat(labelOf(eventsPerPhoto()).getToolTipText()).isEqualTo(eventsPerPhoto().getToolTipText());
    }

    @Test
    void eachNumberIsOneLineWithItsWholeName() {
        panel.setSize(240, 700);
        layOut(panel);
        for (JSpinner spinner : java.util.List.of(megabytes(), eventsPerPhoto())) {
            JLabel label = labelOf(spinner);
            assertThat(label.getWidth()).as(label.getText()).isGreaterThanOrEqualTo(label.getPreferredSize().width);
            assertThat(label.getY()).isBetween(spinner.getY(), spinner.getY() + spinner.getHeight());
        }
    }

    private JLabel labelOf(JSpinner spinner) {
        return java.util.Arrays.stream(panel.getComponents())
                .filter(JLabel.class::isInstance).map(JLabel.class::cast)
                .filter(label -> label.getLabelFor() == spinner)
                .findFirst().orElseThrow();
    }

    @Test
    void nothingSticksOutOfANarrowPanel() {
        int width = 240; // the narrowest the circuit card (221 px) and the dialog insets leave
        panel.setSize(width, 700);
        layOut(panel);
        for (java.awt.Component child : panel.getComponents()) {
            assertThat(child.getX() + child.getWidth()).as(String.valueOf(child)).isLessThanOrEqualTo(width);
        }
        panel.setSize(InspectorPanel.PREFERRED_WIDTH, 700);
        layOut(panel);
        assertThat(megabytes().getWidth()).isPositive();
    }

    @Test
    void withAnElementSelectedTheGroupIsNotThere() {
        useDefaults().doClick();
        var component = cl.almejo.vsim.ui.UiTestSupport.place(openDocument, StandardComponentTypes.BUFFER, 0, 0,
                java.util.Map.of());

        selection.select(component.id());

        assertThat(panel.sectionTitles()).doesNotContain("Historia para volver atrás");
        assertThat(panel.historyRows()).isNull();
    }
}
