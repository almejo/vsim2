package cl.almejo.vsim.ui.ai;

import cl.almejo.vsim.automation.AutomationError;
import cl.almejo.vsim.automation.AutomationException;
import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.DocumentVersion;
import cl.almejo.vsim.automation.PinReference;
import cl.almejo.vsim.automation.edit.InnerWires;
import cl.almejo.vsim.automation.simulate.HistoryStatus;
import cl.almejo.vsim.automation.simulate.InputValue;
import cl.almejo.vsim.automation.simulate.PreparedTruthTable;
import cl.almejo.vsim.automation.simulate.SimulationReceipt;
import cl.almejo.vsim.automation.simulate.SimulationRequest;
import cl.almejo.vsim.automation.simulate.TruthTableRequest;
import cl.almejo.vsim.automation.simulate.TypingOutcome;
import cl.almejo.vsim.automation.simulate.ValueText;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.GamePadTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.simulation.TerminalReading;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.netlist.Net;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.simulation.InstancePath;
import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.core.simulation.NetChangeRequest;
import cl.almejo.vsim.core.simulation.NetChangeRun;
import cl.almejo.vsim.automation.simulate.SignalValue;
import cl.almejo.vsim.ui.netcard.NetSummaries;
import cl.almejo.vsim.core.simulation.ClockEdgeMode;
import cl.almejo.vsim.core.simulation.InputAssignment;
import cl.almejo.vsim.core.simulation.PauseNotice;
import cl.almejo.vsim.core.simulation.RequestReport;
import cl.almejo.vsim.core.simulation.RewindReport;
import cl.almejo.vsim.core.truthtable.TruthTableScope;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.background.AiCircuits;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The editor's side of the AI's simulation (IA.1 Task 4): checks a request against the open circuit on the EDT, hands
 * it to the circuit's simulation thread with its budget and writes the receipt back on the EDT once the simulation
 * answered. The EDT never waits: each hop is a callback.
 */
final class SimulationHostSupport {

    private static final Set<String> INPUT_TYPES = Set.of(StandardComponentTypes.SWITCH,
            StandardComponentTypes.PUSH_BUTTON, StandardComponentTypes.GAME_PAD, StandardComponentTypes.INPUT_PIN);

    /** What a receipt says of a running circuit that nobody but the AI keeps going. */
    private static final String STOPS_LATER = "No tab of this circuit is in view, so it runs only for you: it stops "
            + AiCircuits.AFTER_LAST_CALL_MILLISECONDS / 1_000 + " seconds after your last call on it, or when your "
            + "task ends, and goes on when the user opens its tab";

    /** A request handed to the simulation thread, with what the receipt needs to be written. */
    private record Started(CompletableFuture<RequestReport> report, int eventBudget, List<InputValue> asked,
                           List<SimulationReceipt.ObservedPin> observed, boolean withHistory,
                           CompletableFuture<Optional<SimulationReceipt.WireChange>> wireChange) {

        Started(CompletableFuture<RequestReport> report, int eventBudget, List<InputValue> asked,
                List<SimulationReceipt.ObservedPin> observed) {
            this(report, eventBudget, asked, observed, false);
        }

        Started(CompletableFuture<RequestReport> report, int eventBudget, List<InputValue> asked,
                List<SimulationReceipt.ObservedPin> observed, boolean withHistory) {
            this(report, eventBudget, asked, observed, withHistory,
                    CompletableFuture.completedFuture(Optional.empty()));
        }
    }

    private final Function<DocumentId, Optional<OpenDocument>> documents;
    private final Executor editorThread;
    private final EditorQueue queue;
    private final Supplier<HistoryLimits> historyLimits;
    private final Predicate<OpenDocument> runsOnlyForTheAi;

