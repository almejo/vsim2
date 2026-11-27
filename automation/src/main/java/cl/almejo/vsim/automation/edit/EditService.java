package cl.almejo.vsim.automation.edit;

import cl.almejo.vsim.automation.AutomationError;
import cl.almejo.vsim.automation.AutomationException;
import cl.almejo.vsim.automation.AutomationListener;
import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.DocumentVersion;
import cl.almejo.vsim.automation.EditHost;
import cl.almejo.vsim.automation.PlaceRef;
import cl.almejo.vsim.automation.StageUndoOutcome;
import cl.almejo.vsim.automation.TaskInfo;
import cl.almejo.vsim.automation.TaskStopReason;
import cl.almejo.vsim.automation.UndoOutcome;
import cl.almejo.vsim.automation.machine.MachineReader;
import cl.almejo.vsim.core.command.Command;
import cl.almejo.vsim.core.command.CompositeCommand;
import cl.almejo.vsim.core.command.History;
import cl.almejo.vsim.core.command.ReplaceContentCommand;
import cl.almejo.vsim.core.command.SetGuidesCommand;
import cl.almejo.vsim.core.command.SetInstanceMemoryContentsCommand;
import cl.almejo.vsim.core.command.SetSwitchValueCommand;
import cl.almejo.vsim.core.command.WrapsCommand;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Guide;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.PieceMemories;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.simulation.InstancePath;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The AI's edits and tasks (spec §3, §4.1, §8; plan IA.1 Task 3). An edit call is carried out on a copy of the circuit
 * and written as one undo step, all on the editor thread in one go: the version check, the copy, the plan and the
 * write happen with nothing in between, so the user's edits can never slip under it (A§6.1). A failed call changes
 * nothing; a retried one returns its first receipt. Tasks group the edits: «Detener» stops one (what it applied stays,
 * its next edits are refused) and «Deshacer lo que hizo la IA» undoes its steps while they are on top of the history.
 * Listeners hear tasks begin, end and stop through {@code events}, never on the caller's own call stack.
 */
public final class EditService {

    /** Tasks kept after they end, so a late «Deshacer lo que hizo la IA» still finds its task. */
    static final int MAXIMUM_FINISHED_TASKS = 100;

    private static final int MAXIMUM_OPERATION_ID_LENGTH = 200;
    private static final String ALIAS_PREFIX = EditPlanner.ALIAS_PREFIX;

    /** The stage of a step VSim writes that belongs to no stage. */
    public static final int NO_STAGE = AiEditCommand.NO_STAGE;

    /** The undo step of «Dejar solo el resultado». */
    public static final String KEEP_ONLY_RESULT_DESCRIPTION = "command.aiKeepResult";

    /** The undo step of a stage's frame and of its lock: «Deshacer marco de etapa» (IA.3). */
    public static final String STAGE_FRAME_DESCRIPTION = "command.aiStageFrame";

    private final EditHost host;
    private final List<AutomationListener> listeners;
    private final EditorWait editorWait;
    private final Executor events;
    private final Map<DocumentId, OperationLog> logs = new ConcurrentHashMap<>();
    private final Map<String, AiTask> tasks = new LinkedHashMap<>();
    /** How many times each circuit was closed, to see that a close raced a begin; guarded by {@link #tasks}. */
    private final Map<DocumentId, Integer> closeCounts = new HashMap<>();
    /** The tasks a close ended, to answer calls that still name them; guarded by {@link #tasks}. */
    private final Map<String, DocumentId> closedTasks = new HashMap<>();
    private final AtomicLong lastTaskNumber = new AtomicLong();
    /**
     * Per circuit, the last step VSim wrote by itself for the storyboard (a stage's frame, IA.2): an edit prepared
     * against the version just before it is still current right after it, so the frame never makes the AI's next
     * step stale. Any other change of the circuit makes it stale as always.
     */
    private final Map<DocumentId, VersionStep> transparentSteps = new ConcurrentHashMap<>();

    /** The version before and after a step VSim wrote by itself. */
    private record VersionStep(DocumentVersion before, DocumentVersion after) {
    }

    /**
     * @param listeners the live list of listeners (the API's own)
     * @param events    where listeners are called, in order
     */
    public EditService(EditHost host, List<AutomationListener> listeners, Duration editorTimeout, Executor events) {
        this.host = Objects.requireNonNull(host, "host");
        this.listeners = Objects.requireNonNull(listeners, "listeners");
        this.editorWait = new EditorWait(Objects.requireNonNull(editorTimeout, "editorTimeout"));
        this.events = Objects.requireNonNull(events, "events");
    }

