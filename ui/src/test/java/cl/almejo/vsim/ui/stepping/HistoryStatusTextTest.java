package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class HistoryStatusTextTest {

    private static final long MEGABYTE = 1024L * 1024;

    @AfterEach
    void restoreSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static HistorySummary keeping(int steps, long bytes) {
        Optional<Position> oldest = Optional.of(new Position(0, 0));
        Optional<Position> cursor = Optional.of(new Position(steps, steps));
        return new HistorySummary(true, steps, bytes, 64 * MEGABYTE, oldest, cursor, cursor);
    }

    @Test
    void theStepsAndTheMemoryAgainstTheLimit() {
        assertThat(HistoryStatusText.of(keeping(1_234, 12 * MEGABYTE)))
                .isEqualTo("Historia: 1 234 pasos · 12 MB de 64 MB");
        assertThat(HistoryStatusText.of(keeping(1, MEGABYTE / 2))).isEqualTo("Historia: 1 paso · 0,5 MB de 64 MB");
    }

    @Test
    void emptyWhenNothingIsKeptAndNothingWhenOff() {
        assertThat(HistoryStatusText.of(keeping(0, 4_000))).isEqualTo("Historia: vacía");
        assertThat(HistoryStatusText.of(HistorySummary.off(64 * MEGABYTE))).isEmpty();
    }

    @Test
    void inEnglish() {
        Messages.initialize(Locale.ENGLISH);
        assertThat(HistoryStatusText.of(keeping(1_234, 12 * MEGABYTE)))
                .isEqualTo("History: 1 234 steps · 12 MB of 64 MB");
        assertThat(HistoryStatusText.of(keeping(0, 0))).isEqualTo("History: empty");
    }
}