    /**
     * @param documents         the open circuit with that id, empty when there is none; called on the EDT
     * @param editorThread      runs a task on the EDT later ({@code SwingUtilities::invokeLater})
     * @param queue             refuses the jobs still waiting for the EDT once the AI is turned off
     * @param historyLimits     the user's limits for the history (Preferencias): the AI switches the history on with
     *                          them and cannot change them
     * @param runsOnlyForTheAi  whether a circuit out of view stops once the AI leaves it
     */
    SimulationHostSupport(Function<DocumentId, Optional<OpenDocument>> documents, Executor editorThread,
                          EditorQueue queue, Supplier<HistoryLimits> historyLimits,
                          Predicate<OpenDocument> runsOnlyForTheAi) {
        this.runsOnlyForTheAi = Objects.requireNonNull(runsOnlyForTheAi, "runsOnlyForTheAi");
        this.historyLimits = Objects.requireNonNull(historyLimits, "historyLimits");
        this.documents = Objects.requireNonNull(documents, "documents");
        this.editorThread = Objects.requireNonNull(editorThread, "editorThread");
        this.queue = Objects.requireNonNull(queue, "queue");
    }

    /** A request the closed circuit's simulation will never run is DOCUMENT_CLOSED (review M5). */
    private static Throwable closedOr(Throwable failure, DocumentId document) {
        Throwable cause = failure instanceof java.util.concurrent.CompletionException && failure.getCause() != null
                ? failure.getCause() : failure;
        if (cause instanceof cl.almejo.vsim.core.simulation.SimulationThread.ClosedException) {
            return new AutomationException(AutomationError.DOCUMENT_CLOSED, "The circuit " + document.value()
                    + " was closed before its simulation ran the request; list the documents again",
                    java.util.Map.of("document", document.value()));
        }
        return failure;
    }

    CompletableFuture<SimulationReceipt> simulate(SimulationRequest request) {
        return queue.submitAsync(editorThread, result -> startSimulation(result, request));
    }

    /** On the EDT: starts the simulation request; its receipt completes {@code result} once its report is in. */
    private void startSimulation(CompletableFuture<SimulationReceipt> result, SimulationRequest request) {
        OpenDocument document = document(request.document());
        DocumentVersion version = versionOf(document);
        long netlistToken = document.netlistToken();
        Started started = start(document, version, request);
        Pending pending = new Pending(request, document, version, netlistToken, started);
        // the wire change comes from the same search as the report but completes apart: wait for both, or the
        // receipt may be written before it (seen on GitHub with 0.11)
        started.report().thenCombine(started.wireChange(), (report, change) -> report)
                .thenComposeAsync(report -> withHistory(pending, report), editorThread)
                .whenComplete((combined, failure) ->
                        editorThread.execute(() -> completeReceipt(result, pending, combined, failure)));
    }

    /**
     * On the EDT: the report with the history as the request left it. Asked only now, because a step with a budget
     * runs over several ticks and a question queued behind it is answered before it ends.
     */
    private static CompletableFuture<ReportWithHistory> withHistory(Pending pending, RequestReport report) {
        if (!pending.started().withHistory()) {
            return CompletableFuture.completedFuture(new ReportWithHistory(report, null));
        }
        return pending.document().requestHistorySummary().thenApply(history -> new ReportWithHistory(report, history));
    }

    /** What the receipt of a simulation request needs from the moment it started. */
    private record Pending(SimulationRequest request, OpenDocument document, DocumentVersion version,
                           long netlistToken, Started started) {
    }

    /** The report of a request and, when the receipt says it, the history once the request ran (else null). */
    private record ReportWithHistory(RequestReport report, HistorySummary history) {
    }

    /**
     * On the EDT: the report of the simulation request is in (or failed); completes {@code result} with its receipt.
     */
    private void completeReceipt(CompletableFuture<SimulationReceipt> result, Pending pending,
                                 ReportWithHistory combined, Throwable failure) {
        if (failure != null) {
            result.completeExceptionally(closedOr(failure, pending.request().document()));
            return;
        }
        try {
            SimulationReceipt receipt = SimulationReceipt.of(pending.request().document(), pending.version(),
                    versionOf(pending.document()), pending.netlistToken(), pending.started().eventBudget(),
                    combined.report(),
                    new SimulationReceipt.Asked(pending.started().asked(), pending.started().observed()),
                    notice -> pauseReason(pending.document(), notice));
            SimulationReceipt withHistory = combined.history() == null ? receipt
                    : receipt.withHistory(HistoryStatus.of(combined.history(),
                            pending.document().historyLimits()));
            // startSimulation waited for the wire change too: it is complete already
            Optional<SimulationReceipt.WireChange> wireChange = pending.started().wireChange()
                    .getNow(Optional.empty());
            SimulationReceipt complete = wireChange.map(withHistory::withWireChange).orElse(withHistory);
            boolean stopsLater = complete.running() && runsOnlyForTheAi.test(pending.document());
            result.complete(stopsLater ? complete.withBackground(STOPS_LATER) : complete);
        } catch (RuntimeException exception) {
            result.completeExceptionally(exception);
        }
    }