    /**
     * Carries out one edit call. Throws {@link AutomationException}: {@code STALE_DOCUMENT} (with
     * {@code currentVersion}) when the circuit changed since {@code request.expected()}, {@code OPERATION_CONFLICT}
     * for a reused operation id, {@code NOT_ALLOWED} when its task was stopped, and the operation's own error otherwise
     * — always with the circuit as it was.
     */
    public EditReceipt edit(EditRequest request) {
        Optional<AiTask> task = checkRequest(request);
        return editorWait.await(host.onCircuit(request.document(), circuit -> edit(circuit, request, task)));
    }

    /**
     * The checks of {@link #edit(EditRequest)} done before reaching the editor thread: the operation id, and the task
     * the step names (it exists and works on the request's circuit). Returns that task.
     */
    public Optional<AiTask> checkRequest(EditRequest request) {
        Objects.requireNonNull(request, "request");
        requireOperationId(request.operationId());
        Optional<AiTask> task = request.step().map(step -> requireTask(step.taskId()));
        task.ifPresent(found -> requireSameDocument(found, request.document()));
        requirePieceMemoryWritesAlone(request);
        return task;
    }

    /** Editor thread: everything from the version check to the write, with nothing in between. */
    private EditReceipt edit(EditableCircuit circuit, EditRequest request, Optional<AiTask> task) {
        Optional<EditReceipt> earlier = replay(request);
        if (earlier.isPresent()) {
            return earlier.get();
        }
        PreparedEdit prepared = prepare(circuit, request, task);
        if (request.validateOnly()) {
            return prepared.proposal();
        }
        return commit(circuit, prepared);
    }

    // --- the steps of an edit, for the presenting layer (IA.2): all on the editor thread ---

    /**
     * Runs {@code work} on the editor thread with circuit {@code document} and waits for it here, off that thread, at
     * most the editor timeout; what {@code work} threw reaches the caller as it is.
     */
    public <T> T onCircuit(DocumentId document, Function<EditableCircuit, T> work) {
        return editorWait.await(host.onCircuit(document, work));
    }

    /**
     * Editor thread: the whole edit call of {@link #edit(EditRequest)} (its checks done there already: operation id,
     * task, document): replay, version check, plan and write.
     */
    public EditReceipt editOn(EditableCircuit circuit, EditRequest request) {
        return edit(circuit, request, request.step().map(step -> requireTask(step.taskId())));
    }

    /**
     * Editor thread: the receipt of an earlier call with the same operation id and arguments (a retry); empty for a
     * new id, {@code OPERATION_CONFLICT} for the same id with other arguments. Validate-only calls are never replayed.
     */
    public Optional<EditReceipt> replay(EditRequest request) {
        if (request.validateOnly()) {
            return Optional.empty();
        }
        return logOf(request.document()).replay(request);
    }

    /**
     * Editor thread: checks the task runs and the version, and plans the call on a copy; nothing is written. Throws as
     * {@link #edit(EditRequest)} does.
     */
    public PreparedEdit prepare(EditableCircuit circuit, EditRequest request) {
        return prepare(circuit, request, request.step().map(step -> requireTask(step.taskId())));
    }

