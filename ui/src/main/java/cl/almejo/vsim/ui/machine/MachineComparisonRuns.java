package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.machine.ComparisonSnapshot;
import cl.almejo.vsim.core.machine.ComponentComparison;
import cl.almejo.vsim.core.machine.MachinePin;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTestOutcomes;
import cl.almejo.vsim.core.machine.StateMachine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.EventQueue;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * The small runs of «Comparar con» ({@link ComponentComparison}) for one test mode: asked on the EDT with the pieces
 * a run reads, run on a worker thread (a student's circuit may be slow, and the engine is never touched from the EDT),
 * and answered on the EDT through {@code changed}. Only the latest ask counts; asking again for the same thing (same
 * component, pins, edge and test) runs nothing. EDT only.
 */
final class MachineComparisonRuns {

    private static final Logger LOGGER = LoggerFactory.getLogger(MachineComparisonRuns.class);

    /** One worker for every test mode: runs are short and only the latest of each matters. */
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "machine-comparison");
        thread.setDaemon(true);
        return thread;
    });

    /**
     * What a run depends on: the component with every definition it uses ({@link ComponentComparison#dependencies}),
     * the machine's pins and edge, and the test's columns.
     */
    private record Key(List<ComponentDefinition> compared, List<MachinePin> inputs, List<MachinePin> outputs,
                       boolean inputsAsBus, boolean outputsAsBus, String edge, MachineTest test) {
    }

    private final Executor worker;
    private final Consumer<Runnable> toEditor;
    private final Runnable changed;
    /** The latest ask: written on the EDT, read by the worker too, which skips a run asked before it. */
    private volatile Key key;
    private Optional<ComponentComparison.Reading> reading = Optional.empty();
    private Optional<String> failure = Optional.empty();

    /** What a run gave: the component's reading, or why it could not compare. */
    private record Answer(Optional<ComponentComparison.Reading> reading, Optional<String> failure) {
    }

    /** Runs on the shared worker and answers on the EDT. */
    MachineComparisonRuns(Runnable changed) {
        this(WORKER, EventQueue::invokeLater, changed);
    }

    MachineComparisonRuns(Executor worker, Consumer<Runnable> toEditor, Runnable changed) {
        this.worker = Objects.requireNonNull(worker, "worker");
        this.toEditor = Objects.requireNonNull(toEditor, "toEditor");
        this.changed = Objects.requireNonNull(changed, "changed");
    }

    /**
     * Asks for what {@code compared} gives on {@code test} beside {@code machine}: a run starts now unless the same was
     * asked last, and {@code changed} runs when it ends; {@link #reading()} has it then.
     */
    void ask(ComponentTypeRegistry registry, CircuitDocument circuit, StateMachine machine,
             ComponentDefinition compared, MachineTest test) {
        Key asked = new Key(ComponentComparison.dependencies(circuit, compared), machine.inputs(), machine.outputs(),
                machine.inputsAsBus(), machine.outputsAsBus(), machine.edge(), test);
        if (asked.equals(key)) {
            return;
        }
        key = asked;
        reading = Optional.empty();
        failure = Optional.empty();
        ComparisonSnapshot snapshot = ComparisonSnapshot.of(registry, circuit);
        worker.execute(() -> {
            if (asked == key) { // a newer ask (or forget) came before this run started: it is not wanted
                finish(asked, run(snapshot.registry(), snapshot.document(), machine, compared, test));
            }
        });
    }

    /** The worker every run of «Comparar con» goes on, so only one small simulation runs at a time. */
    static Executor sharedWorker() {
        return WORKER;
    }

    /** What the last {@link #ask} gave, once its run finished; empty until then. Starts nothing. */
    Optional<ComponentComparison.Reading> reading() {
        return reading;
    }

    /** Why the last {@link #ask}'s run could not compare, once it ended so; empty otherwise. Starts nothing. */
    Optional<String> failure() {
        return failure;
    }

    /** Forgets what was asked: the next ask runs again, and an answer on its way is dropped. */
    void forget() {
        key = null;
        reading = Optional.empty();
        failure = Optional.empty();
    }

    /**
     * The worker's run, every failure caught here (a part nobody knows, a broken nested definition, a bug): logged and
     * answered with why, never left running for ever.
     */
    private static Answer run(ComponentTypeRegistry registry, CircuitDocument snapshot, StateMachine machine,
                              ComponentDefinition compared, MachineTest test) {
        try {
            return new Answer(ComponentComparison.prepare(registry, snapshot, machine, compared)
                    .map(comparison -> comparison.run(test)), Optional.empty());
        } catch (RuntimeException exception) {
            LOGGER.warn("Could not compare the test with {}", compared.id(), exception);
            return new Answer(Optional.empty(), Optional.of(MachineTestOutcomes.reasonOf(exception)));
        }
    }

    private void finish(Key asked, Answer result) {
        toEditor.accept(() -> answered(asked, result));
    }

    private void answered(Key asked, Answer result) {
        if (asked == key) {
            reading = result.reading();
            failure = result.failure();
            changed.run();
        }
    }
}
