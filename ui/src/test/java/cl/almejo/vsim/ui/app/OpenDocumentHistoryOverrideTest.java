package cl.almejo.vsim.ui.app;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.simulation.history.HistoryOverride;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** A circuit's own history settings over Preferencias' ones: the editor side (the document side is in core). */
class OpenDocumentHistoryOverrideTest {

    private static final HistoryOverride OWN = new HistoryOverride(128, 5_000);

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final OpenDocument openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());

    @AfterEach
    void close() {
        openDocument.close();
    }

    @Test
    void switchingTheHistoryOnTakesTheCircuitsOwnSettingsInsteadOfThePreferences() {
        openDocument.setHistoryOverride(Optional.of(OWN));

        openDocument.setHistory(true, preferences.historyLimits());

        assertThat(openDocument.historyLimits()).isEqualTo(OWN.limits());
        awaitSimulation(openDocument);
        assertThat(openDocument.latestHistory().limitBytes()).isEqualTo(128L * 1024 * 1024);
    }

    @Test
    void choosingThemWithTheHistoryOnAppliesThemWithoutClearingWhatItKeeps() {
        place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of("time-up", 3, "time-down", 2));
        openDocument.pause();
        awaitSimulation(openDocument);
        openDocument.setHistory(true, preferences.historyLimits());
        awaitSimulation(openDocument);
        openDocument.advanceToNextEvent();
        openDocument.advanceToNextEvent();
        awaitSimulation(openDocument);
        int steps = openDocument.latestHistory().steps();
        long time = openDocument.latestSnapshot().time();
        long noticeBefore = openDocument.latestHistoryNotice().map(notice -> notice.sequence()).orElse(0L);
        assertThat(steps).isGreaterThan(0);

        openDocument.setHistoryOverride(Optional.of(OWN));
        awaitSimulation(openDocument);

        assertThat(openDocument.latestHistory().limitBytes()).isEqualTo(128L * 1024 * 1024);
        assertThat(openDocument.latestHistory().steps()).as("nothing dropped, nothing cleared").isEqualTo(steps);
        assertThat(openDocument.latestHistory().enabled()).isTrue();
        assertThat(openDocument.latestHistoryNotice().map(notice -> notice.sequence()).orElse(0L))
                .as("no notice: the history was not cleared").isEqualTo(noticeBefore);
        assertThat(openDocument.latestSnapshot().time()).as("the simulation was not restarted").isEqualTo(time);
        assertThat(openDocument.keepsHistory()).isTrue();
    }

    @Test
    void theChoiceIsOneUndoStepThatModifiesTheDocumentAndUndoRestoresThePreferencesLimit() {
        openDocument.setHistory(true, preferences.historyLimits());
        awaitSimulation(openDocument);
        assertThat(openDocument.isModified()).isFalse();

        openDocument.setHistoryOverride(Optional.of(OWN));
        awaitSimulation(openDocument);

        assertThat(openDocument.isModified()).isTrue();
        assertThat(openDocument.historyOverride()).contains(OWN);
        openDocument.history().undo();
        awaitSimulation(openDocument);
        assertThat(openDocument.historyOverride()).isEmpty();
        assertThat(openDocument.isModified()).isFalse();
        assertThat(openDocument.historyLimits()).isEqualTo(preferences.historyLimits());
        assertThat(openDocument.latestHistory().limitBytes()).isEqualTo(64L * 1024 * 1024);
        openDocument.history().redo();
        awaitSimulation(openDocument);
        assertThat(openDocument.latestHistory().limitBytes()).isEqualTo(128L * 1024 * 1024);
    }

    @Test
    void aPreferenceChangeReachesOnlyACircuitThatFollowsThePreferences() {
        openDocument.setHistory(true, preferences.historyLimits());
        preferences.setHistoryMegabytes(32);
        openDocument.setHistoryLimits(preferences.historyLimits());
        assertThat(openDocument.historyLimits().bytes()).isEqualTo(32L * 1024 * 1024);

        openDocument.setHistoryOverride(Optional.of(OWN));
        preferences.setHistoryMegabytes(16);
        preferences.setEventsPerPhoto(9_000);
        openDocument.setHistoryLimits(preferences.historyLimits());

        assertThat(openDocument.historyLimits()).isEqualTo(OWN.limits());
        openDocument.history().undo();
        assertThat(openDocument.historyLimits()).as("undo goes back to the preferences as they are now")
                .isEqualTo(new HistoryLimits(16L * 1024 * 1024, 9_000));
    }

    @Test
    void theHistoryStillStartsOffWhateverTheCircuitHolds() {
        openDocument.setHistoryOverride(Optional.of(OWN));

        assertThat(openDocument.keepsHistory()).isFalse();
    }
}