    private PreparedEdit prepare(EditableCircuit circuit, EditRequest request, Optional<AiTask> task) {
        task.ifPresent(EditService::requireRunning);
        requireVersion(request.document(), circuit, request.expected());
        EditPlanner.PlannedEdit planned;
        ReplaceContentCommand content;
        Optional<Command> pieceWrite = Optional.empty();
        try {
            requirePieceMemoryWritesAlone(request);
            if (isPieceMemoryWrite(request)) {
                CircuitDocument root = circuit.circuit().orElseThrow(() -> new AutomationException(
                        AutomationError.NOT_ALLOWED, "This editor cannot write the words of one piece"));
                String context = request.document().place().flatMap(PlaceRef::context).orElseThrow();
                planned = EditPlanner.plan(circuit.document(), circuit.registry(), circuit.library(),
                        circuit.textMeasure(), circuit.probeNaming(), request.operations(), memoryId ->
                                PieceMemories.effective(root, InstancePath.child(context, memoryId)));
                // the candidate's body is only where the words were computed: nothing of it is written
                content = ReplaceContentCommand.between(circuit.document(), circuit.document().copy(),
                        AiEditCommand.DESCRIPTION);
                pieceWrite = Optional.of(pieceWriteOf(request, planned));
            } else {
                planned = EditPlanner.plan(circuit.document(), circuit.registry(), circuit.library(),
                        circuit.textMeasure(), circuit.probeNaming(), request.operations());
                content = ReplaceContentCommand.between(circuit.document(), planned.candidate(),
                        AiEditCommand.DESCRIPTION);
            }
        } catch (AutomationException | IllegalArgumentException refusal) {
            throw refusal;
        } catch (RuntimeException unexpected) {
            // Planning works on a copy: whatever went wrong, the circuit was not touched (review M13).
            throw new AutomationException(AutomationError.NOT_ALLOWED, "VSim could not carry out this edit ("
                    + unexpected.getClass().getSimpleName() + "). Nothing was changed; read the circuit and try "
                    + "another way");
        }
        requireNoMachineUnderTest(circuit, planned);
        PreparedEdit prepared = new PreparedEdit(request, task, circuit.version(), planned, content,
                withMachinePieces(changesOf(content), planned, circuit.document()), circuit.document(), circuit.registry(), pieceWrite);
        if (pieceWrite.isEmpty() && !prepared.changesNothing()) {
            // what commit would execute: a place that never takes it refuses now, so validate-only says so too
            circuit.requireAccepts(content);
        }
        return prepared;
    }

    /**
     * Editor thread: writes {@code prepared} exactly as it was planned, as one undo step of its task. Refused, writing
     * nothing, when its task no longer runs or the circuit moved from the version it was planned against
     * ({@code STALE_DOCUMENT}).
     */
    public EditReceipt commit(EditableCircuit circuit, PreparedEdit prepared) {
        prepared.task().ifPresent(EditService::requireRunning);
        requireVersion(prepared.request().document(), circuit, prepared.version());
        // a proposed step waits for «Siguiente»: the user may have begun testing the machine meanwhile
        requireNoMachineUnderTest(circuit, prepared.planned());
        EditRequest request = prepared.request();
        OperationLog log = logOf(request.document());
        if (prepared.changesNothing()) {
            EditReceipt receipt = receipt(true, circuit.version(), prepared.planned(), prepared.changes(),
                    List.of("nothing changed: no undo step was added"));
            log.record(request, receipt);
            return receipt;
        }
        int stageIndex = prepared.task().map(found -> stageOf(found, request)).orElse(AiEditCommand.NO_STAGE);
        Command written = prepared.pieceWrite()
                .orElseGet(() -> prepared.content().rebasedOnSwitchValuesOf(circuit.document()));
        AiEditCommand command = new AiEditCommand(written,
                prepared.task().map(found -> found.info().taskId()), stageIndex, AiEditCommand.DESCRIPTION);
        if (prepared.pieceWrite().isPresent()) {
            circuit.executeOnCircuit(command);
        } else {
            circuit.execute(command);
        }
        EditReceipt receipt = receipt(true, circuit.version(), prepared.planned(), prepared.changes(), List.of());
        log.record(request, receipt);
        prepared.task().ifPresent(found -> {
            found.recordEdit(command, prepared.changes(), prepared.planned().layoutGuides());
            found.recordHowItWasMade(howItWasMade(request, prepared.planned().aliases()), stageIndex);
        });
        return receipt;
    }

    /** The stage of its task a step belongs to: the one it names, else the one the AI said it works on. */
    private static int stageOf(AiTask task, EditRequest request) {
        return request.step()
                .map(step -> TaskStage.indexIn(task.stages(), step.stage(), task.currentStage()))
                .orElse(task.currentStage());
    }

    /** The parts a {@code CreateComponent} without replacing kept as «cómo se hizo» (spec §6), by their real ids. */
    private static List<String> howItWasMade(EditRequest request, Map<String, String> aliases) {
        List<String> kept = new ArrayList<>();
        for (EditOperation operation : request.operations()) {
            if (operation instanceof EditOperation.CreateComponent created && !created.replaceSelection()) {
                for (String target : created.targets()) {
                    kept.add(target.startsWith(ALIAS_PREFIX)
                            ? aliases.getOrDefault(target.substring(ALIAS_PREFIX.length()), target) : target);
                }
            }
        }
        return kept;
    }

    // --- steps VSim writes for a task by itself (the storyboard, IA.2) ---

