package cl.almejo.vsim.ui.problems;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.simulation.RiscvCoreProblem;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The Problemas list's plain sentences for a «CPU RISC-V», in both languages. */
class RiscvProblemTextTest {

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static CircuitDocument documentWithAProcessor() {
        CircuitDocument document = new CircuitDocument();
        document.add(new Component(document.newComponentId(), StandardComponentTypes.RISCV_CORE, GridPoint.ORIGIN,
                Rotation.R0, Map.of(), "cpu"));
        return document;
    }

    private static String describe(RiscvCoreProblem.Cause cause, int trap) {
        CircuitDocument document = documentWithAProcessor();
        String id = document.components().iterator().next().id().value();
        RiscvCoreProblem problem = cause.stopsTheCore()
                ? RiscvCoreProblem.stopped(id, cause, 0x20, 0x2004, trap) : RiscvCoreProblem.ofInput(id, cause);
        return ProblemText.describe(problem, document, StandardComponentTypes.registry());
    }

    @Test
    void aTrapWithoutHandlerSaysWhichWhereAndWhatToDo() {
        assertThat(describe(RiscvCoreProblem.Cause.TRAP_WITHOUT_HANDLER, 11))
                .contains("«ecall»", "00000020", "mtvec", "RST = 1");
        assertThat(describe(RiscvCoreProblem.Cause.TRAP_WITHOUT_HANDLER, 0x8000_0007)).contains("«temporizador»");
    }

    @Test
    void anUnansweredReadSaysWhatWasReadAndItsAddress() {
        assertThat(describe(RiscvCoreProblem.Cause.UNANSWERED_FETCH, 1)).contains("una instrucción", "00002004");
        assertThat(describe(RiscvCoreProblem.Cause.UNANSWERED_LOAD, 5)).contains("una carga", "00002004");
        assertThat(describe(RiscvCoreProblem.Cause.UNANSWERED_ATOMIC, 7)).contains("una operación atómica");
    }

    @Test
    void everyCauseHasASentenceInBothLanguages() {
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            for (RiscvCoreProblem.Cause cause : RiscvCoreProblem.Cause.values()) {
                assertThat(describe(cause, 5)).doesNotContain("riscvCore.", "{");
            }
        }
    }

    @Test
    void theErrorsComeBeforeTheWarnings() {
        RiscvCoreProblem warning = RiscvCoreProblem.ofInput("c1", RiscvCoreProblem.Cause.UNDEFINED_TIMER);
        RiscvCoreProblem error = RiscvCoreProblem.stopped("c1", RiscvCoreProblem.Cause.UNANSWERED_LOAD, 0, 0, 5);

        assertThat(ProblemText.ordered(List.of(warning, error))).containsExactly(error, warning);
    }
}
