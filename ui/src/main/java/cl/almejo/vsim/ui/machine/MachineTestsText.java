package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.MachineTestOutcomes;
import cl.almejo.vsim.core.machine.MachineTestRun;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What a machine says about its saved tests in Propiedades (the value after «Pruebas»), in words: «ninguna»,
 * «1 prueba: pasa ✓», «1 prueba: falla ✗», «3 pruebas: 2 pasan ✓, 1 falla ✗». A test with nothing expected says
 * «sin valores esperados». The same for the piece in the circuit and for the machine's own tab.
 */
final class MachineTestsText {

    private MachineTestsText() {
    }

    /** The saved tests of {@code machine} and how they did on the machine alone, in a short line. */
    static String of(StateMachine machine) {
        return of(machine, Optional.empty());
    }

    /**
     * As above, with how the tests stand once «Comparar con» is counted ({@link MachineTestsStandings#ask}): «3
     * pruebas: comparando…» while the comparisons run (no verdict that could turn out wrong), and the machine's own
     * verdicts with «· no se pudo comparar (why)» after a comparison that could not run.
     */
    static String of(StateMachine machine, MachineTestsStanding standing) {
        if (machine.tests().isEmpty()) {
            return Messages.text("machine.tests.none");
        }
        return switch (standing) {
            case MachineTestsStanding.Comparing comparing -> counted(machine.tests().size(),
                    Messages.text("machine.tests.comparing"));
            case MachineTestsStanding.Known known -> of(machine, known.known())
                    + MachineTestOutcomes.comparisonFailure(known.outcomes()).map(reason -> failed()).orElse("");
            case MachineTestsStanding.Failed ignored -> of(machine, Optional.empty()) + failed();
        };
    }

    /** The reason (an internal, English message) goes to the log where it happened, never to the user. */
    private static String failed() {
        return Messages.text("machine.tests.compareFailed");
    }

    private static String counted(int tests, String parts) {
        return Messages.format(tests == 1 ? "machine.tests.counted.one" : "machine.tests.counted.many", tests, parts);
    }

    private static String of(StateMachine machine, Optional<List<MachineTestOutcomes.Outcome>> outcomes) {
        if (machine.tests().isEmpty()) {
            return Messages.text("machine.tests.none");
        }
        MachineTestRun.TestSummary summary = outcomes.map(MachineTestOutcomes::summary)
                .orElseGet(() -> MachineTestRun.summary(machine));
        boolean alone = summary.tests() == 1;
        List<String> parts = new ArrayList<>();
        if (summary.passing() > 0) {
            parts.add(alone ? Messages.text("machine.tests.pass.alone")
                    : Messages.format(summary.passing() == 1 ? "machine.tests.pass.one" : "machine.tests.pass.many",
                    summary.passing()));
        }
        if (summary.failing() > 0) {
            parts.add(alone ? Messages.text("machine.tests.fail.alone")
                    : Messages.format(summary.failing() == 1 ? "machine.tests.fail.one" : "machine.tests.fail.many",
                    summary.failing()));
        }
        if (summary.nothingExpected() > 0) {
            parts.add(alone ? Messages.text("machine.tests.nothing.alone")
                    : Messages.format("machine.tests.nothing.counted", summary.nothingExpected()));
        }
        return counted(summary.tests(), String.join(", ", parts));
    }
}
