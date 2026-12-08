package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.machine.ComponentComparison;
import cl.almejo.vsim.core.machine.MachineTestOutcomes;
import cl.almejo.vsim.core.machine.StateMachine;

import java.awt.EventQueue;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * How all of a machine's saved tests did with «Comparar con» counted ({@link MachineTestOutcomes}), for the places that
 * say it without the test table: the machine's Properties and the tabs of the tests that are not chosen. A comparison
 * runs a small simulation, so it goes on a worker thread (never the EDT) and {@code changed} gets the answer on the EDT when it
 * ends; until then {@link #ask} has nothing, and the caller shows the machine's own verdicts. A machine whose tests
 * compare with nothing is answered at once. Only the latest ask counts; asking again for the same thing runs
 * nothing. EDT only.
 */
final class MachineTestsStandings {

    /**
     * What an answer depends on: the machine and, per test, the component it compares with and every definition that
     * one uses ({@link ComponentComparison#dependencies}; empty for a test that compares with nothing), so an edit
     * nested deep in a compared component asks again.
     */
    private record Key(StateMachine machine, List<List<ComponentDefinition>> compared) {
    }

    private final Executor worker;
    private final Consumer<Runnable> toEditor;
    private final Consumer<List<MachineTestOutcomes.Outcome>> changed;
    /** The latest ask: written on the EDT, read by the worker too, which skips a run asked before it. */
    private volatile Key key;
    private Optional<List<MachineTestOutcomes.Outcome>> outcomes = Optional.empty();

    /** Runs on the shared worker and answers on the EDT. */
    MachineTestsStandings(Consumer<List<MachineTestOutcomes.Outcome>> changed) {
        this(MachineComparisonRuns.sharedWorker(), EventQueue::invokeLater, changed);
    }

    MachineTestsStandings(Executor worker, Consumer<Runnable> toEditor,
                          Consumer<List<MachineTestOutcomes.Outcome>> changed) {
        this.worker = Objects.requireNonNull(worker, "worker");
        this.toEditor = Objects.requireNonNull(toEditor, "toEditor");
        this.changed = Objects.requireNonNull(changed, "changed");
    }

    /**
     * What {@code machine}'s tests did in {@code circuit}: at once when none compares with anything or the same was
     * asked before and has ended; else empty, a run starts and {@code changed} gets them when it ends.
     */
    Optional<List<MachineTestOutcomes.Outcome>> ask(ComponentTypeRegistry registry, CircuitDocument circuit,
                                                    StateMachine machine) {
        List<Optional<ComponentDefinition>> compared = machine.tests().stream()
                .map(test -> test.compareWith().flatMap(circuit::definition)).toList();
        if (compared.stream().allMatch(Optional::isEmpty)) {
            key = null;
            outcomes = Optional.empty();
            return Optional.of(MachineTestOutcomes.ofMachine(machine));
        }
        Key asked = new Key(machine, compared.stream().map(definition -> definition
                .map(found -> ComponentComparison.dependencies(circuit, found)).orElse(List.of())).toList());
        if (!asked.equals(key)) {
            key = asked;
            outcomes = Optional.empty();
            MachineTestOutcomes.Prepared prepared = MachineTestOutcomes.prepare(registry, circuit, machine);
            worker.execute(() -> {
                if (asked == key) { // a newer ask (or forget) came before this run started: it is not wanted
                    finish(asked, prepared.run());
                }
            });
        }
        return outcomes;
    }

    /** Forgets what was asked: the next ask runs again, and an answer on its way is dropped. */
    void forget() {
        key = null;
        outcomes = Optional.empty();
    }

    private void finish(Key asked, List<MachineTestOutcomes.Outcome> result) {
        toEditor.accept(() -> answered(asked, result));
    }

    private void answered(Key asked, List<MachineTestOutcomes.Outcome> result) {
        if (asked == key) {
            outcomes = Optional.of(result);
            changed.accept(result);
        }
    }
}