    /**
     * Editor thread: writes {@code candidate} (a changed copy of the circuit) as one undo step of {@code task}, in
     * stage {@code stageIndex} ({@link #NO_STAGE} for none), described by the i18n key {@code description}; the
     * elements it adds count as the stage's. It is written even when the task no longer runs («Dejar solo el
     * resultado» comes at its end). {@code transparent}: an edit prepared against the version just before it stays
     * current (a stage's frame never makes the AI's next step stale). Returns what it changed; nothing when the copy
     * is the same as the circuit (no undo step).
     */
    public EditReceipt.ElementChanges writeTaskStep(EditableCircuit circuit, AiTask task, int stageIndex,
                                                    CircuitDocument candidate, String description,
                                                    boolean transparent) {
        ReplaceContentCommand content = ReplaceContentCommand.between(circuit.document(), candidate, description);
        if (content.changesNothing()) {
            return EditReceipt.ElementChanges.NONE;
        }
        EditReceipt.ElementChanges changes = changesOf(content);
        DocumentVersion before = circuit.version();
        AiEditCommand command = new AiEditCommand(content, Optional.of(task.info().taskId()), stageIndex,
                description);
        circuit.execute(command);
        task.recordEdit(command, changes, List.of());
        if (transparent) {
            DocumentVersion after = circuit.version();
            // Several frames in a row (stages that got theirs together) are still one step for the AI.
            transparentSteps.compute(task.info().document(), (document, earlier) ->
                    earlier != null && earlier.after().equals(before) ? new VersionStep(earlier.before(), after)
                            : new VersionStep(before, after));
        }
        return changes;
    }

    /** The editor: {@code document}'s last window closed; what is remembered about it goes. */
    public void documentClosed(DocumentId document) {
        logs.remove(document);
        transparentSteps.remove(document);
        List<AiTask> ended = new ArrayList<>();
        synchronized (tasks) {
            closeCounts.merge(document, 1, Integer::sum);
            tasks.values().removeIf(task -> endsWithDocument(task, document, ended));
        }
        // the circuit is gone: nothing to clean up (no layout guides to take away), the task simply ends
        for (AiTask task : ended) {
            if (task.end()) {
                announce(listener -> listener.taskEnded(task.info(), task.changedElementIds()));
            }
        }
    }

    /** Whether {@code task} is of the closed {@code document}; if so it is listed in {@code ended} and remembered. */
    private boolean endsWithDocument(AiTask task, DocumentId document, List<AiTask> ended) {
        boolean ofDocument = task.info().document().equals(document);
        if (ofDocument) {
            ended.add(task);
            closedTasks.put(task.info().taskId(), document);
        }
        return ofDocument;
    }

    /** How many documents the service still remembers something about (tests). */
    int trackedDocuments() {
        Set<DocumentId> tracked = new HashSet<>(logs.keySet());
        tracked.addAll(transparentSteps.keySet());
        return tracked.size();
    }

    private OperationLog logOf(DocumentId document) {
        return logs.computeIfAbsent(document, newDocument -> new OperationLog());
    }

    static EditReceipt receipt(boolean applied, DocumentVersion version, EditPlanner.PlannedEdit planned,
                                       EditReceipt.ElementChanges changes, List<String> extraWarnings) {
        List<String> warnings = new ArrayList<>(planned.warnings());
        warnings.addAll(extraWarnings);
        return new EditReceipt(applied, version, planned.aliases(), planned.connections(), planned.components(),
                changes, warnings, AiEditCommand.DESCRIPTION);
    }

    private static EditReceipt.ElementChanges changesOf(ReplaceContentCommand content) {
        return new EditReceipt.ElementChanges(values(content.addedIds()), values(content.changedIds()),
                values(content.removedIds()));
    }

    /**
     * Refuses an edit of a state machine the user is testing («Modo prueba»): the AI never changes the machine under
     * the user's draft, nor converts what the user is changing (spec 2026-11-14 §2.5).
     */
    private static void requireNoMachineUnderTest(EditableCircuit circuit, EditPlanner.PlannedEdit planned) {
        Set<String> underTest = circuit.machinesUnderTest();
        for (String machine : planned.machines()) {
            if (underTest.contains(machine)) {
                String name = circuit.document().definition(machine).map(ComponentDefinition::name).orElse(machine);
                throw new AutomationException(AutomationError.NOT_ALLOWED, "The user is testing the state machine "
                        + name + " («Modo prueba»): the AI changes or converts it only once they leave the test. "
                        + "Nothing was changed; ask the user to leave it", Map.of("machine", machine));
            }
        }
    }