    /** Completes {@code result} with {@code value}, or with {@code failure} (a closed document says so). */
    private <T> void completeOrFail(CompletableFuture<T> result, DocumentId document, T value, Throwable failure) {
        if (failure != null) {
            result.completeExceptionally(closedOr(failure, document));
        } else {
            result.complete(value);
        }
    }

    /** Why a part paused {@code document}'s simulation, as its status bar says it (with the part's name); EDT. */
    private static String pauseReason(OpenDocument document, PauseNotice notice) {
        PauseNotice named = document.withPartName(notice);
        return Messages.format(named.messageKey(), named.arguments().toArray());
    }

    /** The words of memory {@code component} in the simulation now, asked of its thread; the EDT never waits. */
    CompletableFuture<Optional<MemoryContents>> currentMemory(DocumentId document, String component) {
        return queue.submitAsync(editorThread,
                result -> document(document).requestMemoryContents(new ElementId(component))
                .whenComplete((contents, failure) -> completeOrFail(result, document, contents, failure)));
    }

    /** What Terminal {@code component} shows in the simulation now, asked of its thread; the EDT never waits. */
    CompletableFuture<Optional<TerminalReading>> currentTerminal(DocumentId document, String component,
                                                                int historyLines, int byteCount) {
        return queue.submitAsync(editorThread, result -> document(document)
                .requestTerminal(new ElementId(component), historyLines, byteCount)
                .whenComplete((reading, failure) -> completeOrFail(result, document, reading, failure)));
    }

    /**
     * Types {@code characters} into Teclado {@code component} on its simulation thread (not an edit), then asks how
     * full its queue is; the EDT never waits.
     */
    CompletableFuture<TypingOutcome> typeText(DocumentId document, String component, List<byte[]> characters) {
        return queue.submitAsync(editorThread, result -> typeOnEditor(result, document, component, characters));
    }

    /** On the EDT: types the characters, then asks how full the queue is; completes {@code result} with both. */
    private void typeOnEditor(CompletableFuture<TypingOutcome> result, DocumentId document, String component,
                              List<byte[]> characters) {
        OpenDocument target = document(document);
        ElementId id = new ElementId(component);
        target.typeCharacters(component, characters).thenCompose(accepted ->
                        target.requestTypingQueueSize(id).thenApply(size -> new TypingOutcome(accepted, size)))
                .whenComplete((outcome, failure) -> completeOrFail(result, document, outcome, failure));
    }

    CompletableFuture<PreparedTruthTable> prepareTruthTable(TruthTableRequest request) {
        return queue.submit(editorThread, () -> prepareTruthTableOnEditor(request));
    }

    /** On the EDT: the truth table's scope (the parts the AI named plus the wires between them) and the version. */
    private PreparedTruthTable prepareTruthTableOnEditor(TruthTableRequest request) {
        OpenDocument document = document(request.document());
        Set<ElementId> scope = new HashSet<>();
        for (String elementId : request.elementIds()) {
            ElementId id = elementId(elementId);
            if (document.document().element(id).isEmpty()) {
                throw unknownElement(elementId);
            }
            scope.add(id);
        }
        // Parts named by the AI take the wires between them along (InnerWires, Task 7).
        Set<ElementId> withWires = scope.isEmpty() ? scope
                : InnerWires.of(document.document(), document.registry(), scope).elements();
        return new PreparedTruthTable(versionOf(document),
                TruthTableScope.prepare(document.document(), withWires, document.registry()));
    }

