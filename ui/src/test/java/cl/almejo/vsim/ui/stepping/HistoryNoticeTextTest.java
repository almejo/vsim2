package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.HistoryNotice;
import cl.almejo.vsim.core.simulation.history.HistoryClearReason;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class HistoryNoticeTextTest {

    @Test
    void eachClearingReasonAndTheDiscardedFutureHaveTheirSentence() {
        assertThat(HistoryNoticeText.of(new HistoryNotice(1, Optional.of(HistoryClearReason.EDIT))))
                .isEqualTo("Editaste el circuito: se borró la historia para volver atrás");
        assertThat(HistoryNoticeText.of(new HistoryNotice(2, Optional.of(HistoryClearReason.RESTART))))
                .isEqualTo("Reiniciaste la simulación: se borró la historia para volver atrás");
        assertThat(HistoryNoticeText.of(new HistoryNotice(3, Optional.of(HistoryClearReason.MEMORY_EDIT))))
                .startsWith("Cambió el contenido de una memoria");
        assertThat(HistoryNoticeText.of(new HistoryNotice(4, Optional.of(HistoryClearReason.TURNED_OFF))))
                .isEqualTo("Apagaste la historia: se borró lo guardado");
        assertThat(HistoryNoticeText.of(new HistoryNotice(5, Optional.empty())))
                .isEqualTo("Cambiaste una entrada: se descartó la historia posterior");
    }
}