    /**
     * {@code changes} with the pieces of the machines the edit changed counted as changed: a change of a machine's
     * diagram is seen on its pieces (they glow, and «Presentar» points there).
     */
    private static EditReceipt.ElementChanges withMachinePieces(EditReceipt.ElementChanges changes,
                                                                EditPlanner.PlannedEdit planned,
                                                                CircuitDocument live) {
        Set<String> pieces = new LinkedHashSet<>();
        planned.machines().stream()
                .filter(machine -> !live.definition(machine).equals(planned.candidate().definition(machine)))
                .forEach(machine -> pieces.addAll(MachineReader.partsOf(planned.candidate(), machine)));
        pieces.removeAll(changes.added());
        pieces.removeAll(changes.changed());
        if (pieces.isEmpty()) {
            return changes;
        }
        List<String> changed = new ArrayList<>(changes.changed());
        changed.addAll(pieces);
        return new EditReceipt.ElementChanges(changes.added(), changed, changes.removed());
    }

    private static List<String> values(Set<ElementId> ids) {
        return ids.stream().map(ElementId::value).toList();
    }

    private void requireVersion(DocumentId document, EditableCircuit circuit, DocumentVersion expected) {
        DocumentVersion current = circuit.version();
        VersionStep transparent = transparentSteps.get(document);
        boolean onlyVsimsOwnStep = transparent != null && transparent.before().equals(expected)
                && transparent.after().equals(current);
        if (!current.equals(expected) && !onlyVsimsOwnStep) {
            throw new AutomationException(AutomationError.STALE_DOCUMENT, "The circuit changed since version "
                    + expected.value() + " (it is at " + current.value() + "): read it again and adapt the edit. "
                    + "Nothing was changed", Map.of("currentVersion", current.value()));
        }
    }