    private Started start(OpenDocument document, DocumentVersion version, SimulationRequest request) {
        return switch (request) {
            case SimulationRequest.Pause pause -> {
                document.pause();
                yield new Started(document.simulationReport(), 0, List.of(), List.of(), true);
            }
            case SimulationRequest.Resume resume -> {
                document.resume();
                yield new Started(document.simulationReport(), 0, List.of(), List.of(), true);
            }
            case SimulationRequest.Restart restart ->
                    new Started(document.restartWithin(restart.eventBudget()), restart.eventBudget(), List.of(),
                            List.of(), true);
            case SimulationRequest.History history -> {
                history.enabled().ifPresent(enabled -> document.setHistory(enabled, historyLimits.get()));
                yield new Started(document.simulationReport(), 0, List.of(), List.of(), true);
            }
            case SimulationRequest.SetInputs setInputs -> {
                if (!setInputs.version().equals(version)) {
                    throw new AutomationException(AutomationError.STALE_DOCUMENT, "The circuit changed since version "
                            + setInputs.version().value() + "; read it again",
                            Map.of("currentVersion", version.value()));
                }
                // simulation only, like a truth-table row tried in the circuit: «Valor» and the file stay as they are
                yield new Started(document.setInputsWithin(assignments(document, setInputs.values()),
                        setInputs.eventBudget()), setInputs.eventBudget(), setInputs.values(), List.of());
            }
            case SimulationRequest.Step step -> new Started(switch (step.kind()) {
                case PREVIOUS_EVENT -> rewind(document, RewindKind.EVENT, step);
                case PREVIOUS_CLOCK_EDGE -> rewind(document, RewindKind.CLOCK_EDGE, step);
                case PREVIOUS_CLOCK_CYCLE -> rewind(document, RewindKind.CLOCK_CYCLE, step);
                case NEXT_EVENT -> document.advanceToNextEventWithin((int) step.amount(), step.eventBudget());
                case NEXT_CLOCK_EDGE -> document.advanceToNextClockEdgeWithin(ClockEdgeMode.ANY, (int) step.amount(),
                        step.eventBudget());
                case NEXT_CLOCK_CYCLE -> document.advanceToNextClockEdgeWithin(ClockEdgeMode.FALLING,
                        (int) step.amount(), step.eventBudget());
                case DURATION -> document.stepWithin(step.amount(), step.eventBudget());
                case NEXT_WIRE_CHANGE, PREVIOUS_WIRE_CHANGE ->
                        throw new IllegalStateException(step.kind() + " is a WireChange request");
            }, step.eventBudget(), List.of(), List.of(), step.kind().backward());
            case SimulationRequest.WireChange wireChange -> watchWire(document, wireChange);
            case SimulationRequest.ReadSignals readSignals -> {
                List<SimulationReceipt.ObservedPin> observed = new ArrayList<>();
                for (PinReference pin : readSignals.pins()) {
                    observed.add(new SimulationReceipt.ObservedPin(pin, netOf(document, pin)));
                }
                yield new Started(document.simulationReport(), 0, List.of(), observed);
            }
        };
    }

    /**
     * {@code request.amount()} searches for the net joined to the pin to change; a net that cannot be searched (see
     * {@link #watchedNet}) is refused here, before anything runs.
     */
    private static Started watchWire(OpenDocument document, SimulationRequest.WireChange request) {
        PinReference pin = request.pin();
        NetChangeRequest search = new NetChangeRequest(watchedNet(document, pin),
                pin.elementId() + "." + pin.pinName(), request.kind().backward());
        CompletableFuture<WireSearch> searched = document.requestHistorySummary().thenCompose(history ->
                document.searchNetChangeWithin(search, (int) request.amount(), request.eventBudget())
                        .thenApply(run -> wireSearchOf(run, history.enabled(), request)));
        return new Started(searched.thenApply(WireSearch::report), request.eventBudget(), List.of(), List.of(),
                request.kind().backward(), searched.thenApply(WireSearch::change));
    }

    /** How a search for a wire's change ended: the report of the request and what the receipt says of the change. */
    private record WireSearch(RequestReport report, Optional<SimulationReceipt.WireChange> change) {
    }

