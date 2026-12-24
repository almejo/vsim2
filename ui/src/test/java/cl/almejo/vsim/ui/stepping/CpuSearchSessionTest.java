package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.InstructionRequest;
import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.simulation.StepReport;
import cl.almejo.vsim.core.simulation.StepResult;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** A search of a CPU part's instruction: the same strip and notices as a wire's, with its own texts. */
class CpuSearchSessionTest {

    private static final InstructionRequest ON = new InstructionRequest("c1", "Núcleo", false);
    private static final InstructionRequest BACK = new InstructionRequest("c1", "Núcleo", true);

    private final FakeSearchEngine engine = new FakeSearchEngine();
    private final ManualFrameTicker ticker = new ManualFrameTicker();
    private final List<String> strips = new ArrayList<>();
    private final List<String> notices = new ArrayList<>();
    private final WireSearchSession session = new WireSearchSession(engine, new WireSearchSession.Strip() {
        @Override
        public void show(String text, Runnable onStop) {
            strips.add(text);
        }

        @Override
        public void hide() {
            strips.add("hidden");
        }
    }, notices::add, ticker, ticker::now);

    @Test
    void theStripSaysWhichCpuItIsRunningFor() {
        session.start(ON);
        engine.goesOn(ON, 12_345);
        ticker.advance(400);

        assertThat(strips).containsOnly(
                "Corriendo hasta que «Núcleo» termine su instrucción… t = 12.345");
    }

    @Test
    void theStripBackwardSaysItIsGoingBack() {
        session.start(BACK);
        engine.goesOn(BACK, 40);
        ticker.advance(400);

        assertThat(strips).containsOnly("Volviendo a la instrucción anterior de «Núcleo»… t = 40");
    }

    private Optional<String> noticeOf(InstructionRequest request, Outcome outcome) {
        notices.clear();
        session.start(request);
        if (outcome == Outcome.STOPPED) {
            session.stopByUser();
        }
        engine.ends(request, outcome, 1_234);
        ticker.advance(100);
        return notices.stream().findFirst();
    }

    @Test
    void theNoticesOfTheWaysItEnds() {
        assertThat(noticeOf(ON, Outcome.STOPPED)).contains(
                "Detuviste la búsqueda en t = 1.234. «Núcleo» no había terminado su instrucción.");
        assertThat(noticeOf(BACK, Outcome.STOPPED)).contains(
                "Detuviste la búsqueda de «Núcleo». La simulación no se movió.");
        assertThat(noticeOf(ON, Outcome.LIMIT)).contains("«Núcleo» no terminó su instrucción en un millón de "
                + "instantes con eventos. La simulación quedó en t = 1.234; repítelo para seguir.");
        assertThat(noticeOf(ON, Outcome.STABLE)).contains(
                "Ya no queda nada por ocurrir: «Núcleo» no terminó su instrucción.");
        assertThat(noticeOf(BACK, Outcome.NOTHING_EARLIER)).contains("No hay ninguna instrucción anterior de "
                + "«Núcleo» en la historia guardada (desde t = 1.234). La simulación no se movió.");
        assertThat(noticeOf(ON, Outcome.CPU_STOPPED)).isEmpty();
        assertThat(noticeOf(ON, Outcome.PAUSED)).isEmpty();
        assertThat(noticeOf(ON, Outcome.FOUND)).isEmpty();
    }

    @Test
    void theStepTextDoesNotTellAnInstructionSearchAsAWiresChange() {
        FoundChangeTracker tracker = new FoundChangeTracker();
        NetChangeReport report = new NetChangeReport(1, ON, Outcome.FOUND, Value.HIGH_IMPEDANCE,
                Value.HIGH_IMPEDANCE, 7);
        StepReport step = new StepReport(1, new StepResult(2, 7, Set.of(), OptionalLong.empty(), Optional.empty()));

        assertThat(tracker.observe(Optional.of(report), Optional.of(step), false)).isEmpty();
    }
}
