package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.NetChangeProgress;
import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.simulation.NetChangeRequest;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.simulation.StepResult;
import cl.almejo.vsim.core.document.Probe;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** What a search for a wire's change tells, in both languages, with the thousands grouped as the status bar does. */
class NetChangeTextTest {

    private static final NetChangeRequest FORWARD = new NetChangeRequest("n1", "Lleno", false);
    private static final NetChangeRequest BACKWARD = new NetChangeRequest("n1", "Lleno", true);

    @AfterEach
    void restoreSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static NetChangeReport report(NetChangeRequest request, Outcome outcome, long time) {
        return new NetChangeReport(1, request, outcome, Value.ZERO, Value.ZERO, time);
    }

    @Test
    void theNoticesOfAForwardSearchThatFoundNothing() {
        assertThat(NetChangeText.of(report(FORWARD, Outcome.STABLE, 12_345)))
                .contains("«Lleno» no cambió: el circuito quedó estable.");
        assertThat(NetChangeText.of(report(FORWARD, Outcome.STOPPED, 12_345)))
                .contains("Detuviste la búsqueda en t = 12.345. «Lleno» no había cambiado.");
        assertThat(NetChangeText.of(report(FORWARD, Outcome.LIMIT, 1_234_567))).contains(
                "«Lleno» no cambió en un millón de instantes con eventos. La simulación quedó en t = 1.234.567; "
                        + "repítelo para seguir buscando.");
    }

    @Test
    void aBackwardSearchThatFoundNothingSaysTheSimulationDidNotMove() {
        assertThat(NetChangeText.of(report(BACKWARD, Outcome.NOTHING_EARLIER, 2_000))).contains(
                "«Lleno» no cambia antes en la historia guardada (desde t = 2.000). La simulación no se movió.");
        assertThat(NetChangeText.of(report(BACKWARD, Outcome.STOPPED, 2_000)))
                .hasValueSatisfying(text -> assertThat(text).contains("Detuviste la búsqueda")
                        .endsWith("La simulación no se movió."));
    }

    @Test
    void aFoundChangeAndAPausedSearchHaveTheirOwnWordsElsewhere() {
        assertThat(NetChangeText.of(report(FORWARD, Outcome.FOUND, 10))).isEmpty();
        assertThat(NetChangeText.of(report(FORWARD, Outcome.PAUSED, 10))).as("the part's usual notice").isEmpty();
    }

    @Test
    void theNoticesInEnglish() {
        Messages.initialize(Locale.ENGLISH);

        assertThat(NetChangeText.of(report(FORWARD, Outcome.STABLE, 12_345)))
                .contains("“Lleno” did not change: the circuit settled.");
        assertThat(NetChangeText.of(report(FORWARD, Outcome.STOPPED, 12_345)))
                .contains("You stopped the search at t = 12,345. “Lleno” had not changed.");
        assertThat(NetChangeText.of(report(FORWARD, Outcome.LIMIT, 1_234_567))).contains(
                "“Lleno” did not change in a million instants with events. The simulation stands at t = 1,234,567; "
                        + "repeat it to keep looking.");
        assertThat(NetChangeText.of(report(BACKWARD, Outcome.NOTHING_EARLIER, 2_000))).contains(
                "“Lleno” does not change earlier in the saved history (since t = 2,000). The simulation did not "
                        + "move.");
    }

    /** The texts say «un millón» / «a million» in words: they must follow the limit the search really has. */
    @Test
    void theLimitInTheTextsIsTheOneTheSearchHas() {
        assertThat(SimulationEngine.CLOCK_EDGE_TIME_BUDGET)
                .as("if the limit changes, so do wireChange.notice.limit (both bundles) and the docs saying it")
                .isEqualTo(1_000_000);
    }

    @Test
    void theStripSaysWhichWayAndHowFarItGot() {
        assertThat(NetChangeText.searching(new NetChangeProgress(FORWARD, 12_345)))
                .isEqualTo("Buscando el próximo cambio de «Lleno»… t = 12.345");
        assertThat(NetChangeText.searching(new NetChangeProgress(BACKWARD, 12_345)))
                .isEqualTo("Buscando el cambio anterior de «Lleno»… t = 12.345");
        Messages.initialize(Locale.ENGLISH);
        assertThat(NetChangeText.searching(new NetChangeProgress(FORWARD, 12_345)))
                .isEqualTo("Looking for the next change of “Lleno”… t = 12,345");
    }