    /**
     * The report of a search run with its outcome as the receipt tells it. A going back that moved nowhere is refused
     * clearly (history off, or nothing earlier at the first search); some found before running out is a success.
     */
    private static WireSearch wireSearchOf(NetChangeRun run, boolean historyWasOn,
                                           SimulationRequest.WireChange request) {
        RequestReport report = run.report();
        if (run.last().isEmpty()) {
            if (report.status() != RequestReport.Status.COMPLETED) {
                return new WireSearch(report, Optional.empty()); // running: the receipt says so
            }
            throw new AutomationException(AutomationError.NOT_ALLOWED, request.kind().backward() && !historyWasOn
                    ? "The history is off, so there is nothing to go back to: switch it on with vsim_simulation "
                    + "history on, then step forward to record it"
                    : "The wire of " + request.pin().elementId() + " is not in the circuit any more; read it again",
                    Map.of("history", historyWasOn));
        }
        NetChangeReport last = run.last().get();
        if (run.found() == 0 && last.outcome() == NetChangeReport.Outcome.NOTHING_EARLIER) {
            throw new AutomationException(AutomationError.NOT_ALLOWED, "There is no earlier change of that wire "
                    + "(nothing earlier saved in the history, which starts at time " + last.time() + "); step "
                    + "forward to record more", Map.of("time", last.time()));
        }
        return new WireSearch(report, Optional.of(new SimulationReceipt.WireChange(last.outcome(), run.found(),
                SignalValue.of(request.pin(), last.before()), SignalValue.of(request.pin(), last.after()))));
    }

    /**
     * The id, in the simulation, of the net joined to {@code pin}. NOT_ALLOWED when it cannot change: a pin joined to
     * no wire or pin, a net nothing drives (the search would only run to its limit), or a component's tab with no
     * instance to take the values from.
     */
    private static String watchedNet(OpenDocument document, PinReference pin) {
        PinRef pinRef = pinRef(document, pin);
        if (document.isBody() && document.contextPath().isEmpty()) {
            throw new AutomationException(AutomationError.NOT_ALLOWED, "This place has no values to watch: give "
                    + "place with a context (the instance whose values to follow)", Map.of());
        }
        Net net = document.netlist().netForPin(pinRef).filter(found -> found.pins().size() > 1
                || !found.wires().isEmpty()).orElseThrow(() -> new AutomationException(AutomationError.NOT_ALLOWED,
                "Pin " + pin.pinName() + " of " + pin.elementId() + " is joined to no wire, so there is no wire to "
                        + "watch", Map.of("elementId", pin.elementId())));
        if (!NetSummaries.isDriven(document, net)) {
            throw new AutomationException(AutomationError.NOT_ALLOWED, "Nothing drives the wire of pin "
                    + pin.pinName() + " of " + pin.elementId() + ", so it cannot change", Map.of("elementId",
                    pin.elementId()));
        }
        String netId = net.id().value();
        return document.contextPath().map(path -> InstancePath.child(path, netId)).orElse(netId);
    }

    /**
     * {@code step.amount()} rewinds. Running is refused by the simulation as for any step; a rewind that moved
     * nothing is refused clearly here (history off, or nothing earlier), never answered as a completed no-op.
     */
    private static CompletableFuture<RequestReport> rewind(OpenDocument document, RewindKind kind,
                                                           SimulationRequest.Step step) {
        return document.requestHistorySummary().thenCompose(before ->
                document.rewindWithin(kind, (int) step.amount(), step.eventBudget())
                        .thenApply(rewound -> movedOrRefused(rewound, before.enabled())));
    }

    /** A rewind that ran is answered (also one that kept the time: back before an input of that same time). */
    private static RequestReport movedOrRefused(RewindReport rewound, boolean historyWasOn) {
        RequestReport report = rewound.report();
        if (report.status() != RequestReport.Status.COMPLETED || rewound.rewinds() > 0) {
            return report;
        }
        if (historyWasOn) {
            throw new AutomationException(AutomationError.NOT_ALLOWED,
                    "There is nothing earlier to go back to (the history starts here, or the circuit has no clock "
                            + "edge earlier); step forward to record more", Map.of("time", report.snapshot().time()));
        }
        throw new AutomationException(AutomationError.NOT_ALLOWED, "The history is off, so there is nothing to go "
                + "back to: switch it on with vsim_simulation history on, then step forward to record it",
                Map.of("history", false));
    }

