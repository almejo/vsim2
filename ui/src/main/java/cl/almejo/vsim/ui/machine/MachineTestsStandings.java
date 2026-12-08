package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.machine.ComponentComparison;
import cl.almejo.vsim.core.machine.MachineTestOutcomes;
import cl.almejo.vsim.core.machine.StateMachine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.EventQueue;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * How all of a machine's saved tests did with «Comparar con» counted ({@link MachineTestOutcomes}), for the places
 * that say it without the test table: the machine's Properties and the tabs of the tests that are not chosen. A
 * comparison runs a small simulation, so it goes on a worker thread (never the EDT) and {@code changed} gets the
 * answer on the EDT when it ends; until then {@link #ask} says {@link MachineTestsStanding.Comparing}. A run that
 * fails is answered too ({@link MachineTestsStanding.Failed}), never left comparing. A machine whose tests compare
 * with nothing is answered at once. Only the latest ask counts; asking again for the same thing runs nothing. EDT only.
 */
final class MachineTestsStandings {

    /**
     * What an answer depends on: the machine and, per test, the component it compares with and every definition that
     * one uses ({@link ComponentComparison#dependencies}; empty for a test that compares with nothing), so an edit
     * nested deep in a compared component asks again.
     */
    private record Key(StateMachine machine, List<List<ComponentDefinition>> compared) {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(MachineTestsStandings.class);
    private static final MachineTestsStanding COMPARING = new MachineTestsStanding.Comparing();

    private final Executor worker;
    private final Consumer<Runnable> toEditor;
    private final Function<MachineTestOutcomes.Prepared, List<MachineTestOutcomes.Outcome>> running;
    private final Consumer<MachineTestsStanding> changed;
    /** The latest ask: written on the EDT, read by the worker too, which skips a run asked before it. */
    private volatile Key key;
    private MachineTestsStanding standing = COMPARING;

    /** Runs on the shared worker and answers on the EDT. */
    MachineTestsStandings(Consumer<MachineTestsStanding> changed) {
        this(MachineComparisonRuns.sharedWorker(), EventQueue::invokeLater, changed);
    }

    MachineTestsStandings(Executor worker, Consumer<Runnable> toEditor, Consumer<MachineTestsStanding> changed) {
        this(worker, toEditor, MachineTestOutcomes.Prepared::run, changed);
    }

    /** @param running runs the prepared tests on the worker ({@link MachineTestOutcomes.Prepared#run}) */
    MachineTestsStandings(Executor worker, Consumer<Runnable> toEditor,
                          Function<MachineTestOutcomes.Prepared, List<MachineTestOutcomes.Outcome>> running,
                          Consumer<MachineTestsStanding> changed) {
        this.worker = Objects.requireNonNull(worker, "worker");
        this.toEditor = Objects.requireNonNull(toEditor, "toEditor");
        this.running = Objects.requireNonNull(running, "running");
        this.changed = Objects.requireNonNull(changed, "changed");
    }

    /**
     * How {@code machine}'s tests stand in {@code circuit}: known at once when none compares with anything or the same
     * was asked before and has ended; else comparing, a run starts and {@code changed} gets the answer when it ends.
     */
    MachineTestsStanding ask(ComponentTypeRegistry registry, CircuitDocument circuit, StateMachine machine) {
        List<Optional<ComponentDefinition>> compared = machine.tests().stream()
                .map(test -> test.compareWith().flatMap(circuit::definition)).toList();
        if (compared.stream().allMatch(Optional::isEmpty)) {
            key = null;
            standing = COMPARING;
            return new MachineTestsStanding.Known(MachineTestOutcomes.ofMachine(machine));
        }
        Key asked = new Key(machine, compared.stream().map(definition -> definition
                .map(found -> ComponentComparison.dependencies(circuit, found)).orElse(List.of())).toList());
        if (!asked.equals(key)) {
            key = asked;
            standing = COMPARING;
            MachineTestOutcomes.Prepared prepared = MachineTestOutcomes.prepare(registry, circuit, machine);
            worker.execute(() -> {
                if (asked == key) { // a newer ask (or forget) came before this run started: it is not wanted
                    finish(asked, run(prepared));
                }
            });
        }
        return standing;
    }

    /** Forgets what was asked: the next ask runs again, and an answer on its way is dropped. */
    void forget() {
        key = null;
        standing = COMPARING;
    }

    /**
     * The worker's run, every failure caught here: an exception would end the task silently and leave the places
     * that ask on «comparando…» (or worse, on a verdict) for ever; it is logged and answered as a failed run.
     */
    private MachineTestsStanding run(MachineTestOutcomes.Prepared prepared) {
        try {
            return new MachineTestsStanding.Known(running.apply(prepared));
        } catch (RuntimeException failure) {
            LOGGER.error("Could not run the comparisons of the machine's tests", failure);
            return new MachineTestsStanding.Failed(MachineTestOutcomes.reasonOf(failure));
        }
    }

    private void finish(Key asked, MachineTestsStanding result) {
        toEditor.accept(() -> answered(asked, result));
    }

    private void answered(Key asked, MachineTestsStanding result) {
        if (asked == key) {
            standing = result;
            changed.accept(result);
        }
    }
}