    @Test
    void theActionsNameTheWatchedWire() {
        assertThat(NetChangeText.actionName(false, Optional.of("Lleno")))
                .isEqualTo("Avanzar hasta que cambie «Lleno»");
        assertThat(NetChangeText.actionName(true, Optional.of("Lleno")))
                .isEqualTo("Retroceder hasta que cambie «Lleno»");
        assertThat(NetChangeText.actionName(false, Optional.empty())).isEqualTo("Avanzar hasta que cambie");
        assertThat(NetChangeText.actionName(true, Optional.empty())).isEqualTo("Retroceder hasta que cambie");
    }

    private static StepResult step(long fromTime, long time) {
        return new StepResult(fromTime, time, Set.of("n1"), OptionalLong.of(time + 1));
    }

    @Test
    void theStatusNamesTheChangeAsTheWaveformsWriteItsValuesWithTheJump() {
        NetChangeReport found = new NetChangeReport(1, FORWARD, Outcome.FOUND, Value.ZERO, Value.ONE, 1_101);

        assertThat(StepStatusText.ofChange(found, Probe.FORMAT_HEX, step(1_000, 1_101), OptionalLong.of(1_200)))
                .isEqualTo("«Lleno»: 0 → 1 · (+101) · próximo: 1.200");
        assertThat(StepStatusText.ofChange(found, Probe.FORMAT_HEX, step(1_000, 1_101), OptionalLong.empty()))
                .as("nothing left to happen")
                .isEqualTo("«Lleno»: 0 → 1 · Sin eventos pendientes: el circuito está estable");
    }

    @Test
    void aBackwardChangeIsReadForwardWithAMinusJumpAndABusInItsFormat() {
        Value before = Value.of(4, 3);
        Value after = Value.of(4, 2);
        NetChangeReport found = new NetChangeReport(1, BACKWARD, Outcome.FOUND, before, after, 900);

        assertThat(StepStatusText.ofChange(found, Probe.FORMAT_HEX, step(1_001, 900), OptionalLong.of(901)))
                .isEqualTo("«Lleno»: 0x3 → 0x2 · (−101) · próximo: 901");
    }

    @Test
    void theStatusInEnglish() {
        Messages.initialize(Locale.ENGLISH);
        NetChangeReport found = new NetChangeReport(1, FORWARD, Outcome.FOUND, Value.ZERO, Value.ONE, 2_101);

        assertThat(StepStatusText.ofChange(found, Probe.FORMAT_HEX, step(1_000, 2_101), OptionalLong.of(2_200)))
                .isEqualTo("“Lleno”: 0 → 1 · (+1,101) · next: 2,200");
    }

    @Test
    void aNameOfThirtyCharactersIsWholeAndALongerOneKeepsItsStartAndItsPin() {
        String thirty = "a".repeat(28) + ".q";
        assertThat(NetChangeText.shortName(thirty)).isEqualTo(thirty);
        assertThat(NetChangeText.shortName("Contador de vueltas de la bomba principal.q"))
                .isEqualTo("Contador de vue…ba principal.q").hasSize(NetChangeText.LONGEST_NAME);
        assertThat(NetChangeText.shortName("Contador de vueltas de la bomba.fin de cuenta alta"))
                .as("a pin name longer than usual stays whole").endsWith(".fin de cuenta alta");
        assertThat(NetChangeText.shortName("x." + "y".repeat(60))).hasSize(NetChangeText.LONGEST_NAME);
        assertThat(NetChangeText.shortName("señal larga sin ningún punto en el nombre"))
                .startsWith("señal larga").endsWith("en el nombre");
    }

    @Test
    void shorteningNeverSplitsACharacterOutsideTheBasicPlane() {
        String shortened = NetChangeText.shortName("🔔".repeat(40));

        assertThat(shortened.replace("🔔", "")).isEqualTo("…");
    }

    @Test
    void everyTextShortensALongNameAndTheStatusTooltipSaysItWhole() {
        String whole = "Contador de vueltas de la bomba principal.q";
        String shown = "«Contador de vue…ba principal.q»";
        NetChangeRequest request = new NetChangeRequest("n1", whole, false);
        NetChangeReport found = new NetChangeReport(1, request, Outcome.FOUND, Value.ZERO, Value.ONE, 1_101);

        assertThat(NetChangeText.searching(new NetChangeProgress(request, 5))).contains(shown);
        assertThat(NetChangeText.of(report(request, Outcome.STABLE, 5)))
                .hasValueSatisfying(text -> assertThat(text).startsWith(shown));
        assertThat(StepStatusText.ofChange(found, Probe.FORMAT_HEX, step(1_000, 1_101), OptionalLong.empty()))
                .startsWith(shown + ": 0 → 1");
        assertThat(StepStatusText.ofChangeInFull(found, Probe.FORMAT_HEX, step(1_000, 1_101), OptionalLong.empty()))
                .startsWith("«" + whole + "»: 0 → 1");
    }
}
