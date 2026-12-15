package cl.almejo.vsim.core.command;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.simulation.history.HistoryOverride;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class SetHistoryOverrideCommandTest {

    private final CircuitDocument document = new CircuitDocument();
    private final History history = new History(document);

    @Test
    void aCircuitHasNoOverrideUntilOneIsChosen() {
        assertThat(document.historyOverride()).isEmpty();
    }

    @Test
    void choosingOneIsOneUndoStepThatMarksTheDocumentModified() {
        HistoryOverride chosen = new HistoryOverride(128, 5_000);

        history.execute(SetHistoryOverrideCommand.changing(document, Optional.of(chosen)).orElseThrow());

        assertThat(document.historyOverride()).contains(chosen);
        assertThat(history.isModified()).isTrue();
        assertThat(history.undoDescription()).contains("command.setHistoryOverride");
        history.undo();
        assertThat(document.historyOverride()).isEmpty();
        assertThat(history.isModified()).isFalse();
        history.redo();
        assertThat(document.historyOverride()).contains(chosen);
    }

    @Test
    void goingBackToThePreferencesIsAStepToo() {
        document.setHistoryOverride(Optional.of(new HistoryOverride(128, 5_000)));

        history.execute(SetHistoryOverrideCommand.changing(document, Optional.empty()).orElseThrow());

        assertThat(document.historyOverride()).isEmpty();
        history.undo();
        assertThat(document.historyOverride()).contains(new HistoryOverride(128, 5_000));
    }

    @Test
    void theSameChoiceIsNoCommand() {
        assertThat(SetHistoryOverrideCommand.changing(document, Optional.empty())).isEmpty();
        document.setHistoryOverride(Optional.of(new HistoryOverride(128, 5_000)));
        assertThat(SetHistoryOverrideCommand.changing(document, Optional.of(new HistoryOverride(128, 5_000))))
                .isEmpty();
    }

    @Test
    void aCopyKeepsTheOverride() {
        document.setHistoryOverride(Optional.of(new HistoryOverride(128, 5_000)));

        assertThat(document.copy().historyOverride()).contains(new HistoryOverride(128, 5_000));
    }

    @Test
    void anOverrideOutOfTheBoundsIsRefused() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new HistoryOverride(0, 5_000))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new HistoryOverride(64, 10))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void clampingBringsAnyNumberInsideTheBounds() {
        assertThat(HistoryOverride.clamped(-5, 0)).isEqualTo(new HistoryOverride(8, 1_000));
        assertThat(HistoryOverride.clamped(1e18, 1e18)).isEqualTo(new HistoryOverride(1_024, 1_000_000));
        assertThat(HistoryOverride.clamped(100.4, 5_000.6)).isEqualTo(new HistoryOverride(100, 5_001));
    }
}
