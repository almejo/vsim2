package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.OptionalDouble;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/** What the faces say about «Sonido continuo», with a fake clock for how long a fall is shown. */
class SteadySoundShownTest {

    private final AtomicLong now = new AtomicLong(1_000);

    @BeforeEach
    void fakeClock() {
        SteadySoundShown.useClock(now::get);
        SteadySoundShown.clear();
    }

    @AfterEach
    void realClock() {
        SteadySoundShown.clear();
        SteadySoundShown.useClock(System::nanoTime);
    }

    @Test
    void offOnFindingAndHoldingEachSayWhatTheyAre() {
        assertThat(GameBoySoundTexts.continuous(false)).isEqualTo("sonido continuo");
        assertThat(GameBoySoundTexts.continuous(true)).isEqualTo("continuo · buscando la velocidad");

        SteadySoundShown.show(OptionalDouble.of(0.75), false);

        assertThat(GameBoySoundTexts.continuous(true)).isEqualTo("continuo · suena a ×0,75");
        assertThat(GameBoySoundTexts.continuousDrop()).isEmpty();
    }

    @Test
    void aSilentPartSaysItsSwitchHasNoEffect() {
        GameBoySoundMixer.Listening muted = GameBoySoundMixer.Listening.of(Map.of(GameBoySoundTypes.MUTED, true));

        assertThat(GameBoySoundTexts.continuous(muted)).isEqualTo("continuo · sin efecto en silencio");
        assertThat(GameBoySoundTexts.continuous(GameBoySoundMixer.Listening.FULL))
                .isEqualTo("continuo · buscando la velocidad");
    }

    @Test
    void aSpeedPickedByHandIsSaid() {
        SteadySoundShown.show(OptionalDouble.empty(), true);

        assertThat(GameBoySoundTexts.continuous(true)).isEqualTo("continuo · velocidad elegida a mano");
    }

    @Test
    void aFallIsSaidForAFewSecondsAndARiseIsNot() {
        SteadySoundShown.show(OptionalDouble.of(0.8), false);
        SteadySoundShown.show(OptionalDouble.of(0.75), false);

        assertThat(GameBoySoundTexts.continuousDrop()).contains("bajó de ×0,80");
        now.addAndGet(SteadySoundShown.DROP_SHOWN_NANOS);
        assertThat(GameBoySoundTexts.continuousDrop()).isEmpty();

        SteadySoundShown.show(OptionalDouble.of(0.8), false);
        assertThat(GameBoySoundTexts.continuousDrop()).isEmpty();
    }
}