    private static void requireOperationId(String operationId) {
        if (operationId.isBlank() || operationId.length() > MAXIMUM_OPERATION_ID_LENGTH) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "An edit needs an operation id of 1 to "
                    + MAXIMUM_OPERATION_ID_LENGTH + " characters, new for each edit");
        }
    }

    // --- tasks ---

    /**
     * Begins a task on an open circuit (spec §3) and announces it. A task still running on that circuit ends first:
     * one AI works on a circuit at a time.
     */
    public TaskInfo beginTask(DocumentId document, String title, List<TaskStage> stages) {
        Objects.requireNonNull(document, "document");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(stages, "stages");
        int closesBefore = closeCount(document);
        editorWait.await(host.onCircuit(document, circuit -> Boolean.TRUE));
        runningTaskOf(document).ifPresent(running -> endTask(running.info().taskId(), false));
        TaskInfo info = new TaskInfo("task-" + lastTaskNumber.incrementAndGet(), document, title);
        AiTask task = new AiTask(info, stages);
        synchronized (tasks) {
            if (closeCounts.getOrDefault(document, 0) != closesBefore) {
                // the circuit closed after the check above: no task is left running on it
                throw closedRefusal(document);
            }
            tasks.put(info.taskId(), task);
            forgetOldTasks();
        }
        announce(listener -> listener.taskStarted(info));
        return info;
    }

    private int closeCount(DocumentId document) {
        synchronized (tasks) {
            return closeCounts.getOrDefault(document, 0);
        }
    }

    /** Replaces the plan of a task (a stage detailed when it is reached, spec §3). */
    public void updatePlan(String taskId, List<TaskStage> stages) {
        Objects.requireNonNull(stages, "stages");
        requireTask(taskId).replacePlan(stages);
    }

    /**
     * Ends a task and announces what it changed; a task that ended or was stopped already stays as it is. The guides
     * it added only to align ({@code AddGuide.layoutOnly}) and that are still there go away first, as
     * one more step of the task (so «Deshacer lo que hizo la IA» brings them back with the rest), unless
     * {@code keepLayoutGuides} (the AI or the user wants them). Not on the editor thread: it waits for it.
     */
    public TaskEnding endTask(String taskId, boolean keepLayoutGuides) {
        AiTask task = requireTask(taskId);
        if (!task.end()) {
            return new TaskEnding(task.info(), 0);
        }
        int removed = keepLayoutGuides || task.layoutGuides().isEmpty() ? 0 : removeLayoutGuides(task);
        announce(listener -> listener.taskEnded(task.info(), task.changedElementIds()));
        return new TaskEnding(task.info(), removed);
    }

    /** {@link #endTask(String, boolean)} taking the layout-only guides away. */
    public TaskInfo endTask(String taskId) {
        return endTask(taskId, false).task();
    }

    /** How many of the task's layout-only guides were still there and went away; 0 once the circuit is closed. */
    private int removeLayoutGuides(AiTask task) {
        try {
            return editorWait.await(host.onCircuit(task.info().document(),
                    circuit -> removeLayoutGuides(circuit, task)));
        } catch (AutomationException closed) {
            if (closed.error() == AutomationError.DOCUMENT_CLOSED) {
                return 0;
            }
            throw closed;
        }
    }

    /** Editor thread: one step of the task that takes away its layout-only guides still in the circuit. */
    private static int removeLayoutGuides(EditableCircuit circuit, AiTask task) {
        CircuitDocument candidate = circuit.document().copy();
        int removed = 0;
        for (Guide guide : task.layoutGuides()) {
            Optional<SetGuidesCommand> removal = SetGuidesCommand.removing(candidate, guide);
            if (removal.isPresent()) {
                removal.get().apply(candidate);
                removed++;
            }
        }
        if (removed == 0) {
            return 0;
        }
        ReplaceContentCommand content = ReplaceContentCommand.between(circuit.document(), candidate,
                AiEditCommand.DESCRIPTION);
        AiEditCommand command = new AiEditCommand(content, Optional.of(task.info().taskId()),
                AiEditCommand.CLEANUP_STAGE, AiEditCommand.DESCRIPTION);
        circuit.execute(command);
        task.recordEdit(command, EditReceipt.ElementChanges.NONE, List.of());
        return removed;
    }

    /** «Detener»: the task's applied edits stay (undoable), its next edits are refused, and listeners hear it. */
    public void stopTask(String taskId) {
        stopTask(taskId, TaskStopReason.USER);
    }

    /**
     * Stops the task as «Detener» does, and listeners hear why: the user, or VSim because the AI stopped answering
     * (IA.3). A task that ended or was stopped already stays as it is.
     */
    public void stopTask(String taskId, TaskStopReason reason) {
        Objects.requireNonNull(reason, "reason");
        AiTask task = requireTask(taskId);
        if (task.stop()) {
            announce(listener -> listener.taskStopped(task.info(), reason));
        }
    }

    /**
     * «Deshacer lo que hizo la IA» (spec §4.1): undoes the task's steps one after the other while one of them is on
     * top of the history; stops at anything else — the user's own edit — and says so when steps of the task remain
     * under it, so the user's work is never undone. The user's switch clicks on top of a step of the task (they only
     * change inputs) are undone with it and counted. Safe to call from the editor thread.
     */
    public UndoOutcome undoTask(String taskId) {
        AiTask task = requireTask(taskId);
        return editorWait.await(host.onCircuit(task.info().document(), circuit -> undo(circuit.history(), task)));
    }

    /**
     * «Deshacer etapa» (spec §4.1): undoes the steps of stage {@code stageIndex} of the task one after the other while
     * one of them is on top of the history (passing over the task's step that took its layout-only guides away);
     * stops at anything else — the user's own edit, another stage's step — and says which when steps of the stage
     * remain under it. The user's switch clicks on top of a step of the stage are undone with it and counted. Safe to
     * call from the editor thread.
     */
    public StageUndoOutcome undoStage(String taskId, int stageIndex) {
        AiTask task = requireTask(taskId);
        return editorWait.await(host.onCircuit(task.info().document(),
                circuit -> undoStage(circuit.history(), task, stageIndex)));
    }

    /**
     * «Deshacer etapa» in the panel: undoes the stage of the task's step on top of the history, else the latest stage
     * that still has a step in the circuit (a stage that only checked has none, so the one before it is undone);
     * {@link StageUndoOutcome#NOTHING_TO_UNDO} when no stage has any. Pressed again, it goes back one more stage.
     * Safe to call from the editor thread.
     */
    public StageUndoOutcome undoLatestStage(String taskId) {
        AiTask task = requireTask(taskId);
        return editorWait.await(host.onCircuit(task.info().document(), circuit -> undoLatestStageOn(circuit, task)));
    }

    private static StageUndoOutcome undoLatestStageOn(EditableCircuit circuit, AiTask task) {
        OptionalInt stage = topStepOf(circuit.history(), task)
                .filter(edit -> edit.stageIndex() >= 0)
                .map(edit -> OptionalInt.of(edit.stageIndex()))
                .orElseGet(task::latestStageWithAppliedEdits);
        return stage.isPresent() ? undoStage(circuit.history(), task, stage.getAsInt())
                : StageUndoOutcome.NOTHING_TO_UNDO;
    }

    private static StageUndoOutcome undoStage(History history, AiTask task, int stageIndex) {
        int undone = 0;
        int clicksUndone = 0;
        while (true) {
            Optional<AiEditCommand> top = topStepOf(history, task);
            boolean ofTheStage = top.filter(edit -> edit.stageIndex() == stageIndex).isPresent();
            boolean cleanupOverIt = top.filter(edit -> edit.stageIndex() == AiEditCommand.CLEANUP_STAGE).isPresent()
                    && task.hasAppliedEdits(stageIndex);
            if (!ofTheStage && !cleanupOverIt) {
                break;
            }
            clicksUndone += undoSwitchClicks(history);
            history.undo();
            undone++;
        }
        StageUndoOutcome.StoppedAt stoppedAt = !task.hasAppliedEdits(stageIndex) ? StageUndoOutcome.StoppedAt.NOTHING
                : topStepOf(history, task).isPresent() ? StageUndoOutcome.StoppedAt.ANOTHER_STAGE
                : StageUndoOutcome.StoppedAt.USER_EDIT;
        return new StageUndoOutcome(stageIndex, undone, stoppedAt, task.latestStageWithAppliedEdits().isPresent(),
                clicksUndone);
    }

    /**
     * The step of {@code task} on top of the history, under the user's switch clicks if some lie on top of it: a click
     * only changes an input (decided 2026-10-28), so the AI's undo passes over it and undoes it too.
     */
    private static Optional<AiEditCommand> topStepOf(History history, AiTask task) {
        // an edit inside a component is wrapped by the one that writes the body back (spec §12): see through it
        return history.undoCommandUnder(EditService::isSwitchClick).map(WrapsCommand::unwrapped)
                .filter(AiEditCommand.class::isInstance)
                .map(AiEditCommand.class::cast).filter(edit -> edit.belongsTo(task.info().taskId()));
    }

    /** Undoes the switch-click steps on top of the history; returns how many. */
    private static int undoSwitchClicks(History history) {
        int undone = 0;
        while (history.undoCommand().filter(EditService::isSwitchClick).isPresent()) {
            history.undo();
            undone++;
        }
        return undone;
    }

    /** A step that only set switch values: the user's clicks on switches ({@link SetSwitchValueCommand}). */
    private static boolean isSwitchClick(Command command) {
        return command instanceof SetSwitchValueCommand;
    }

    /** The AI says it works on stage {@code stageIndex} of the task now («begin stage», IA.2). */
    public void enterStage(String taskId, int stageIndex) {
        AiTask task = requireTask(taskId);
        requireRunning(task);
        if (stageIndex < 0 || stageIndex >= Math.max(1, task.stages().size())) {
            throw new AutomationException(AutomationError.INVALID_PARAMETER, "The task " + taskId + " has "
                    + task.stages().size() + " stages: give a stage index from 0 to "
                    + (task.stages().size() - 1), Map.of("taskId", taskId, "stageIndex", stageIndex));
        }
        task.enterStage(stageIndex);
    }

    private static UndoOutcome undo(History history, AiTask task) {
        int undone = 0;
        int clicksUndone = 0;
        while (topStepOf(history, task).isPresent()) {
            clicksUndone += undoSwitchClicks(history);
            history.undo();
            undone++;
        }
        return new UndoOutcome(undone, task.hasAppliedEdits(), clicksUndone);
    }

    /** The task, as the plan and the status line need it. */
    public Optional<AiTask> task(String taskId) {
        synchronized (tasks) {
            return Optional.ofNullable(tasks.get(taskId));
        }
    }

    /** The task {@code taskId}; {@code INVALID_REFERENCE} when there is none. */
    public AiTask requireTask(String taskId) {
        Objects.requireNonNull(taskId, "taskId");
        return task(taskId).orElseThrow(() -> missingTask(taskId));
    }

    /** The refusal for a task that is not there: its circuit was closed, or it never began. */
    private AutomationException missingTask(String taskId) {
        synchronized (tasks) {
            DocumentId closed = closedTasks.get(taskId);
            if (closed != null) {
                return closedRefusal(closed);
            }
        }
        return new AutomationException(AutomationError.INVALID_REFERENCE,
                "There is no task " + taskId + "; begin one first", Map.of("taskId", taskId));
    }

    private static AutomationException closedRefusal(DocumentId document) {
        return new AutomationException(AutomationError.DOCUMENT_CLOSED,
                "The circuit " + document.value() + " was closed; list the documents again",
                Map.of("document", document.value()));
    }

    /**
     * The words of a memory inside a piece are that piece's own (spec §6.6b): {@code SetMemoryContents} in the place
     * of a piece writes them, on the circuit, as the memory editor does. Such a call carries no other operation (the
     * rest edit the component's body, the words are the piece's): refused, so a call is never half the component's and
     * half the piece's.
     */
    private static void requirePieceMemoryWritesAlone(EditRequest request) {
        if (isPieceMemoryWrite(request)) {
            return;
        }
        boolean inAPiece = request.document().place().flatMap(PlaceRef::context).isPresent();
        if (inAPiece && request.operations().stream().anyMatch(EditOperation.SetMemoryContents.class::isInstance)) {
            throw new AutomationException(AutomationError.NOT_ALLOWED, "SetMemoryContents with a place that has a "
                    + "context writes the words of that one piece, so such a call carries only SetMemoryContents; "
                    + "put the other operations in another call (or use the place without context to edit the "
                    + "component's own body and words)");
        }
    }

    /** True when {@code request} is in the place of a piece and every operation writes memory words. */
    private static boolean isPieceMemoryWrite(EditRequest request) {
        return request.document().place().flatMap(PlaceRef::context).isPresent()
                && !request.operations().isEmpty()
                && request.operations().stream().allMatch(EditOperation.SetMemoryContents.class::isInstance);
    }

    /** The command that writes the piece's own words {@code planned} left in the candidate, one step. */
    private static Command pieceWriteOf(EditRequest request, EditPlanner.PlannedEdit planned) {
        String context = request.document().place().flatMap(PlaceRef::context).orElseThrow();
        List<Command> writes = new ArrayList<>();
        Set<String> written = new LinkedHashSet<>();
        for (EditOperation operation : request.operations()) {
            written.add(((EditOperation.SetMemoryContents) operation).component());
        }
        for (String component : written) {
            ElementId memoryId = new ElementId(component);
            Component part = planned.candidate().component(memoryId).orElseThrow();
            MemoryContents contents = MemoryContents.decode(
                    String.valueOf(part.parameters().getOrDefault(MemoryTypes.CONTENTS, "")));
            writes.add(SetInstanceMemoryContentsCommand.set(PieceMemories.placeOf(context, memoryId), contents));
        }
        return writes.size() == 1 ? writes.getFirst()
                : new CompositeCommand(SetInstanceMemoryContentsCommand.SET_DESCRIPTION, writes);
    }

    private static void requireSameDocument(AiTask task, DocumentId document) {
        if (!task.info().document().base().equals(document.base())) {
            throw new AutomationException(AutomationError.INVALID_REFERENCE, "The task " + task.info().taskId()
                    + " works on " + task.info().document().value() + ", not on " + document.value());
        }
    }

    /** {@code NOT_ALLOWED} unless {@code task} runs: the user stopped it, or it ended. */
    public static void requireRunning(AiTask task) {
        switch (task.state()) {
            case RUNNING -> {
            }
            case STOPPED -> throw new AutomationException(AutomationError.NOT_ALLOWED, "The user stopped the task "
                    + task.info().taskId() + " («Detener»): what it applied stays; ask the user before going on",
                    Map.of("taskId", task.info().taskId()));
            case ENDED -> throw new AutomationException(AutomationError.NOT_ALLOWED, "The task "
                    + task.info().taskId() + " has ended; begin a new one", Map.of("taskId", task.info().taskId()));
        }
    }

    /** True while a task runs on {@code document}. */
    public boolean hasRunningTask(DocumentId document) {
        return runningTaskOf(document).isPresent();
    }

    private Optional<AiTask> runningTaskOf(DocumentId document) {
        synchronized (tasks) {
            return tasks.values().stream()
                    .filter(task -> task.state() == AiTask.State.RUNNING && task.info().document().equals(document))
                    .findFirst();
        }
    }

    /** Keeps every running task and the most recent finished ones. Called holding the lock of {@code tasks}. */
    private void forgetOldTasks() {
        List<String> finished = tasks.values().stream()
                .filter(task -> task.state() != AiTask.State.RUNNING)
                .map(task -> task.info().taskId())
                .toList();
        for (int index = 0; index < finished.size() - MAXIMUM_FINISHED_TASKS; index++) {
            tasks.remove(finished.get(index));
        }
    }

    private void announce(Consumer<AutomationListener> event) {
        events.execute(() -> listeners.forEach(event));
    }
}