    /**
     * The values as the simulation thread takes them, checked here first: every element must be a switch or an input
     * pin of the circuit's top level and every value must fit its width, or nothing is set (INPUT_REJECTED).
     */
    private static List<InputAssignment> assignments(OpenDocument document, List<InputValue> values) {
        List<InputAssignment> assignments = new ArrayList<>();
        List<Map<String, Object>> problems = new ArrayList<>();
        for (InputValue value : values) {
            Optional<Component> component = component(document, value.elementId());
            if (component.isEmpty()) {
                problems.add(problem(value, "no component " + value.elementId()));
                continue;
            }
            if (!INPUT_TYPES.contains(component.get().typeId())) {
                problems.add(problem(value, value.elementId() + " (" + component.get().typeId()
                        + ") is not a switch, a push button, a game pad or an input pin"));
                continue;
            }
            int width = inputWidth(document, component.get());
            try {
                assignments.add(new InputAssignment(value.elementId(), ValueText.parse(value.value(), width)));
            } catch (IllegalArgumentException exception) {
                problems.add(problem(value, exception.getMessage()));
            }
        }
        if (!problems.isEmpty()) {
            throw new AutomationException(AutomationError.INPUT_REJECTED, "No input was set: " + problems.size()
                    + (problems.size() == 1 ? " value was" : " values were") + " refused", Map.of("inputs", problems));
        }
        return assignments;
    }

    /** The bits the AI gives an input: the game pad's eight even when it has eight one-bit pins. */
    private static int inputWidth(OpenDocument document, Component component) {
        return component.typeId().equals(StandardComponentTypes.GAME_PAD) ? GamePadTypes.WIDTH
                : typeOf(document, component).pin(0).width();
    }

    private static Map<String, Object> problem(InputValue value, String reason) {
        Map<String, Object> problem = new LinkedHashMap<>();
        problem.put("elementId", value.elementId());
        problem.put("value", value.value());
        problem.put("reason", reason);
        return problem;
    }

    /** The net {@code pin} is on: its top-level net, or the private net of a pin joined to nothing. */
    private static String netOf(OpenDocument document, PinReference pin) {
        return document.netlist().netIdOf(pinRef(document, pin));
    }

    /** The pin of the circuit {@code pin} names: INVALID_REFERENCE for an unknown part, INVALID_PIN for its pin. */
    private static PinRef pinRef(OpenDocument document, PinReference pin) {
        Component component = component(document, pin.elementId()).orElseThrow(() -> unknownElement(pin.elementId()));
        ComponentType type = typeOf(document, component);
        List<String> names = new ArrayList<>();
        int seen = 0;
        int pinIndex = -1;
        for (int index = 0; index < type.pinCount(); index++) {
            PinSpec spec = type.pin(index);
            names.add(spec.name());
            if (spec.name().equals(pin.pinName()) && seen++ == pin.index()) {
                pinIndex = index;
            }
        }
        if (pinIndex < 0) {
            throw new AutomationException(AutomationError.INVALID_PIN, component.typeId() + " " + pin.elementId()
                    + " has no pin " + pin.pinName() + (pin.index() == 0 ? "" : " number " + pin.index()),
                    Map.of("elementId", pin.elementId(), "pins", names));
        }
        return new PinRef(component.id(), pinIndex);
    }

    private static ComponentType typeOf(OpenDocument document, Component component) {
        return document.registry().typeOf(component);
    }

    private static Optional<Component> component(OpenDocument document, String elementId) {
        return document.document().component(elementId(elementId));
    }

    private static ElementId elementId(String value) {
        try {
            return new ElementId(value);
        } catch (IllegalArgumentException exception) {
            throw unknownElement(value);
        }
    }

    private static AutomationException unknownElement(String elementId) {
        return new AutomationException(AutomationError.INVALID_REFERENCE, "There is no component " + elementId
                + " in this circuit; read it again", Map.of("elementId", elementId));
    }

    private OpenDocument document(DocumentId id) {
        return documents.apply(id).orElseThrow(() -> new AutomationException(AutomationError.DOCUMENT_CLOSED,
                "Circuit " + id.value() + " is not open; list the documents again", Map.of("document", id.value())));
    }

    private static DocumentVersion versionOf(OpenDocument document) {
        return new DocumentVersion(document.contentVersion());
    }
}
