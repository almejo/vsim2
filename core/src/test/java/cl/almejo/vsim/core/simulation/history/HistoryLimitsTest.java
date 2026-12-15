package cl.almejo.vsim.core.simulation.history;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HistoryLimitsTest {

    @Test
    void theBytesAndThePhotoIntervalArePositiveAndTheIntervalDefaultsToAHundredThousandEvents() {
        assertThat(HistoryLimits.of(1_024).eventsPerPhoto()).isEqualTo(HistoryLimits.DEFAULT_EVENTS_PER_PHOTO)
                .isEqualTo(100_000);
        assertThat(new HistoryLimits(1_024, 1).eventsPerPhoto()).isOne();
        assertThatThrownBy(() -> new HistoryLimits(0, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new HistoryLimits(1_024, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
