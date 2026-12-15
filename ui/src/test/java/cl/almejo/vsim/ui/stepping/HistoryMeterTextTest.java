package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class HistoryMeterTextTest {

    private static final long MEGABYTE = 1024L * 1024;

    @AfterEach
    void restoreSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static HistorySummary keeping(int steps, long bytes) {
        Optional<Position> oldest = Optional.of(new Position(0, 40));
        Optional<Position> cursor = Optional.of(new Position(steps, 40 + steps));
        return new HistorySummary(true, steps, bytes, 64 * MEGABYTE, oldest, cursor, cursor);
    }

    @Test
    void theMemoryAgainstTheLimit() {
        assertThat(HistoryMeterText.amount(keeping(1_234, 12 * MEGABYTE))).isEqualTo("12 / 64 MB");
        assertThat(HistoryMeterText.amount(keeping(1, MEGABYTE / 2))).isEqualTo("0,5 / 64 MB");
    }

    @Test
    void theFractionFilledIsTheBytesOverTheLimitAndNeverMoreThanAll() {
        assertThat(HistoryMeterText.fraction(keeping(10, 16 * MEGABYTE))).isCloseTo(0.25, within(1e-9));
        assertThat(HistoryMeterText.fraction(keeping(10, 80 * MEGABYTE))).isEqualTo(1.0);
        assertThat(HistoryMeterText.fraction(HistorySummary.off(64 * MEGABYTE))).isZero();
    }

    @Test
    void theTooltipSaysTheStepsKeptAndTheOldestTime() {
        assertThat(HistoryMeterText.tooltip(keeping(1_234, 12 * MEGABYTE)))
                .isEqualTo("Historia para volver atrás: 1 234 pasos guardados, el más antiguo en t = 40");
        assertThat(HistoryMeterText.tooltip(keeping(1, MEGABYTE)))
                .isEqualTo("Historia para volver atrás: 1 paso guardado, el más antiguo en t = 40");
        assertThat(HistoryMeterText.tooltip(keeping(0, 4_000)))
                .isEqualTo("Historia para volver atrás: nada guardado todavía");
    }

    @Test
    void inEnglish() {
        Messages.initialize(Locale.ENGLISH);
        assertThat(HistoryMeterText.amount(keeping(1_234, 12 * MEGABYTE))).isEqualTo("12 / 64 MB");
        assertThat(HistoryMeterText.tooltip(keeping(1_234, 12 * MEGABYTE)))
                .isEqualTo("History to go back: 1 234 steps kept, the oldest at t = 40");
        assertThat(HistoryMeterText.tooltip(keeping(0, 0))).isEqualTo("History to go back: nothing kept yet");
    }
}
