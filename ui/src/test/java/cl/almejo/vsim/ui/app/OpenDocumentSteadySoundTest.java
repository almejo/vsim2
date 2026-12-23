package cl.almejo.vsim.ui.app;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Sonido continuo» as the document holds it: wanted while a heard sound part has its switch on; a speed picked by
 * hand sets it aside until the switch is turned off and on again; the listeners hear each change.
 */
class OpenDocumentSteadySoundTest {

    private final OpenDocument document = OpenDocument.createEmpty(StandardComponentTypes.registry());
    private final AtomicInteger told = new AtomicInteger();

    @AfterEach
    void close() {
        document.close();
    }

    @Test
    void wantedItIsOnAndTheListenersHearIt() {
        document.addSteadySoundListener(told::incrementAndGet);

        document.wantSteadySound(true);

        assertThat(document.steadySoundOn()).isTrue();
        assertThat(document.steadySoundSetAside()).isFalse();
        assertThat(told).hasValue(1);
    }

    @Test
    void aSpeedPickedByHandSetsItAsideUntilTheSwitchIsTurnedAgain() {
        document.wantSteadySound(true);

        document.setSpeed(10);

        assertThat(document.steadySoundOn()).isFalse();
        assertThat(document.steadySoundSetAside()).isTrue();
        assertThat(document.steadySoundShare()).isEmpty();
        document.wantSteadySound(false);
        document.wantSteadySound(true);
        assertThat(document.steadySoundOn()).isTrue();
    }

    @Test
    void withoutItAPickedSpeedSetsNothingAside() {
        document.setSpeed(10);

        assertThat(document.steadySoundSetAside()).isFalse();
        assertThat(document.steadySoundOn()).isFalse();
    }
}
