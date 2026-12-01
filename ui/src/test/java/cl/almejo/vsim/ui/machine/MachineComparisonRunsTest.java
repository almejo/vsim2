package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.machine.MachineDefinitions;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTests;
import cl.almejo.vsim.core.machine.StateMachine;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** The runs of «Comparar con»: asked on the EDT, run apart, answered on the EDT, only the latest ask counting. */
class MachineComparisonRunsTest {

    private final Deque<Runnable> worker = new ArrayDeque<>();
    private final Deque<Runnable> editor = new ArrayDeque<>();
    private int answers;
    private final MachineComparisonRuns runs = new MachineComparisonRuns(worker::add, editor::add, () -> answers++);
    private final CircuitDocument circuit = new CircuitDocument();
    private final StateMachine machine = MachineFixtures.detector();
    private final ComponentDefinition copy = MachineDefinitions.edited(MachineDefinitions.create("copia", "Copia"),
            machine);
    private final MachineTest test = MachineTests.withInput(MachineTest.empty("p1", "Prueba 1", 3), 0, "x", true);

    private Optional<cl.almejo.vsim.core.machine.ComponentComparison.Reading> ask(MachineTest asked) {
        circuit.putDefinition(copy);
        runs.ask(StandardComponentTypes.registry(), circuit, machine, copy, asked);
        return runs.reading();
    }

    @Test
    void readingIsOnlyAQuestionItNeverStartsARun() {
        assertThat(runs.reading()).isEmpty();
        assertThat(worker).isEmpty();

        ask(test);
        runEverything();
        runs.reading();

        assertThat(worker).isEmpty();
        assertThat(runs.reading()).isPresent();
    }

    private void runEverything() {
        while (!worker.isEmpty() || !editor.isEmpty()) {
            Runnable next = worker.isEmpty() ? editor.poll() : worker.poll();
            next.run();
        }
    }

    @Test
    void theAnswerComesLaterAndIsToldOnTheEditor() {
        assertThat(ask(test)).isEmpty();
        assertThat(worker).hasSize(1);
        assertThat(answers).isZero();

        runEverything();

        assertThat(answers).isEqualTo(1);
        assertThat(ask(test)).hasValueSatisfying(reading -> assertThat(reading.columns()).isEqualTo(3));
        assertThat(worker).as("the same ask runs nothing again").isEmpty();
    }

    @Test
    void anotherTestRunsAgainAndAnOldAnswerIsDropped() {
        ask(test);
        MachineTest other = MachineTests.withInput(test, 1, "x", true);
        ask(other);

        runEverything();

        assertThat(answers).as("only the latest ask answers").isEqualTo(1);
        assertThat(ask(other)).hasValueSatisfying(reading -> assertThat(reading.columns()).isEqualTo(3));
    }

    @Test
    void forgettingDropsAnAnswerOnItsWayAndRunsAgainOnTheNextAsk() {
        ask(test);
        runs.forget();
        runEverything();

        assertThat(answers).isZero();
        assertThat(ask(test)).isEmpty();
        assertThat(worker).hasSize(1);
    }

    @Test
    void theWorkerResolvesTheComponentFromItsOwnCopyNeverThroughTheLiveRegistrysResolvers() {
        AtomicInteger liveLookups = new AtomicInteger();
        ComponentTypeRegistry live = StandardComponentTypes.registry();
        live.addResolver(typeId -> {
            liveLookups.incrementAndGet();
            return Optional.empty();
        });
        circuit.putDefinition(copy);
        runs.ask(live, circuit, machine, copy, test);

        runEverything();

        assertThat(liveLookups).as("the document's resolver is EDT-only").hasValue(0);
        assertThat(runs.reading()).isPresent();
    }
}
