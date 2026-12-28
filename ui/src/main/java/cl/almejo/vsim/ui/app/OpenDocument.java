package cl.almejo.vsim.ui.app;

import cl.almejo.vsim.core.command.Command;
import cl.almejo.vsim.core.command.CompositeCommand;
import cl.almejo.vsim.core.command.EditInsideCommand;
import cl.almejo.vsim.core.command.EditMachineCommand;
import cl.almejo.vsim.core.command.History;
import cl.almejo.vsim.core.command.InsideEditRefusedException;
import cl.almejo.vsim.core.command.LoosensPins;
import cl.almejo.vsim.core.command.SetHistoryOverrideCommand;
import cl.almejo.vsim.core.command.SetSimulationSpeedCommand;
import cl.almejo.vsim.core.command.SetSwitchValueCommand;
import cl.almejo.vsim.core.command.WrapsCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.SwitchValues;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentChange;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Probe;
import cl.almejo.vsim.core.io.AtomicFiles;
import cl.almejo.vsim.core.io.CircuitFormat;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.io.CircuitReader;
import cl.almejo.vsim.core.io.OpenedCircuit;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionUpdateProblem;
import cl.almejo.vsim.core.library.InstancePaths;
import cl.almejo.vsim.core.library.KeptOldShape;
import cl.almejo.vsim.core.library.PieceMemories;
import cl.almejo.vsim.core.library.RemovedPinWire;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.machine.MachineChannels;
import cl.almejo.vsim.core.machine.StateMachineTypes;
import cl.almejo.vsim.core.memory.LinkedFileChecks;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.memory.MemoryLinkPaths;
import cl.almejo.vsim.core.netlist.Netlist;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.netlist.ProbeResolver;
import cl.almejo.vsim.core.simulation.ChangeRequest;
import cl.almejo.vsim.core.simulation.CircuitFlattener;
import cl.almejo.vsim.core.simulation.ClockEdgeMode;
import cl.almejo.vsim.core.simulation.ConnectivityProblem;
import cl.almejo.vsim.core.simulation.FlatCircuit;
import cl.almejo.vsim.core.simulation.HistoryNotice;
import cl.almejo.vsim.core.simulation.InputAssignment;
import cl.almejo.vsim.core.simulation.InstancePath;
import cl.almejo.vsim.core.simulation.LinkedFileProblem;
import cl.almejo.vsim.core.simulation.ListedProblems;
import cl.almejo.vsim.core.simulation.MemoryMapFrame;
import cl.almejo.vsim.core.simulation.MemoryMapRequest;
import cl.almejo.vsim.core.simulation.NetChangeProgress;
import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.core.simulation.NetChangeRequest;
import cl.almejo.vsim.core.simulation.PauseNotice;
import cl.almejo.vsim.core.simulation.RequestReport;
import cl.almejo.vsim.core.simulation.RewindReport;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.simulation.NetChangeRun;
import cl.almejo.vsim.core.simulation.SimulationThread;
import cl.almejo.vsim.core.simulation.StepReport;
import cl.almejo.vsim.core.simulation.TerminalReading;
import cl.almejo.vsim.core.simulation.TerminalRequest;
import cl.almejo.vsim.core.simulation.TerminalWindowFrame;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.simulation.history.HistoryOverride;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.terminal.TypingEdit;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.core.waveform.WaveformSnapshot;
import cl.almejo.vsim.ui.gamepad.HeldGamePads;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.waveform.ProbeNames;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.SwingUtilities;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * One circuit being edited: document, undo history, compiled netlist and its own simulation thread.
 * Use it from the Swing event thread only.
 *
 * <p>A <em>body place</em> ({@link #openBody}, spec §10.3) is the same class in body mode: one definition's body
 * opened as a place of its document. Its {@link #document()} is a working copy of the body (shared by every place of
 * that definition, {@link BodyWorkingCopy}); history, registry, file and simulation are the document's; its snapshot
 * is the document's seen from inside the context instance ({@link #contextPath()}); inputs go to that instance by
 * path, never as edits; and every command is written back to the definition as one undo step of the document
 * ({@link EditInsideCommand}). The ~50 users of this class (canvas, tools, panels, extensions) work on either.
 */
public final class OpenDocument implements AutoCloseable {

    private final CircuitDocument document;
    private final ComponentTypeRegistry registry;
    private static final Logger LOGGER = LoggerFactory.getLogger(OpenDocument.class);

    private final History history;
    private final NetlistCompiler compiler;
    private final CircuitFlattener flattener;
    private final SimulationThread simulation;
    private final PlaybackFollower playbackFollower;
    private final List<Runnable> changeListeners = new CopyOnWriteArrayList<>();
    private final UUID recoveryId = UUID.randomUUID();
    private Path path;
    private Path backingFile;
    private boolean importedFromVsim1;
    /** See {@link #showUntitledAs}; blank when the window shows the circuit's name. */
    private String untitledName = "";
    private Netlist netlist = Netlist.EMPTY;
    private List<ConnectivityProblem> connectivityProblems = List.of();
    /** What the library check last reported of this document's pieces ({@link #outdatedPieces()}), EDT only. */
    private List<ConnectivityProblem> reportedOutdatedPieces = List.of();
    /** What the linked-file watcher last reported of this document ({@link #linkedFileProblems()}), EDT only. */
    private List<LinkedFileProblem> reportedLinkedFiles = List.of();
    /** The pins each applied command left unconnected and that are still loose ({@link #loosenedPins()}). */
    private final Map<Command, Set<PinRef>> loosenedByCommand = new LinkedHashMap<>();
    /**
     * The value each switch was given (a click, an undo or redo of one, a value typed or tried in the circuit) until
     * the simulation publishes it: a click before that toggles from here, not from a snapshot that does not have the
     * value yet. Cleared from the simulation thread.
     */
    private final Map<ElementId, Value> unpublishedValues = new ConcurrentHashMap<>();
    /** The push buttons pressed and not yet let go (simulation ids), by any pane, window or place of this document. */
    private final Set<String> heldButtons = new LinkedHashSet<>();
    /** What the mouse and the keys hold of each «Control de juego» (simulation ids), as {@link #heldButtons}. */
    private final HeldGamePads heldGamePads =
            new HeldGamePads((pad, held) -> simulationAtRest().holdButtons(pad, held));
    private long netlistToken = -1;
    /** Whether {@link #netlist} is the compiled circuit, not the empty stand-in a failed compile left. */
    private boolean netlistCompiled;
    private boolean closed;
    /** True while the document follows the live values a rewind gave back: they are the simulation's already. */
    private boolean followingRewind;
    /** True while those are the ones of an instant a playback shows: already published. */
    private boolean followingPlayback;
    private boolean pauseOnShortCircuit;
    private Map<String, String> probeNets = Map.of();
    /**
     * The always-on channels of every machine copy of the last flattened circuit ({@link MachineChannels}), channel
     * id → net id; added to the probes' channels for the simulation, never to {@link #probeNets()}.
     */
    private Map<String, String> machineChannels = Map.of();
    /** True when the last flattened circuit had more machine copies than {@link MachineChannels#MAXIMUM_CHANNELS}. */
    private boolean machineCopiesLeftOut;
    private long changeCount;
    private long contentVersion;
    /** The command on top of the undo stack at the last history notification (for {@link #contentVersion()}). */
    private Command topOfHistory;
    private String lastTunnelEntranceName;
    /** Whether the simulated circuit has a clock, also inside a user component (M6.1-B); set with each recompile. */
    private boolean hasClock;
    /**
     * «Guardar historia para volver atrás» of this circuit (spec 2026-12-14-volver-atras-design §1): off when opened,
     * never saved with the file, shared by the circuit's views and body places; the limit last handed with it.
     */
    private boolean keepsHistory;
    /** The limits in force for this circuit's history: its own settings when it has them, else the preferences'. */
    private HistoryLimits historyLimits = HistoryLimits.of(AppPreferences.DEFAULT_HISTORY_LIMIT_BYTES);
    /** The limits of Preferencias as last handed in: what a circuit without settings of its own follows. */
    private HistoryLimits preferenceLimits = historyLimits;
    /** Between the first {@link #goToTime} of a drag and its {@link #endTravel()}: the pause was asked for already. */
    private boolean travelling;
    private final Listeners<Runnable> historySwitchListeners = new Listeners<>();
    private final Listeners<Runnable> speedListeners = new Listeners<>();
    /** «Sonido continuo»: a heard sound part has its switch on and is not silent (muted or at volume 0). */
    private volatile boolean steadySoundWanted;
    /**
     * A speed was picked by hand while «Sonido continuo» was on: it stays off until it is no longer wanted (the switch
     * turned off, the part silenced, the circuit out of view) and wanted again.
     */
    private volatile boolean steadySoundSetAside;
    private final Listeners<Runnable> steadySoundListeners = new Listeners<>();
    /** The speed last handed to the engine; on a body place unused (the parent's engine is the one). */
    private double engineSpeedRequested;
    /** The working copies of the bodies opened from this document, by definition id (main document only). */
    private final Map<String, BodyWorkingCopy> workingCopies = new HashMap<>();
    /** The pieces each applied inside edit could not give a new pin where it goes ({@link #keptOldShapes()}). */
    private final Map<Command, List<KeptOldShape>> keptByCommand = new LinkedHashMap<>();
    /**
     * What each applied inside edit could not carry into the bodies that contain its definition
     * ({@link #insideProblems()}), while it is applied, as {@link #keptOldShapes()}.
     */
    private final Map<Command, List<DefinitionUpdateProblem>> nestedByCommand = new LinkedHashMap<>();
    /** The wire ends each applied inside edit left loose by removing a pin ({@link #insideProblems()}). */
    private final Map<Command, List<RemovedPinWire>> removedByCommand = new LinkedHashMap<>();
    /** Null for a document; for a body place, its document and working copy. */
    private final Body body;
    /** A body place's context instance path; empty is «Sin valores» (always empty for a document). */
    private volatile Optional<String> contextPath = Optional.empty();
    private final AtomicLong userPauses = new AtomicLong();
    private final Listeners<Runnable> refreshListeners = new Listeners<>();
    private final Listeners<Runnable> bodyRemovedListeners = new Listeners<>();
    private final Listeners<Consumer<InsideEditRefusedException>> refusalListeners = new Listeners<>();
    /** A body place's last remapped snapshot and what it was made from; replaced whole, so any thread may read it. */
    private volatile Remapped remapped;
    private boolean held;

    /** {@code result} is {@code from} seen under {@code context} with {@code token}. */
    private record Remapped(SimulationSnapshot from, Optional<String> context, long token, SimulationSnapshot result) {
        boolean isFor(SimulationSnapshot snapshot, Optional<String> path, long expectedToken) {
            return from == snapshot && context.equals(path) && token == expectedToken;
        }
    }

    /**
     * What a body place hangs on: its document, the working copy it shares, the document change listener it added,
     * and how far it has followed the copy's refreshes and the definition's removal.
     */
    private static final class Body {
        private final OpenDocument parent;
        private final BodyWorkingCopy workingCopy;
        private final Runnable parentListener;
        private long seenRefreshes;
        private boolean removalNotified;

        private Body(OpenDocument parent, BodyWorkingCopy workingCopy, Runnable parentListener) {
            this.parent = parent;
            this.workingCopy = workingCopy;
            this.parentListener = parentListener;
            this.seenRefreshes = workingCopy.refreshes();
        }
    }

    /** No token of a body's netlist: the snapshot of «Sin valores» never matches, so nothing shows a value. */
    private static final long NO_VALUES_TOKEN = Long.MIN_VALUE;

    /** The net id prefixes of {@link #insideProblems()} (not nets of the netlist: navigation goes to the piece). */
    private static final String INSIDE_LOOSENED_PREFIX = "insideLoosened:";
    private static final String INSIDE_PLACED_ELSEWHERE_PREFIX = "insidePlacedElsewhere:";

    public OpenDocument(CircuitDocument document, ComponentTypeRegistry baseRegistry, Path path,
                        boolean importedFromVsim1) {
        this.body = null;
        this.document = document;
        // Each document resolves the subcircuit:<id> types of its own definitions (spec §5.6 embedded copies).
        this.registry = baseRegistry.copy();
        this.registry.addResolver(SubcircuitTypes.resolverFor(document));
        this.path = path == null ? null : path.toAbsolutePath();
        this.importedFromVsim1 = importedFromVsim1;
        // memory links are absolute while the circuit is open, relative to its folder in the file (Task 5)
        MemoryLinkPaths.absoluteLinks(document, Optional.ofNullable(this.path));
        this.history = new History(document);
        this.compiler = new NetlistCompiler(this.registry);
        this.flattener = new CircuitFlattener(this.registry);
        this.simulation = new SimulationThread(new SimulationEngine());
        this.playbackFollower = new PlaybackFollower(simulation, this::followPlayback);
        simulation.setRewoundLiveValuesListener(this::followRewoundLiveValuesLater);
        simulation.setSteadySoundListener(share -> SwingUtilities.invokeLater(this::fireSteadySound));
        document.addListener((changed, change) -> documentChanged(change));
        history.addListener(this::historyChanged);
        document.addProbeListener(() -> simulationAtRest().setProbes(simulationChannels()));
        synchronize();
        simulation.start();
        // A speed stored with the file applies at once, before the first tick.
        engineSpeedRequested = document.simulationSpeed();
        simulation.setSpeed(engineSpeedRequested);
        simulation.resume();
        // M6.1-E: names an older VSim stored by default become live; not a command, the document stays unmodified.
        ProbeNames.forgetDefaultNames(document, this.registry);
        historyLimits = limitsInForce(); // a circuit saved with settings of its own turns its history on with them
    }

    public static OpenDocument createEmpty(ComponentTypeRegistry registry) {
        return new OpenDocument(new CircuitDocument(), registry, null, false);
    }

    /** A body place of {@code parent} on {@code workingCopy}; see {@link #openBody}. No thread of its own. */
    private OpenDocument(OpenDocument parent, BodyWorkingCopy workingCopy, Optional<String> contextPath) {
        this.document = workingCopy.document();
        this.registry = parent.registry;
        this.history = parent.history;
        this.compiler = parent.compiler;
        this.flattener = parent.flattener;
        this.simulation = parent.simulation;
        this.playbackFollower = parent.playbackFollower;
        this.contextPath = contextPath;
        Runnable parentListener = this::parentChanged;
        this.body = new Body(parent, workingCopy, parentListener);
        parent.addChangeListener(parentListener);
    }

    /**
     * Opens the body of {@code definitionId} as a place of this document, showing the values of the instance at
     * {@code contextPath} (empty: «Sin valores»; a path that is not one of its instances falls back to the first one,
     * else «Sin valores», as when an instance goes). Places of one definition share one working copy, made when the
     * first opens and dropped when the last {@linkplain #close() closes}. On a body place it opens from its document.
     *
     * @throws IllegalArgumentException when the document has no such definition
     */
    public OpenDocument openBody(String definitionId, Optional<String> contextPath) {
        if (body != null) {
            return body.parent.openBody(definitionId, contextPath);
        }
        ComponentDefinition definition = document.definition(definitionId).orElseThrow(() ->
                new IllegalArgumentException("the circuit has no definition " + definitionId));
        BodyWorkingCopy workingCopy = workingCopies.computeIfAbsent(definitionId,
                id -> new BodyWorkingCopy(this, definition));
        workingCopy.acquire();
        OpenDocument place = new OpenDocument(this, workingCopy, Objects.requireNonNull(contextPath, "contextPath"));
        // a path that is not an instance of the definition (any more: a remembered session tab) falls back
        contextPath.ifPresent(path -> place.fallBackIfGone(path, definitionId));
        return place;
    }

    /** True for a body place ({@link #openBody}), false for a document. */
    public boolean isBody() {
        return body != null;
    }

    /** A body place's document; empty for a document. */
    public Optional<OpenDocument> parent() {
        return body == null ? Optional.empty() : Optional.of(body.parent);
    }

    /** The definition a body place edits; empty for a document. */
    public Optional<String> definitionId() {
        return body == null ? Optional.empty() : Optional.of(body.workingCopy.definitionId());
    }

    /** The instance path whose values a body place shows; empty is «Sin valores» (and always so for a document). */
    public Optional<String> contextPath() {
        return contextPath;
    }

    /**
     * Shows the values of another instance (empty: «Sin valores»): not an edit; the change listeners hear it and the
     * next {@link #latestSnapshot()} is remapped under the new path. Ignored on a document.
     */
    public void setContextPath(Optional<String> newContextPath) {
        Objects.requireNonNull(newContextPath, "newContextPath");
        if (body == null || newContextPath.equals(contextPath)) {
            return;
        }
        contextPath = newContextPath;
        fireChanged();
    }

    /** What a tab of this place is called: a body place's definition name; a document's {@link #displayName()}. */
    public String definitionName() {
        if (body == null) {
            return displayName();
        }
        return body.parent.document.definition(body.workingCopy.definitionId()).map(ComponentDefinition::name)
                .orElse("");
    }

    /** Every place {@code definitionId} is used in the document, parents first (the contexts a body tab offers). */
    public List<InstancePaths.InstanceUse> instancePaths(String definitionId) {
        return InstancePaths.usesOf(circuit().document, definitionId);
    }

    /**
     * In a body place showing a piece's values, the contents each memory of the body starts with for that piece when
     * it is not the component's own (spec §6.6b: the piece's, or an outer piece's), by memory id: what its drawing and
     * the inspector's warnings read. Empty for a document and for «Sin valores».
     */
    public Map<ElementId, String> pieceMemoryContents() {
        if (body == null || contextPath.isEmpty()) {
            return Map.of();
        }
        String context = contextPath.get();
        Map<ElementId, String> contents = new HashMap<>();
        for (Component part : document.components()) {
            if (MemoryTypes.kindOf(part.typeId()).isPresent()) {
                PieceMemories.effectiveText(body.parent.document(), InstancePath.child(context, part.id().value()))
                        .ifPresent(text -> contents.put(part.id(), text));
            }
        }
        return Map.copyOf(contents);
    }

    /** The document's pieces that could not take a new pin of an inside edit where it goes, while it is applied. */
    public List<KeptOldShape> keptOldShapes() {
        if (body != null) {
            return body.parent.keptOldShapes();
        }
        List<KeptOldShape> kept = new ArrayList<>();
        keptByCommand.values().forEach(kept::addAll);
        return List.copyOf(kept);
    }

    /**
     * What applied inside edits could not carry into the bodies that contain their definition (spec §6.2 c), under
     * every place each of those bodies is used: a pin left unconnected
     * ({@link ConnectivityProblem.Cause#LOOSENED_BY_SHAPE_CHANGE}) or a new pin put elsewhere
     * ({@link ConnectivityProblem.Cause#PIN_PLACED_ELSEWHERE}), with the piece's path ({@code c31/c3}) and the pin's
     * position in that body. A body place has its document's. Part of {@link #connectivityProblems()}.
     */
    public List<ConnectivityProblem> insideProblems() {
        if (body != null) {
            return body.parent.insideProblems();
        }
        List<ConnectivityProblem> problems = new ArrayList<>();
        for (List<DefinitionUpdateProblem> applied : nestedByCommand.values()) {
            for (DefinitionUpdateProblem problem : applied) {
                problems.addAll(placesOf(problem));
            }
        }
        for (List<RemovedPinWire> applied : removedByCommand.values()) {
            for (RemovedPinWire loose : applied) {
                problems.addAll(placesOf(loose));
            }
        }
        return List.copyOf(problems);
    }

    /**
     * {@code loose} on the circuit (while its piece is there) or under every place the body that holds it is used,
     * as a {@link ConnectivityProblem.Cause#WIRE_OF_REMOVED_PIN} at the loose end.
     */
    private List<ConnectivityProblem> placesOf(RemovedPinWire loose) {
        List<String> elementIds = new ArrayList<>();
        if (loose.containingDefinition().isEmpty()) {
            document.component(loose.piece()).ifPresent(piece -> elementIds.add(piece.id().value()));
        } else {
            InstancePaths.usesOf(document, loose.containingDefinition().get())
                    .forEach(use -> elementIds.add(InstancePath.child(use.path(), loose.piece().value())));
        }
        return elementIds.stream().map(elementId -> new ConnectivityProblem(ConnectivityProblem.REMOVED_PIN_PREFIX
                + elementId + ":" + loose.pinName(), elementId, -1, loose.position(),
                ConnectivityProblem.Cause.WIRE_OF_REMOVED_PIN)).toList();
    }

    /** {@code problem} under every place its body is used; none when its piece or pin is gone. */
    private List<ConnectivityProblem> placesOf(DefinitionUpdateProblem problem) {
        Optional<Component> piece = document.definition(problem.definitionId()).flatMap(definition ->
                definition.body().components().stream()
                        .filter(component -> component.id().equals(problem.pin().componentId())).findFirst());
        if (piece.isEmpty()) {
            return List.of();
        }
        ComponentType type = registry.typeOf(piece.get());
        int pinIndex = problem.pin().pinIndex();
        if (pinIndex >= type.pinCount()) {
            return List.of();
        }
        boolean loosened = problem.kind() == DefinitionUpdateProblem.Kind.LOOSENED;
        ConnectivityProblem.Cause cause = loosened ? ConnectivityProblem.Cause.LOOSENED_BY_SHAPE_CHANGE
                : ConnectivityProblem.Cause.PIN_PLACED_ELSEWHERE;
        String prefix = loosened ? INSIDE_LOOSENED_PREFIX : INSIDE_PLACED_ELSEWHERE_PREFIX;
        List<ConnectivityProblem> places = new ArrayList<>();
        for (InstancePaths.InstanceUse use : InstancePaths.usesOf(document, problem.definitionId())) {
            String elementId = InstancePath.child(use.path(), piece.get().id().value());
            places.add(new ConnectivityProblem(prefix + elementId + ":" + pinIndex, elementId, pinIndex,
                    type.pinLocation(piece.get(), pinIndex), cause));
        }
        return places;
    }

    /** Runs after the working copy followed a change made elsewhere (the canvas cancels its gesture there). */
    public void addRefreshListener(Runnable listener) {
        refreshListeners.add(listener);
    }

    public void removeRefreshListener(Runnable listener) {
        refreshListeners.remove(listener);
    }

    /** For tests: views must remove the refresh listeners they add when disposed. */
    public int refreshListenerCount() {
        return refreshListeners.size();
    }

    /** Runs once when a body place's definition is removed from the document (its tab closes). */
    public void addBodyRemovedListener(Runnable listener) {
        bodyRemovedListeners.add(listener);
    }

    public void removeBodyRemovedListener(Runnable listener) {
        bodyRemovedListeners.remove(listener);
    }

    /**
     * {@code listener} explains a refused edit of this body place (its tab's status line and place bar): while a body
     * place has one, {@link #execute} tells it instead of throwing, so an edit made from the editor's menus, keys or
     * mouse is never refused silently nor ends up as an uncaught exception (spec §6.2). Without one (the AI) the
     * refusal is thrown. Nothing changes in either case. The runnable removes the listener.
     */
    public Runnable addRefusalListener(Consumer<InsideEditRefusedException> listener) {
        return refusalListeners.add(Objects.requireNonNull(listener, "listener"));
    }

    /**
     * The circuit this place belongs to: the document itself, or a body place's document (whose definitions, history
     * and file it edits).
     */
    public OpenDocument circuit() {
        return body == null ? this : body.parent;
    }

    /**
     * A body place hears every change of its document: the working copy follows it (and the refresh listeners run
     * when it did), a removed definition is told once, a context instance that is gone falls back to the first
     * remaining use (or «Sin valores»), and the place's own change listeners run.
     */
    private void parentChanged() {
        if (closed) {
            return; // closed while the document was telling its listeners (a tab closing on a removed definition)
        }
        BodyWorkingCopy workingCopy = body.workingCopy;
        workingCopy.synchronize();
        if (workingCopy.isRemoved()) {
            if (!body.removalNotified) {
                body.removalNotified = true;
                bodyRemovedListeners.fire(Runnable::run);
            }
            return;
        }
        if (workingCopy.refreshes() != body.seenRefreshes) {
            body.seenRefreshes = workingCopy.refreshes();
            refreshListeners.fire(Runnable::run);
        }
        contextPath.ifPresent(path -> fallBackIfGone(path, workingCopy.definitionId()));
        fireChanged();
    }

    private void fallBackIfGone(String path, String definitionId) {
        List<InstancePaths.InstanceUse> uses = instancePaths(definitionId);
        if (uses.stream().noneMatch(use -> use.path().equals(path))) {
            contextPath = uses.stream().findFirst().map(InstancePaths.InstanceUse::path);
        }
    }

    /**
     * A body place's edit: one undo step of the document that writes the body back, and rewrites the bodies that
     * contain the definition when its pins change (spec §6.2 c). An edit refused while it applies
     * ({@link InsideEditRefusedException}, nothing changed) goes to the {@linkplain #addRefusalListener refusal
     * listeners} when the place has any, else it is thrown.
     */
    private void executeInside(Command command) {
        executeInside(command, UnaryOperator.identity());
    }

    /**
     * A body place's edit of its body made together with {@code documentCommand}, an edit of its document, as one undo
     * step named {@code description}: «Usar para todas las piezas» gives the definition the piece's memory contents and
     * makes the piece forget its own (spec §6.6b). Refused as {@link #execute} refuses an edit inside.
     *
     * @throws IllegalStateException on a document, which has no body to edit
     */
    public void executeInsideWith(Command bodyCommand, Command documentCommand, String description) {
        if (body == null) {
            throw new IllegalStateException("only a component tab edits a body");
        }
        executeInside(bodyCommand, inside -> new CompositeCommand(description, List.of(inside, documentCommand)));
    }

    /** {@link #executeInside(Command)}, the document's undo step being {@code together} applied to the inside edit. */
    private void executeInside(Command command, UnaryOperator<Command> together) {
        BodyWorkingCopy workingCopy = body.workingCopy;
        EditInsideCommand inside = new EditInsideCommand(workingCopy.definitionId(), command, workingCopy.document(),
                registry, contextPath);
        try {
            workingCopy.write(() -> body.parent.execute(together.apply(inside)));
        } catch (InsideEditRefusedException refusal) {
            if (refusalListeners.size() == 0) {
                throw refusal;
            }
            refusalListeners.fire(listener -> listener.accept(refusal));
        }
    }

    /** {@code part} as the simulation names it, for a request about it: under the context path in a body place. */
    public String flatComponentId(ElementId part) {
        return flatId(part);
    }

    /** {@code id} as the simulation names it: under the context path in a body place, as it is in a document. */
    private String flatId(String id) {
        return contextPath.map(path -> InstancePath.child(path, id)).orElse(id);
    }

    private String flatId(ElementId id) {
        return flatId(id.value());
    }

    /** A body place with no context: nothing is simulated there, so its inputs go nowhere (spec §6.3). */
    private boolean showsNoValues() {
        return body != null && contextPath.isEmpty();
    }

    public static OpenDocument open(Path path, ComponentTypeRegistry registry) throws CircuitFormatException {
        OpenedCircuit opened = new CircuitReader(registry).open(path);
        OpenDocument openDocument = new OpenDocument(opened.document(), registry,
                opened.importedFromVsim1() ? null : path, opened.importedFromVsim1());
        openDocument.backingFile = FileNames.normalized(path);
        return openDocument;
    }

    /**
     * A recovery copy (M6-B) reopened as the document it was copied from: {@code originalPath} (null for an untitled
     * document) is where Guardar writes, and the document reports {@link #isModified()} until it is saved.
     */
    public static OpenDocument openRecovered(Path copy, Path originalPath, ComponentTypeRegistry registry)
            throws CircuitFormatException {
        return openRecovered(copy, originalPath, null, registry);
    }

    /**
     * As {@link #openRecovered(Path, Path, ComponentTypeRegistry)}; an untitled document (null {@code originalPath})
     * also gets back the window name it had ({@link #showUntitledAs}), which may differ from its circuit's name.
     */
    public static OpenDocument openRecovered(Path copy, Path originalPath, String untitledWindowName,
                                             ComponentTypeRegistry registry) throws CircuitFormatException {
        // Not CircuitReader.open: it would name a nameless document after the copy file.
        String content;
        try {
            content = Files.readString(copy);
        } catch (IOException exception) {
            throw new CircuitFormatException(CircuitFormatException.Reason.READ_ERROR, copy.toString(), exception);
        }
        CircuitDocument recoveredDocument = new CircuitReader(registry).read(content);
        OpenDocument openDocument = new OpenDocument(recoveredDocument, registry, originalPath, false);
        openDocument.backingFile = originalPath == null ? null : FileNames.normalized(originalPath);
        openDocument.history.markUnsaved();
        // Only a name really apart from the circuit's and from the localized untitled text is kept; the others follow
        // the circuit name (and the language) as before.
        if (originalPath == null && untitledWindowName != null
                && !untitledWindowName.isBlank()
                && !untitledWindowName.strip().equals(recoveredDocument.name())
                && !untitledWindowName.strip().equals(Messages.text("document.untitled"))) {
            openDocument.showUntitledAs(untitledWindowName);
        }
        return openDocument;
    }

    public CircuitDocument document() {
        return document;
    }

    /**
     * This document's own registry: a copy of the base registry plus a resolver for the document's definitions
     * ({@link SubcircuitTypes#resolverFor}). Because it reads the document, use it from the EDT only; the base registry
     * stays thread-safe. Flattening happens on the EDT, so the simulation thread receives already-resolved components.
     */
    public ComponentTypeRegistry registry() {
        return registry;
    }

    public History history() {
        return history;
    }

    public Optional<Path> path() {
        return Optional.ofNullable(circuit().path);
    }

    /** True for the file this document was opened from (also a VSim 1 import) or last saved to, in any spelling. */
    public boolean isBackedBy(Path file) {
        OpenDocument main = circuit();
        if (main.backingFile == null) {
            return false;
        }
        Path normalized = FileNames.normalized(file);
        if (main.backingFile.equals(normalized)) {
            return true;
        }
        try {
            // two spellings of one file the real path does not unify (a case-insensitive disk, a hard link)
            return Files.exists(normalized) && Files.exists(main.backingFile)
                    && Files.isSameFile(main.backingFile, normalized);
        } catch (IOException exception) {
            return false;
        }
    }

    public boolean isImportedFromVsim1() {
        return circuit().importedFromVsim1;
    }

    /** True when Save must ask for a file: never saved, or imported from VSim 1 (never overwrite the old file). */
    public boolean needsSaveAs() {
        return circuit().path == null;
    }

    /**
     * What the window of this document shows until it is saved, instead of the circuit's own name: an imported
     * Logisim project shows its {@code .circ} file's name while its circuit keeps Logisim's main circuit name. Blank
     * goes back to the circuit's name. Not an edit: nothing is recorded.
     */
    public void showUntitledAs(String windowName) {
        if (body != null) {
            body.parent.showUntitledAs(windowName);
            return;
        }
        untitledName = windowName == null ? "" : windowName.strip();
    }

    /**
     * The circuit's own name (Propiedades ▸ «Nombre del circuito»), kept in the file and apart from the file's name;
     * {@link #displayName()} while the circuit has none (a new one, until its first save).
     */
    public String circuitName() {
        if (body != null) {
            return body.parent.circuitName();
        }
        return document.name().isBlank() ? displayName() : document.name();
    }

    /** What the window shows: the file's name; before the first save, the name given to the window or the circuit's. */
    public String displayName() {
        if (body != null) {
            return body.parent.displayName();
        }
        if (path != null) {
            return fileStem(path);
        }
        if (!untitledName.isBlank()) {
            return untitledName;
        }
        return document.name().isBlank() ? Messages.text("document.untitled") : document.name();
    }

    private static String fileStem(Path file) {
        String fileName = file.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    /** {@code preferred} when given, else the folder of this document's file, else the user's Documents folder. */
    public Path startDirectory(Optional<Path> preferred) {
        return preferred.or(() -> path().map(Path::getParent))
                .orElseGet(UserFolders::documents);
    }

    public String suggestedFileName() {
        return FileNames.safeName(displayName()) + FileNames.EXTENSION;
    }

    public boolean isModified() {
        return history.isModified();
    }

    /**
     * «Guardar» has something to do: unsaved changes, or content that has no file of its own yet (an example opened as
     * an untitled copy, a VSim 1 file that must be saved in the new format).
     */
    public boolean canSave() {
        if (body != null) {
            return body.parent.canSave();
        }
        return isModified() || (path == null && !document.isEmpty());
    }

    /** A fresh, empty, untouched document — opening a file may replace its window. */
    public boolean isPristine() {
        if (body != null) {
            return body.parent.isPristine();
        }
        return path == null && !importedFromVsim1 && document.isEmpty() && !isModified();
    }

    /** Stable id of this document's recovery copy (M6-B); it never changes while the document is open. */
    public UUID recoveryId() {
        return circuit().recoveryId;
    }

    /**
     * Grows on every undo-history notification (execute, undo, redo, save, {@code markUnsaved}). Autosave copies a
     * modified document when this moved since its last copy, so every change made through {@link #execute} counts.
     */
    public long changeCount() {
        return circuit().changeCount;
    }

    /**
     * The version of the circuit the AI's edits are prepared against (IA.3): grows on every undo-history notification
     * that changes the command on top of the undo stack (execute, undo, redo, clear), not when the file is saved or
     * marked unsaved, so the user's Ctrl+S never makes the AI's next edit or a step waiting for «Siguiente» stale; nor
     * for a switch's value set by a click ({@link SetSwitchValueCommand}), an input like before.
     */
    public long contentVersion() {
        return circuit().contentVersion;
    }

    public Netlist netlist() {
        return body == null ? netlist : body.workingCopy.netlist();
    }

    /**
     * The netlist this document already compiled for {@code candidate} as it is now: present only for this document's
     * own circuit (not a body place's working copy) when no structural change happened since and the compile worked.
     * «Anchos que siguen lo conectado» reads it as the circuit before a connection instead of compiling it again
     * ({@link cl.almejo.vsim.core.command.WidthsFollowConnectionCommand}).
     */
    public Optional<Netlist> compiledNetlistOf(CircuitDocument candidate) {
        boolean current = body == null && candidate == document && netlistCompiled
                && netlistToken == document.structureRevision();
        return current ? Optional.of(netlist) : Optional.empty();
    }

    /**
     * The {@linkplain CircuitDocument#structureRevision() structure revision} of the document the current netlist was
     * compiled from (switch clicks since do not change it); compare with {@code snapshot.token()}.
     */
    public long netlistToken() {
        return body == null ? netlistToken : body.workingCopy.netlistToken();
    }

    /**
     * What makes the rows of this circuit's Problemas list ({@link ListedProblems}): the problems of {@code listed}
     * (the snapshot shown, whose component states hold what the running machine copies read in Z), the wiring
     * warnings, this session's loosened pins and pins placed elsewhere, and what the library check and the linked-file
     * watcher reported. The editor's list and the AI's read both start here.
     */
    public ListedProblems.Sources problemSources(SimulationSnapshot listed) {
        return new ListedProblems.Sources(listed.problems(), connectivityProblems(), loosenedPins(), keptOldShapes(),
                outdatedPieces(), linkedFileProblems(), listed.componentStates());
    }

    /**
     * Keeps what the library check found ({@code OutdatedPieceChecks}): the pieces that use an older version than the
     * library's and would break if updated. Every view of this document reports the same, so they share it.
     */
    public void reportOutdatedPieces(List<ConnectivityProblem> pieces) {
        reportedOutdatedPieces = List.copyOf(pieces);
    }

    /** The pieces the library check last reported ({@link #reportOutdatedPieces}). */
    public List<ConnectivityProblem> outdatedPieces() {
        return reportedOutdatedPieces;
    }

    /** Keeps the linked memory files the document's watcher found missing or unreadable. */
    public void reportLinkedFileProblems(List<LinkedFileProblem> found) {
        reportedLinkedFiles = List.copyOf(found);
    }

    /**
     * The reported linked-file problems that are still true of the document ({@link LinkedFileChecks#stillTrue}): a
     * memory that was deleted, or whose link was removed or changed, drops out at once.
     */
    public List<LinkedFileProblem> linkedFileProblems() {
        return LinkedFileChecks.stillTrue(document(), path(), reportedLinkedFiles);
    }

    /**
     * Current wiring warnings, available immediately after a document edit without a simulation tick, with what inside
     * edits could not carry into the bodies that contain their definition ({@link #insideProblems()}). A body place
     * has its document's that lie inside the context instance, with the path taken off (so they glow inside);
     * none for «Sin valores».
     */
    public List<ConnectivityProblem> connectivityProblems() {
        if (body == null) {
            List<ConnectivityProblem> inside = insideProblems();
            if (inside.isEmpty()) {
                return connectivityProblems;
            }
            List<ConnectivityProblem> all = new ArrayList<>(connectivityProblems);
            all.addAll(inside);
            // a wire of a removed pin is also found at the piece's edge: listed and marked once, with the pin's name
            return List.copyOf(ListedProblems.withoutRepeatedWires(all));
        }
        if (contextPath.isEmpty()) {
            return List.of();
        }
        String prefix = contextPath.get() + InstancePath.SEPARATOR;
        return body.parent.connectivityProblems().stream()
                .filter(problem -> problem.elementId().startsWith(prefix))
                .map(problem -> new ConnectivityProblem(problem.netId().startsWith(prefix)
                        ? problem.netId().substring(prefix.length()) : problem.netId(),
                        problem.elementId().substring(prefix.length()), problem.pinIndex(), problem.position(),
                        problem.cause()))
                .toList();
    }

    /**
     * The pins of placed pieces that an accepted shape change or definition update left unconnected on purpose
     * («Aplicar y conectar a mano», spec §6.4): this session's to-do list, never saved. A pin leaves the set for good
     * once it is on a net with another pin again; undoing the command takes its pins away, redoing brings them back.
     * Up to date for every document listener told about the change (the marks are set inside the command's apply and
     * revert, and checked against the netlist compiled before the other listeners run). Read-only.
     */
    public Set<PinRef> loosenedPins() {
        if (body != null) {
            return Set.of(); // the document's, listed in Problemas
        }
        Set<PinRef> pins = new LinkedHashSet<>();
        loosenedByCommand.values().forEach(pins::addAll);
        pins.removeIf(pin -> !isPinOfThisCircuit(pin) || isOnANetWithAnotherPin(pin));
        return Collections.unmodifiableSet(pins);
    }

    /**
     * Whether the history change just notified only set switch values (a click, its undo): an input's value, which
     * never made the AI's prepared edits stale before a click was an edit, so it does not now.
     */
    private static boolean changedOnlySwitchValues(History changed) {
        return changed.lastChange().filter(SetSwitchValueCommand.class::isInstance).isPresent();
    }

    /**
     * Runs {@code command} as one undo step; one that may loosen pins gets its pins marked while it is applied. On a
     * body place the command edits the working copy and is written back to the definition as one undo step of the
     * document ({@link EditInsideCommand}).
     *
     * @throws InsideEditRefusedException on a body place, with nothing changed, when the edit is refused while it
     *                                    applies, unless the place has a {@linkplain #addRefusalListener refusal
     *                                    listener} (its tab), which is told instead
     */
    public void execute(Command command) {
        if (body != null) {
            executeInside(command);
            return;
        }
        history.execute(command instanceof LoosensPins loosening ? new MarkingCommand(command, loosening) : command);
    }

    /**
     * The document revision of the last change to the circuit other than switch values (a click, its undo or redo;
     * {@link CircuitDocument#structureRevision()}): the netlist and its token stay across clicks. The truth table keeps
     * following the live inputs across clicks with it.
     */
    public long structureRevision() {
        return document.structureRevision();
    }

    private boolean isPinOfThisCircuit(PinRef pin) {
        return document.component(pin.componentId())
                .map(component -> pin.pinIndex() < registry.typeOf(component).pinCount())
                .orElse(false);
    }

    private boolean isOnANetWithAnotherPin(PinRef pin) {
        return netlist.netForPin(pin).map(net -> net.pins().size() > 1).orElse(false);
    }

    /** Forgets for good the marks of pins that are connected to another pin again (after each recompile). */
    private void forgetReconnectedPins() {
        loosenedByCommand.values().forEach(pins -> pins.removeIf(this::isOnANetWithAnotherPin));
    }

    /**
     * {@code command} with its loosened pins marked from just before it applies until just before it reverts, so
     * the document listeners see the marks that belong to the change they are told about. Everything else is the
     * command's own.
     */
    private final class MarkingCommand implements WrapsCommand {
        private final Command command;
        private final LoosensPins loosening;

        private MarkingCommand(Command command, LoosensPins loosening) {
            this.command = command;
            this.loosening = loosening;
        }

        @Override
        public Command wrapped() {
            return command;
        }

        @Override
        public void apply(CircuitDocument target) {
            Set<PinRef> marks = new LinkedHashSet<>(loosening.loosenedPins());
            loosenedByCommand.put(this, marks);
            try {
                command.apply(target);
            } catch (RuntimeException exception) {
                loosenedByCommand.remove(this);
                throw exception;
            }
            // an inside edit plans its write-back while it applies: its pins are known only now
            marks.addAll(loosening.loosenedPins());
            if (command instanceof EditInsideCommand inside && !inside.keptOldShapes().isEmpty()) {
                keptByCommand.put(this, inside.keptOldShapes());
            }
            if (command instanceof EditInsideCommand inside && !inside.nestedProblems().isEmpty()) {
                nestedByCommand.put(this, inside.nestedProblems());
            }
            if (command instanceof EditInsideCommand inside && !inside.removedPinWires().isEmpty()) {
                removedByCommand.put(this, inside.removedPinWires());
            }
            // a machine edit that takes pins away (one removed, a side turned «Como un bus» or back) lists their wires
            if (command instanceof EditMachineCommand machine && !machine.removedPinWires().isEmpty()) {
                removedByCommand.put(this, machine.removedPinWires());
            }
        }

        @Override
        public void revert(CircuitDocument target) {
            keptByCommand.remove(this);
            nestedByCommand.remove(this);
            removedByCommand.remove(this);
            Set<PinRef> marks = loosenedByCommand.remove(this);
            try {
                command.revert(target);
            } catch (RuntimeException exception) {
                if (marks != null) {
                    loosenedByCommand.put(this, marks);
                }
                throw exception;
            }
        }

        @Override
        public String description() {
            return command.description();
        }

        @Override
        public boolean changesNothing() {
            return command.changesNothing();
        }

        /** Merges as the command it marks does (a run of nudges or of typing inside a component). */
        @Override
        public Optional<Command> mergedWith(Command next) {
            Command following = next instanceof MarkingCommand marking ? marking.command : next;
            return command.mergedWith(following).map(merged -> merged instanceof LoosensPins mergedLoosening
                    ? new MarkingCommand(merged, mergedLoosening) : merged);
        }
    }

    /**
     * The inside edit {@code command} is or carries (the history holds it inside the mark of its loosened pins, and
     * {@link #executeInsideWith} together with a document edit), so the undo items can name its place and undo can
     * show it; empty for any other command.
     */
    public static Optional<EditInsideCommand> insideEditOf(Command command) {
        Command unwrapped = command instanceof OpenDocument.MarkingCommand marking ? marking.command : command;
        if (unwrapped instanceof CompositeCommand composite) {
            return composite.commands().stream().map(OpenDocument::insideEditOf).flatMap(Optional::stream)
                    .findFirst();
        }
        return unwrapped instanceof EditInsideCommand inside ? Optional.of(inside) : Optional.empty();
    }

    /**
     * {@code listener} hears, on the simulation thread (so it never waits), the sound frames the circuit's sound parts
     * make while the simulation runs, and in reverse while it plays backwards
     * ({@link SimulationThread#setSoundListener}).
     * Replaces the one set before; {@link #stopHearing} removes it.
     */
    public void setSoundListener(Consumer<Map<String, int[]>> listener) {
        simulation.setSoundListener(listener);
    }

    /** Nobody hears the sound parts any more: what they make is dropped. */
    public void stopHearing() {
        simulation.setSoundListener(frames -> { });
    }

    /**
     * A click on an interactive part while simulating: an input event at the current time (also while paused, as a
     * step). On a Switch it is also an edit of its «Valor» (decided 2026-10-28), so Propiedades, the file and the
     * simulation agree: one undo step for a run of clicks on that switch ({@link SetSwitchValueCommand}).
     *
     * <p>Inside a component (a body place) it is a live input of the context instance only: never an edit of the
     * definition, nothing for «Sin valores» (spec §6.4).
     */
    public void interact(ElementId componentId) {
        if (body != null) {
            if (!showsNoValues()) {
                simulationAtRest().interact(flatId(componentId));
            }
            return;
        }
        SimulationThread atRest = simulationAtRest();
        Optional<SwitchClick> click = switchClick(componentId, value -> Optional.of(SwitchValues.toggled(value)));
        atRest.interact(componentId.value());
        click.ifPresent(this::record);
    }

    /** Clicks bit {@code bit} of a multi-bit Switch: an input event like {@link #interact}, and an edit of «Valor». */
    public void interactBit(ElementId componentId, int bit) {
        if (body != null) {
            if (!showsNoValues()) {
                simulationAtRest().interactBit(flatId(componentId), bit);
            }
            return;
        }
        SimulationThread atRest = simulationAtRest();
        Optional<SwitchClick> click = switchClick(componentId, value -> SwitchValues.withBitFlipped(value, bit));
        atRest.interactBit(componentId.value(), bit);
        click.ifPresent(this::record);
    }

    /** What a click on a switch leaves: its new value and the «Valor» text that stores it. */
    private record SwitchClick(ElementId componentId, Value value, Optional<String> text) {
    }

    /**
     * What {@code click} does to {@code componentId} if it is a switch, worked out before the click is queued: the
     * simulation may publish the clicked value at any moment after that, and the click must start from the value
     * before it.
     */
    private Optional<SwitchClick> switchClick(ElementId componentId, Function<Value, Optional<Value>> click) {
        Optional<Component> clicked = document.component(componentId)
                .filter(component -> component.typeId().equals(StandardComponentTypes.SWITCH));
        if (clicked.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Object> parameters = registry.typeOf(clicked.get()).resolveParameters(clicked.get().parameters());
        return click.apply(valueBeforeClick(componentId, parameters))
                .map(after -> new SwitchClick(componentId, after, SwitchValues.textFor(after, parameters)));
    }

    /**
     * Writes the clicked value into the switch's «Valor», unless it is the one stored already (the simulation had
     * another value, from a truth-table row tried in the circuit or the AI's test): then there is nothing to undo. The
     * simulation already has the click (queued just before), so handing it the edit's value fires nothing.
     */
    private void record(SwitchClick click) {
        expectPublished(click.componentId(), click.value());
        Object stored = document.component(click.componentId())
                .map(component -> registry.typeOf(component).resolveParameters(component.parameters())
                        .get(StandardComponentTypes.VALUE))
                .orElse(null);
        click.text().filter(text -> !text.equals(stored))
                .ifPresent(text -> execute(SetSwitchValueCommand.click(click.componentId(), text)));
    }

    /** Switch {@code componentId} will show {@code value} once the requests queued so far are published. */
    private void expectPublished(ElementId componentId, Value value) {
        unpublishedValues.put(componentId, value);
        simulation.published().thenRun(() -> unpublishedValues.remove(componentId, value));
    }

    /**
     * A change of the document gave switches another «Valor» (a click, its undo or redo: {@code liveValuesOnly}; or,
     * for a switch still waiting to show a value, a value typed in Propiedades): the simulation is handed that one, so
     * a click before it is published starts from it (review I-4). A removed switch is forgotten.
     */
    private void followStoredSwitchValues(DocumentChange change, boolean liveValuesOnly) {
        for (ElementId id : change.removed()) {
            unpublishedValues.remove(id);
        }
        for (ElementId id : change.changed()) {
            if (!liveValuesOnly && !unpublishedValues.containsKey(id)) {
                continue;
            }
            document.component(id).filter(component -> component.typeId().equals(StandardComponentTypes.SWITCH))
                    .map(component -> SwitchValues.valueOf(registry.typeOf(component)
                            .resolveParameters(component.parameters())))
                    .ifPresentOrElse(value -> expectPublished(id, value), () -> unpublishedValues.remove(id));
        }
    }

    /**
     * The value the switch has for a click: the one it was last given while the simulation has not shown it yet, else
     * the one the simulation shows (a truth-table row tried in the circuit sets it without an edit), else its «Valor».
     */
    private Value valueBeforeClick(ElementId componentId, Map<String, Object> parameters) {
        Value stored = SwitchValues.valueOf(parameters);
        Value pending = unpublishedValues.get(componentId);
        if (pending != null) {
            return pending;
        }
        if (playbackFollower.shownSnapshot().componentState(componentId.value())
                instanceof VisibleState.SwitchState live && live.value().width() == stored.width()) {
            return live.value();
        }
        return stored;
    }

    /**
     * «Restaurar contenido inicial»: queues a request putting the RAM {@code componentId} back to its initial
     * contents without restarting the rest of the simulation. Not a document change, no undo step.
     */
    public void restoreMemory(ElementId componentId) {
        if (!showsNoValues()) {
            simulationAtRest().restoreMemory(flatId(componentId));
        }
    }

    /**
     * The words the memory {@code componentId} holds now in the simulation (for «Volcar» and the editor's live grid):
     * completed on the simulation thread, empty when the engine has no such memory. Never wait for it on the EDT.
     */
    public CompletableFuture<Optional<MemoryContents>> requestMemoryContents(ElementId componentId) {
        if (showsNoValues()) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        return simulation.requestMemoryContents(flatId(componentId));
    }

    /**
     * What the Terminal {@code componentId} shows now, for a reader that is not its window (the AI): completed on the
     * simulation thread, empty when the engine has no such Terminal. Never wait for it on the EDT.
     */
    public CompletableFuture<Optional<TerminalReading>> requestTerminal(ElementId componentId, int historyLines,
                                                                        int byteCount) {
        if (showsNoValues()) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        return simulation.requestTerminalReading(flatId(componentId), historyLines, byteCount);
    }

    /** How many bytes the typing queue of {@code componentId} (a Teclado) holds now; empty without such a queue. */
    public CompletableFuture<OptionalInt> requestTypingQueueSize(ElementId componentId) {
        if (showsNoValues()) {
            return CompletableFuture.completedFuture(OptionalInt.empty());
        }
        return simulation.requestTypingQueueSize(flatId(componentId));
    }

    /**
     * Sets switches or input pins of the live simulation (M6.1-C: a truth-table row tried in the circuit): unlike a
     * click on a switch, not a document change and no undo step; the saved values are untouched.
     */
    public void setInputs(Map<ElementId, Value> values) {
        if (showsNoValues()) {
            return;
        }
        Map<String, Value> byId = new HashMap<>();
        values.forEach((componentId, value) -> byId.put(flatId(componentId), value));
        simulationAtRest().setInputs(byId);
        if (body == null) {
            values.forEach(this::expectPublishedIfSwitch);
        }
    }

    /** {@link #expectPublished} when {@code componentId} is a switch of the width of {@code value}. */
    private void expectPublishedIfSwitch(ElementId componentId, Value value) {
        document.component(componentId)
                .filter(component -> component.typeId().equals(StandardComponentTypes.SWITCH))
                .filter(component -> SwitchValues.valueOf(registry.typeOf(component)
                        .resolveParameters(component.parameters())).width() == value.width())
                .ifPresent(component -> expectPublished(componentId, value));
    }

    /**
     * M7: a value typed into a bus input pin. Like a click it is queued to the simulation thread (never applied from
     * here); unlike a click on a switch, not a document change, no undo step, kept by «Reiniciar»; the saved initial
     * value stays.
     */
    public void setInputValue(ElementId componentId, Value value) {
        if (!showsNoValues()) {
            simulationAtRest().setInputs(Map.of(flatId(componentId), value));
        }
    }

    /**
     * Push button {@code componentId} is held down: the simulation thread makes it drive 1. Not an edit (no undo step,
     * not modified, the file keeps no value for it) and never applied from here. Every press is let go by
     * {@link #releaseButton}, and by {@link #releaseButtons} when the simulation stops.
     */
    public void pressButton(ElementId componentId) {
        if (!showsNoValues()) {
            circuit().pressButtonAt(flatId(componentId));
        }
    }

    private void pressButtonAt(String flatId) {
        heldButtons.add(flatId);
        simulationAtRest().pressButton(flatId);
    }

    /** Push button {@code componentId} is let go: it drives 0 again. Nothing happens for one that is not held. */
    public void releaseButton(ElementId componentId) {
        if (!showsNoValues()) {
            circuit().releaseButtonAt(flatId(componentId));
        }
    }

    private void releaseButtonAt(String flatId) {
        if (heldButtons.remove(flatId)) {
            simulationAtRest().releaseButton(flatId);
        }
    }

    /**
     * {@code hand} (the mouse of a pane, the keys of a window) holds button {@code button} of «Control de juego»
     * {@code componentId}, with whatever the other hands hold of it. Like {@link #pressButton}, never an edit, and let
     * go by {@link #releaseButtons} too.
     */
    public void pressGamePad(ElementId componentId, Object hand, int button) {
        if (!showsNoValues()) {
            circuit().heldGamePads.press(flatId(componentId), hand, button);
        }
    }

    /** {@code hand} lets go of button {@code button}; nothing happens when it does not hold it. */
    public void releaseGamePad(Object hand, int button) {
        circuit().heldGamePads.release(hand, button);
    }

    /** {@code hand} lets go of every button it holds. */
    public void releaseGamePads(Object hand) {
        circuit().heldGamePads.releaseAll(hand);
    }

    /** Every hand lets go of «Control de juego» {@code componentId} (Esc). */
    public void releaseWholeGamePad(ElementId componentId) {
        circuit().heldGamePads.releasePad(flatId(componentId));
    }

    /**
     * Bytes typed into the part simulated as {@code componentId} (a Teclado with the keyboard captured): queued to the
     * simulation thread like a click, also while paused (as a step). Not an edit (no undo step, not modified).
     * Completes off the EDT with how many bytes the part took; never wait for it on the EDT.
     */
    public CompletableFuture<Integer> typeBytes(String componentId, byte[] bytes) {
        if (showsNoValues()) {
            return CompletableFuture.completedFuture(0);
        }
        return simulationAtRest().typeBytes(flatId(componentId), bytes);
    }

    /**
     * A pasted text, one array per character, typed into {@code componentId} in order until the part refuses one (its
     * queue is full); completes with how many characters it took. Like {@link #typeBytes}, not an edit.
     */
    public CompletableFuture<Integer> typeCharacters(String componentId, List<byte[]> characters) {
        if (showsNoValues()) {
            return CompletableFuture.completedFuture(0);
        }
        return simulationAtRest().typeCharacters(flatId(componentId), characters);
    }

    /** An edit of the typed text {@code componentId} has not read yet (its arrows, Inicio, Fin, Supr); not an edit. */
    public void editTyping(String componentId, TypingEdit edit) {
        if (!showsNoValues()) {
            simulationAtRest().editTyping(flatId(componentId), edit);
        }
    }

    /** Lets go every push button and «Control de juego» still held (the simulation pauses or restarts). */
    public void releaseButtons() {
        OpenDocument main = circuit();
        List.copyOf(main.heldButtons).forEach(main::releaseButtonAt);
        main.heldGamePads.releaseEverything();
    }

    /** Iniciar: runs the simulation. */
    public void resume() {
        if (body != null) {
            body.parent.resume();
            return;
        }
        simulationAtRest().resume();
    }

    /** Pausar: a push button held now is let go first, so the paused circuit does not keep it pressed. */
    public void pause() {
        if (body != null) {
            body.parent.pause();
            return;
        }
        releaseButtons();
        simulationAtRest().pause();
    }

    /**
     * The user's «Pausar» (the button, its key, F5, the status bar's run state): {@link #pause()} that also counts, so
     * a search can tell that it was stopped by the user and not by the AI or the drag of the waveforms.
     */
    public void pauseByUser() {
        if (body != null) {
            body.parent.pauseByUser();
            return;
        }
        userPauses.incrementAndGet();
        pause();
    }

    /**
     * Holds the circuit's simulation while nothing has a reason to run it, or lets it go on
     * ({@link SimulationThread#setHeld}): neither a pause nor an edit. What is held down by the mouse or the keys is
     * let go first, as {@link #pause()} does. A body place's holds its circuit.
     */
    public void setHeld(boolean held) {
        if (body != null) {
            body.parent.setHeld(held);
            return;
        }
        if (held) {
            releaseButtons();
        }
        this.held = held;
        simulation.setHeld(held);
    }

    /** Whether the circuit is held ({@link #setHeld}). EDT only. */
    public boolean isHeld() {
        return body != null ? body.parent.isHeld() : held;
    }

    /** How many times the user paused ({@link #pauseByUser()}); only ever grows. Any thread. */
    public long userPauses() {
        return body != null ? body.parent.userPauses() : userPauses.get();
    }

    public void step(long duration) {
        simulationAtRest().step(duration);
    }

    /** The units per real millisecond the simulation achieves lately, 0 while paused (the status bar shows it). */
    public double achievedSpeed() {
        return simulation.achievedUnitsPerMillisecond();
    }

    /** The speed chosen for this circuit, the one saved with it (the engine reaches it a moment after a change). */
    public double simulationSpeed() {
        return body != null ? body.parent.simulationSpeed() : document.simulationSpeed();
    }

    /**
     * «Sonido continuo» wanted or not (the hearing says it on the EDT: the circuit is on screen and a sound part has
     * its switch on and can be heard). Turning it off forgets a speed picked by hand, so the next time it is on it
     * holds again.
     */
    public void wantSteadySound(boolean wanted) {
        if (body != null) {
            body.parent.wantSteadySound(wanted);
            return;
        }
        if (wanted == steadySoundWanted) {
            return;
        }
        steadySoundWanted = wanted;
        if (!wanted) {
            steadySoundSetAside = false;
        }
        applySteadySound();
    }

    /** Whether «Sonido continuo» holds the speed now: wanted and not set aside by a speed picked by hand. */
    public boolean steadySoundOn() {
        OpenDocument circuit = circuit();
        return circuit.steadySoundWanted && !circuit.steadySoundSetAside;
    }

    /** Whether the user picked a speed by hand while «Sonido continuo» was wanted. */
    public boolean steadySoundSetAside() {
        OpenDocument circuit = circuit();
        return circuit.steadySoundWanted && circuit.steadySoundSetAside;
    }

    /** The share of real speed held now ({@link SimulationThread#steadySoundShare()}); empty while off. */
    public OptionalDouble steadySoundShare() {
        return steadySoundOn() ? circuit().simulation.steadySoundShare() : OptionalDouble.empty();
    }

    /** The sound's reserve runs short: the steady share goes a step down. Any thread. */
    public void soundReserveShort() {
        circuit().simulation.soundReserveShort();
    }

    /** {@code listener} hears, on the EDT, each change of «Sonido continuo»: on, off, set aside or a new share. */
    public void addSteadySoundListener(Runnable listener) {
        circuit().steadySoundListeners.add(listener);
    }

    public void removeSteadySoundListener(Runnable listener) {
        circuit().steadySoundListeners.remove(listener);
    }

    private void applySteadySound() {
        simulation.setSteadySound(steadySoundWanted && !steadySoundSetAside);
        fireSteadySound();
    }

    private void fireSteadySound() {
        steadySoundListeners.fire(Runnable::run);
    }

    /** Told after the circuit's speed changes by a choice, an undo or a redo (the speed selector follows it). */
    public void addSpeedListener(Runnable listener) {
        circuit().speedListeners.add(listener);
    }

    public void removeSpeedListener(Runnable listener) {
        circuit().speedListeners.remove(listener);
    }

    /** The history moved (an edit, an undo or a redo): the speed, the change count and the content version follow. */
    private void historyChanged(History changed) {
        followSpeed();
        followHistoryLimits();
        changeCount++;
        Command top = changed.undoCommand().orElse(null);
        if (top != topOfHistory) {
            topOfHistory = top;
            if (!changedOnlySwitchValues(changed)) {
                contentVersion++;
            }
        }
        fireChanged();
    }

    /** Puts the engine on the document's speed when an undo step (execute, undo, redo) changed it. */
    private void followSpeed() {
        double speed = document.simulationSpeed();
        if (speed != engineSpeedRequested) {
            engineSpeedRequested = speed;
            simulation.setSpeed(speed);
            speedListeners.fire(Runnable::run);
        }
    }

    /** The speed the simulation thread is running at now (for tests and diagnostics). */
    public double engineSpeed() {
        return simulation.speed();
    }

    /**
     * Chooses the simulation speed: one undo step of the circuit (a body tab's choice goes to its parent circuit),
     * saved with the file. The same speed again does nothing.
     */
    public void setSpeed(double unitsPerMillisecond) {
        if (body != null) {
            body.parent.setSpeed(unitsPerMillisecond);
            return;
        }
        if (steadySoundWanted && !steadySoundSetAside && unitsPerMillisecond != document.simulationSpeed()) {
            steadySoundSetAside = true;
            applySteadySound();
        }
        SetSimulationSpeedCommand.changing(document, unitsPerMillisecond).ifPresent(this::execute);
    }

    /** Session option, off by default and not saved: pause the simulation when a new short circuit appears. */
    public boolean pauseOnShortCircuit() {
        return circuit().pauseOnShortCircuit;
    }

    public void setPauseOnShortCircuit(boolean enabled) {
        if (body != null) {
            body.parent.setPauseOnShortCircuit(enabled);
            return;
        }
        pauseOnShortCircuit = enabled;
        simulation.setPauseOnShortCircuit(enabled);
    }

    /**
     * The latest published values. A body place shows its document's seen from inside the context instance
     * ({@link SnapshotRemap}), with its own netlist's token while both netlists are current; for «Sin valores» no
     * values and a token that never matches (nothing shows a value).
     */
    public SimulationSnapshot latestSnapshot() {
        SimulationSnapshot latest = simulation.latestSnapshot();
        if (body == null) {
            return latest;
        }
        Optional<String> path = contextPath;
        long token = path.isEmpty() || latest.token() != body.parent.netlistToken()
                ? NO_VALUES_TOKEN : netlistToken();
        Remapped cached = remapped;
        if (cached == null || !cached.isFor(latest, path, token)) {
            cached = new Remapped(latest, path, token,
                    SnapshotRemap.withToken(SnapshotRemap.under(latest, path), token));
            remapped = cached;
        }
        return cached.result();
    }

    /**
     * Why a part last paused this document's simulation (a Terminal received its «Detener al recibir» text); empty
     * before the first and after «Reiniciar». Read it after {@link #latestSnapshot()}: it is written first.
     */
    public Optional<PauseNotice> latestPauseNotice() {
        if (body != null) {
            return body.parent.latestPauseNotice();
        }
        return simulation.latestPauseNotice().map(this::withPartName);
    }

    /**
     * {@code notice} with the name of the part that asked first in its arguments, as the bundle texts of part pauses
     * expect it ({@code {0}}): core does not know labels. The name is the label of the component placed on the circuit
     * (the user component that holds a nested part), else its type's name, else the simulated id. A notice of no part
     * (the engine stopped at one of its limits) is returned as it is.
     */
    public PauseNotice withPartName(PauseNotice notice) {
        if (!notice.fromPart()) {
            return notice; // the engine's own limit: its text names no part
        }
        String name = document.component(new ElementId(InstancePath.topLevel(notice.componentId())))
                .map(component -> component.label().isBlank() ? Messages.componentName(component.typeId(),
                        component.parameters()) : component.label())
                .orElse(notice.componentId());
        List<String> arguments = new ArrayList<>();
        arguments.add(name);
        arguments.addAll(notice.arguments());
        return new PauseNotice(notice.componentId(), notice.messageKey(), arguments, notice.time(), notice.sequence());
    }

    /**
     * Completes with the snapshot published once every simulation request made so far (edits, clicks, typed values,
     * pause, «Avanzar», «Reiniciar», …) has been applied, with the step, next event time and pending components
     * published with it. For tests: a known state to wait for instead of polling. Never block the EDT on it.
     */
    public CompletableFuture<SimulationSnapshot> simulationPublished() {
        return simulation.published();
    }

    /** The recorded waveforms of this document's channels (spec §3.3); safe to read from any thread. */
    public WaveformSnapshot latestWaveforms() {
        return simulation.latestWaveforms();
    }

    /** «Limpiar trazas»: drops the recorded events and keeps the channels. */
    public void clearWaveforms() {
        simulationAtRest().clearWaveforms();
    }

    /**
     * What the «Mapa de memoria» shows (spec §6): {@link #latestMemoryMap()} answers this request from now on; empty
     * stops the frames. One request per document: the last one set wins.
     */
    public void setMemoryMapRequest(Optional<MemoryMapRequest> request) {
        if (showsNoValues()) {
            return;
        }
        simulation.setMemoryMapRequest(request.map(asked -> new MemoryMapRequest(flatId(asked.componentId()),
                asked.firstAddress(), asked.wordsPerCell(), asked.cells())));
    }

    /** The latest memory map frame (at most every 16 ms); safe to read from any thread. */
    public Optional<MemoryMapFrame> latestMemoryMap() {
        Optional<MemoryMapFrame> latest = simulation.latestMemoryMap();
        if (body == null) {
            return latest;
        }
        if (showsNoValues()) {
            return Optional.empty();
        }
        String prefix = contextPath.get() + InstancePath.SEPARATOR;
        return latest.filter(frame -> frame.request().componentId().startsWith(prefix))
                .map(frame -> insideBody(frame, prefix));
    }

    /** {@code frame} as the body's own: its component id without the {@code prefix} of the instance's path. */
    private static MemoryMapFrame insideBody(MemoryMapFrame frame, String prefix) {
        MemoryMapRequest asked = frame.request();
        return new MemoryMapFrame(new MemoryMapRequest(asked.componentId().substring(prefix.length()),
                asked.firstAddress(), asked.wordsPerCell(), asked.cells()), frame.reads(), frame.writes(),
                frame.values(), frame.recent(), frame.time(), frame.wordsPerCounter());
    }

    /**
     * What a reader of the Terminal {@link TerminalRequest#componentId()} (its window, its saved output) wants
     * (spec §9): {@link #latestTerminalFrame(String)} answers this request whenever that screen changes. One request
     * per Terminal: the last one set for it wins, the other Terminals keep theirs.
     */
    public void setTerminalRequest(TerminalRequest request) {
        if (!showsNoValues()) {
            simulation.setTerminalRequest(new TerminalRequest(flatId(request.componentId()), request.historyLines(),
                    request.bytesSince()));
        }
    }

    /** Stops the frames of the Terminal {@code componentId}. */
    public void removeTerminalRequest(String componentId) {
        if (!showsNoValues()) {
            simulation.removeTerminalRequest(flatId(componentId));
        }
    }

    /** The latest frame of the Terminal {@code componentId} (at most every 16 ms); safe from any thread. */
    public Optional<TerminalWindowFrame> latestTerminalFrame(String componentId) {
        if (showsNoValues()) {
            return Optional.empty();
        }
        return simulation.latestTerminalFrame(flatId(componentId));
    }

    /**
     * The reader of {@code componentId} has the bytes up to {@code sequence} of screen {@code owner} in its byte log
     * {@code byteEpoch}.
     */
    public void acknowledgeTerminalBytes(String componentId, long owner, long byteEpoch, long sequence) {
        if (!showsNoValues()) {
            simulation.acknowledgeTerminalBytes(flatId(componentId), owner, byteEpoch, sequence);
        }
    }

    /**
     * «Limpiar» on the Terminal {@code componentId}: queues a request clearing its screen and history as CLR does.
     * Not a document change, no undo step.
     */
    public void clearTerminal(ElementId componentId) {
        if (!showsNoValues()) {
            simulationAtRest().clearTerminal(flatId(componentId));
        }
    }

    /**
     * «Releer la ROM de caracteres» on the Terminal {@code componentId}: queues a request that makes it forget the
     * glyphs it read and read the codes on its screen again. Not a document change, no undo step.
     */
    public void rereadTerminalGlyphs(ElementId componentId) {
        if (!showsNoValues()) {
            simulationAtRest().rereadTerminalGlyphs(flatId(componentId));
        }
    }

    /**
     * The name of the last tunnel entrada placed or renamed in this document during this session, which a new salida
     * proposes (spec §2); empty until there is one.
     */
    public Optional<String> lastTunnelEntranceName() {
        return Optional.ofNullable(lastTunnelEntranceName);
    }

    public void rememberTunnelEntranceName(String name) {
        lastTunnelEntranceName = Objects.requireNonNull(name);
    }

    /** «Avanzar al próximo evento» (M6.1-B): ignored while the simulation runs. */
    public void advanceToNextEvent() {
        simulationAtRest().advanceToNextEvent();
    }

    /**
     * «Avanzar al próximo flanco de reloj» ({@link ClockEdgeMode#ANY}: half a cycle) or «Avanzar un ciclo de reloj»
     * ({@link ClockEdgeMode#FALLING}): ignored while the simulation runs.
     */
    public void advanceToNextClockEdge(ClockEdgeMode mode) {
        simulationAtRest().advanceToNextClockEdge(mode);
    }

    /**
     * «Avanzar hasta que cambie» / «Retroceder hasta que cambie» (spec 2026-12-16-hasta-que-cambie-un-cable): ignored
     * while the simulation runs or searches ({@link SimulationThread#searchNetChange}); going back lets go of the held
     * push buttons first, as every rewind does.
     */
    public void searchNetChange(ChangeRequest request) {
        if (request.backward()) {
            releaseButtons();
        }
        simulationAtRest().searchNetChange(request);
    }

    /** Stops the search {@code request} asked for, and no other ({@link SimulationThread#stopNetChangeSearch}). */
    public void stopNetChangeSearch(ChangeRequest request) {
        simulation.stopNetChangeSearch(request);
    }

    /** How the last search for a net's change ended, whoever asked; empty before the first and after «Reiniciar». */
    public Optional<NetChangeReport> latestNetChange() {
        return simulation.latestNetChange();
    }

    /** The search for a net's change that goes on and how far it is; empty while there is none. */
    public Optional<NetChangeProgress> netChangeProgress() {
        return simulation.netChangeProgress();
    }

    /**
     * Switches the history of «volver atrás» on or off (spec 2026-12-14-volver-atras-design §1, §4.7): one history per
     * circuit, shared by its views and body places, never sharing its memory with another circuit's.
     * {@code preferenceLimits} are Preferencias' memory limit and photo interval; the circuit's own settings
     * ({@link #historyOverride()}) take their place when it has them. The switch listeners hear it when it really
     * switches; new limits alone reach only a history that is on.
     */
    public void setHistory(boolean enabled, HistoryLimits preferenceLimits) {
        Objects.requireNonNull(preferenceLimits, "preferenceLimits");
        if (body != null) {
            body.parent.setHistory(enabled, preferenceLimits);
            return;
        }
        this.preferenceLimits = preferenceLimits;
        HistoryLimits limits = limitsInForce();
        if (enabled == keepsHistory && (!enabled || limits.equals(historyLimits))) {
            return;
        }
        boolean switched = enabled != keepsHistory;
        keepsHistory = enabled;
        historyLimits = limits;
        simulationAtRest().setHistory(enabled, limits);
        if (switched) {
            historySwitchListeners.fire(Runnable::run);
        }
    }

    private HistoryLimits limitsInForce() {
        return document.historyOverride().map(HistoryOverride::limits).orElse(preferenceLimits);
    }

    /** Whether this circuit keeps a history to go back in; off until someone (the user, the AI) switches it on. */
    public boolean keepsHistory() {
        return circuit().keepsHistory;
    }

    /**
     * The memory limit or the photo interval changed (Preferencias ▸ Simulación): a circuit keeping history that
     * follows the preferences takes them, keeping what it holds (a smaller limit drops its oldest steps); one with
     * settings of its own keeps them, and one with the history off takes the preferences when switched on.
     */
    public void setHistoryLimits(HistoryLimits preferenceLimits) {
        if (keepsHistory()) {
            setHistory(true, preferenceLimits);
        }
    }

    /** The limits in force for this circuit's history (the next one, with it off), as last handed to the engine. */
    public HistoryLimits historyLimits() {
        return circuit().historyLimits;
    }

    /**
     * The history settings this circuit keeps of its own instead of Preferencias' (Propiedades ▸ «Historia para
     * volver atrás»); empty when it follows the preferences. A body tab shows its circuit's: only the open
     * circuit's settings count, never a definition's.
     */
    public Optional<HistoryOverride> historyOverride() {
        return circuit().document.historyOverride();
    }

    /**
     * Gives the circuit its own history settings, or takes it back to the preferences' (empty): one undo step of the
     * circuit (a body tab's choice goes to its circuit). It does not clear the history nor count as an edit for it,
     * and the simulation is not restarted: a history that is on takes the new limits as the preferences' own change
     * does (a smaller memory limit drops its oldest steps).
     */
    public void setHistoryOverride(Optional<HistoryOverride> override) {
        if (body != null) {
            body.parent.setHistoryOverride(override);
            return;
        }
        SetHistoryOverrideCommand.changing(document, override).ifPresent(this::execute);
    }

    /** Puts the history on the limits in force after an undo step (execute, undo, redo) changed the circuit's own. */
    private void followHistoryLimits() {
        if (keepsHistory) {
            setHistory(true, preferenceLimits);
        } else {
            historyLimits = limitsInForce();
        }
    }

    /** Hears every switching of {@link #keepsHistory()} on or off, by any view or by the AI; EDT. */
    public void addHistorySwitchListener(Runnable listener) {
        circuit().historySwitchListeners.add(listener);
    }

    public void removeHistorySwitchListener(Runnable listener) {
        circuit().historySwitchListeners.remove(listener);
    }

    /** For tests: views must remove the history-switch listeners they add when disposed. */
    public int historySwitchListenerCount() {
        return circuit().historySwitchListeners.size();
    }

    /** What the history keeps and where the simulation is in it, as last published; safe from any thread. */
    public HistorySummary latestHistory() {
        return simulation.latestHistory();
    }

    /** The last clearing of the history, or discarding of its future, that lost something; empty before the first. */
    public Optional<HistoryNotice> latestHistoryNotice() {
        return simulation.latestHistoryNotice();
    }

    /**
     * «Retroceder al evento anterior», «… al flanco anterior», «… un ciclo de reloj» (spec §1, §4.4): like the ▶
     * steps, ignored while the simulation runs (a rewind never pauses it by itself); lets go of the held
     * push buttons, then goes back. The switches the rewind gives another «Valor» follow in the document, with no undo
     * step.
     */
    public void rewind(RewindKind kind) {
        releaseButtons();
        simulationAtRest().rewind(kind);
    }

    /**
     * «Reproducir hacia atrás»: the circuit's saved history plays backwards at the simulation's speed, like a film,
     * down to its oldest step (where it stops by itself). It lets go of the held push buttons; «Pausar»,
     * «Iniciar», an edit or touching an input stop it at the instant shown. Meanwhile the document follows the
     * switches' values shown, as after a rewind. Nothing happens with the history off or at its oldest step.
     */
    public void playBackward() {
        if (body != null) {
            body.parent.playBackward();
            return;
        }
        releaseButtons();
        playbackFollower.play();
    }

    /**
     * Takes the simulation to {@code time} in its saved history, limited to what it keeps ({@link
     * SimulationThread#goToTime}): «arrastrar las ondas». The first call of a travel pauses it as «Pausar» does (a run,
     * a playback, the held push buttons); the next ones only ask for another time, so the ones waiting join into the
     * newest. A body place takes its circuit there. Nothing happens, not even the pause, with the history off.
     * {@link #endTravel()} says that no more are coming.
     */
    public void goToTime(long time) {
        if (body != null) {
            body.parent.goToTime(time);
            return;
        }
        if (!keepsHistory) {
            return;
        }
        if (!travelling) {
            travelling = true;
            pause(); // once: asked between two travels it would keep them from joining
        }
        simulationAtRest().goToTime(time);
    }

    /** The travel of {@link #goToTime} ended: the next one pauses again, and what made this one quick is forgotten. */
    public void endTravel() {
        OpenDocument main = circuit();
        main.travelling = false;
        main.simulation.releaseKeptStates();
    }

    /** Whether the history is playing backwards, as of the latest published snapshot; safe from any thread. */
    public boolean playingBackward() {
        return simulation.playingBackward();
    }

    /** Grows each time a playback backwards stopped by itself at the oldest saved step (the status bar says it). */
    public long oldestReachedSequence() {
        return simulation.oldestReachedSequence();
    }

    /** Up to {@code count} rewinds of {@code kind}, for the AI; refused while running. Says how many ran. */
    public CompletableFuture<RewindReport> rewindWithin(RewindKind kind, int count, long eventBudget) {
        return simulation.rewindWithin(kind, count, eventBudget);
    }

    /** What the history keeps once the requests made so far ran, for the AI. Never wait for it on the EDT. */
    public CompletableFuture<HistorySummary> requestHistorySummary() {
        return simulation.requestHistorySummary();
    }

    /**
     * The simulation, for a request of the user that moves or changes it: a playback backwards stops first, at the
     * instant the document shows. Only the requests that read, the speed and the AI's steps, refused while it plays, go
     * to {@link #simulation} directly.
     */
    private SimulationThread simulationAtRest() {
        playbackFollower.stop();
        return simulation;
    }

    /** The switches' values of an instant «Reproducir hacia atrás» shows, into the document. */
    private void followPlayback(Map<String, Map<String, Object>> parametersById) {
        followingPlayback = true;
        try {
            followRewoundLiveValues(parametersById);
        } finally {
            followingPlayback = false;
        }
    }

    /** From the simulation thread: the document follows the rewound live values on the EDT. */
    private void followRewoundLiveValuesLater(Map<String, Map<String, Object>> parametersById) {
        SwingUtilities.invokeLater(() -> followRewoundLiveValues(parametersById));
    }

    /**
     * Writes the live values a rewind gave back (a Switch's «Valor» from before a click) into the document as live
     * values only (spec §4.10): no undo step and no recompile, so the canvas, Propiedades and a later save agree with
     * the rewound simulation. They are never handed back to the simulation, which holds them already: a write-back
     * reaching the EDT after the next rewind ran (F4 held down, or the AI's several rewinds) would otherwise be taken
     * as an input the user never made and discard the saved future. Only the live-value parameters are taken: a
     * cosmetic edit made since stays.
     */
    void followRewoundLiveValues(Map<String, Map<String, Object>> parametersById) {
        if (closed) {
            return;
        }
        followingRewind = true;
        try {
            document.changeLiveValues(() -> parametersById.forEach(this::takeRewoundLiveValues));
        } finally {
            followingRewind = false;
        }
    }

    private void takeRewoundLiveValues(String componentId, Map<String, Object> rewound) {
        document.component(new ElementId(componentId))
                .ifPresent(component -> takeRewoundLiveValues(component, rewound));
    }

    private void takeRewoundLiveValues(Component component, Map<String, Object> rewound) {
        Map<String, Object> parameters = new HashMap<>(component.parameters());
        registry.typeOf(component).liveValueParameters(rewound).keySet()
                .forEach(name -> copyRawValue(rewound, parameters, name));
        if (!parameters.equals(component.parameters())) {
            document.replace(component.withParameters(Map.copyOf(parameters)));
        }
    }

    /** {@code name}'s raw value from {@code source} into {@code target}; absent there (the default), absent here. */
    private static void copyRawValue(Map<String, Object> source, Map<String, Object> target, String name) {
        if (source.containsKey(name)) {
            target.put(name, source.get(name));
        } else {
            target.remove(name);
        }
    }

    /** True when the circuit has a clock, also inside a user component; follows every edit (M6.1-B). */
    public boolean hasClock() {
        return circuit().hasClock;
    }

    /**
     * «Reiniciar» (M6.1-B): the simulation starts again at time 0 — flip-flops at Q = 0, clocks from their start,
     * waveforms cleared — with every switch where it is now. Not a document change (no undo step, not "modified");
     * running or paused stays as it was. A push button held now is let go first.
     */
    public void restart() {
        if (body != null) {
            body.parent.restart();
            return;
        }
        releaseButtons();
        try {
            FlatCircuit circuit = flattener.flatten(document, netlist);
            simulationAtRest().restart(circuit, channelsFor(circuit));
        } catch (RuntimeException exception) {
            LOGGER.error("Could not restart the simulation of {}", displayName(), exception);
            simulation.reportFailure(exception);
        }
    }

    /**
     * The last «Avanzar», «Retroceder» or click on a switch since the simulation last ran (empty while it runs); safe
     * to read from any thread.
     */
    public Optional<StepReport> latestStep() {
        return simulation.latestStep();
    }

    /**
     * The next pending event time as of the latest snapshot (empty: the circuit is stable); read after the snapshot.
     */
    public OptionalLong latestNextEventTime() {
        return simulation.latestNextEventTime();
    }

    /** The components (flat ids) with an event at the next event time; empty while running (M6.1-B). */
    public Set<String> latestPendingComponents() {
        Set<String> pending = simulation.latestPendingComponents();
        if (body == null) {
            return pending;
        }
        if (showsNoValues()) {
            return Set.of();
        }
        String prefix = contextPath.get() + InstancePath.SEPARATOR;
        Set<String> inside = new LinkedHashSet<>();
        pending.stream().filter(id -> id.startsWith(prefix)).forEach(id -> inside.add(id.substring(prefix.length())));
        return Collections.unmodifiableSet(inside);
    }

    // --- IA.1: simulation requests with an event budget and one receipt each (SimulationThread, A§7) ---

    /**
     * Sets inputs in order, each reported accepted or rejected, within {@code eventBudget} events: the AI testing the
     * circuit, simulation only like a truth-table row tried in it (not a document change, no undo step). EDT only.
     */
    public CompletableFuture<RequestReport> setInputsWithin(List<InputAssignment> inputs, long eventBudget) {
        if (body != null) {
            return body.parent.setInputsWithin(showsNoValues() ? List.of() : inputs.stream()
                    .map(input -> new InputAssignment(flatId(input.componentId()), input.value())).toList(),
                    eventBudget);
        }
        CompletableFuture<RequestReport> report = simulationAtRest().setInputsWithin(inputs, eventBudget);
        // an input of a piece's body (a place of the AI, «c5/c2») is not a switch of this circuit: nothing to expect
        inputs.stream().filter(input -> !input.componentId().contains(InstancePath.SEPARATOR))
                .forEach(input -> expectPublishedIfSwitch(new ElementId(input.componentId()), input.value()));
        return report;
    }

    /**
     * Up to {@code count} searches for {@code request}'s net to change within {@code eventBudget} events, for the AI;
     * refused while running. Says how the last ended and how many found a change.
     */
    public CompletableFuture<NetChangeRun> searchNetChangeWithin(NetChangeRequest request, int count,
                                                                 long eventBudget) {
        return simulation.searchNetChangeWithin(request, count, eventBudget);
    }

    /** {@code count} «Avanzar» within {@code eventBudget} events; refused while running. */
    public CompletableFuture<RequestReport> advanceToNextEventWithin(int count, long eventBudget) {
        return simulation.advanceToNextEventWithin(count, eventBudget);
    }

    /** {@code count} edge steps of {@code mode} within {@code eventBudget} events; refused while running. */
    public CompletableFuture<RequestReport> advanceToNextClockEdgeWithin(ClockEdgeMode mode, int count,
                                                                        long eventBudget) {
        return simulation.advanceToNextClockEdgeWithin(mode, count, eventBudget);
    }

    /** «Avanzar N t» within {@code eventBudget} events; refused while running. */
    public CompletableFuture<RequestReport> stepWithin(long duration, long eventBudget) {
        return simulation.stepWithin(duration, eventBudget);
    }

    /**
     * {@link #restart()} within {@code eventBudget} events. A circuit that cannot be flattened fails the future (and,
     * as for the user, pauses the simulation with the failure).
     */
    public CompletableFuture<RequestReport> restartWithin(long eventBudget) {
        if (body != null) {
            return body.parent.restartWithin(eventBudget);
        }
        releaseButtons();
        try {
            FlatCircuit circuit = flattener.flatten(document, netlist);
            return simulationAtRest().restartWithin(circuit, channelsFor(circuit), eventBudget);
        } catch (RuntimeException exception) {
            LOGGER.error("Could not restart the simulation of {}", displayName(), exception);
            simulation.reportFailure(exception);
            return CompletableFuture.failedFuture(exception);
        }
    }

    /** A receipt of the simulation once every request made so far has run (nothing runs). */
    public CompletableFuture<RequestReport> simulationReport() {
        return simulation.report();
    }

    /** Probe id → top-level net id for the probes that resolve in the current netlist; the others are absent. */
    public Map<String, String> probeNets() {
        return body == null ? probeNets : Map.of();
    }

    /**
     * The document as format v2 text: what {@link #save} writes and what autosave copies, so the two never differ.
     * EDT only.
     *
     * @throws IllegalStateException when the document cannot be written (an instance whose definition is missing)
     */
    public String serialized() {
        if (body != null) {
            return body.parent.serialized();
        }
        return serializedFor(Optional.ofNullable(path));
    }

    /**
     * As {@link #serialized()}, each definition written as {@code definitions} gives it (the document is not touched):
     * a recovery copy writes a machine's test draft's tests in (fix round 2 of hito 4). EDT only.
     */
    public String serializedWith(UnaryOperator<ComponentDefinition> definitions) {
        if (body != null) {
            return body.parent.serializedWith(definitions);
        }
        return new CircuitFormat(registry).write(document, MemoryLinkPaths.relativeLinks(Optional.ofNullable(path)),
                definitions);
    }

    /** The format v2 text of the document saved as {@code target}: memory links relative to its folder. */
    private String serializedFor(Optional<Path> target) {
        return new CircuitFormat(registry).write(document, MemoryLinkPaths.relativeLinks(target));
    }

    /**
     * Writes format v2 atomically (temporary file + move); on failure, a read-only target included, nothing changes. A
     * document that could not be reopened (an instance whose definition is missing) fails with an IOException before
     * anything is written.
     */
    public void save(Path target) throws IOException {
        if (body != null) {
            body.parent.save(target);
            return;
        }
        Path absolute = target.toAbsolutePath();
        String previousName = document.name();
        if (previousName.isBlank()) {
            // A circuit without a name of its own (a new one) takes its file's on the first save; Guardar como never
            // renames one that has it. Not an edit: the name is part of what this save writes, not an undo step.
            document.setName(fileStem(absolute));
        }
        String content;
        try {
            content = serializedFor(Optional.of(absolute));
        } catch (IllegalStateException exception) {
            document.setName(previousName);
            throw new IOException(exception.getMessage(), exception);
        }
        try {
            if (Files.exists(absolute) && !Files.isWritable(absolute)) {
                // M2 ruling: saving over a read-only file fails (with an error dialog), it does not replace it
                throw new AccessDeniedException(absolute.toString(), null, "the file is read-only");
            }
            AtomicFiles.writeString(absolute, content);
        } catch (IOException exception) {
            // On failure nothing changes, the name taken for this save included.
            document.setName(previousName);
            throw exception;
        }
        path = absolute;
        backingFile = FileNames.normalized(absolute);
        importedFromVsim1 = false;
        history.markSaved();
    }

    public void addChangeListener(Runnable listener) {
        changeListeners.add(listener);
    }

    public void removeChangeListener(Runnable listener) {
        changeListeners.remove(listener);
    }

    /** For tests: views and extensions must remove the change listeners they add when disposed. */
    public int changeListenerCount() {
        return changeListeners.size();
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        if (body == null) {
            simulation.close();
            return;
        }
        body.parent.removeChangeListener(body.parentListener);
        body.parent.releaseWorkingCopy(body.workingCopy);
    }

    /** One body place less on {@code workingCopy}; the last one drops it (a new place starts a fresh copy). */
    private void releaseWorkingCopy(BodyWorkingCopy workingCopy) {
        if (workingCopy.release()) {
            workingCopies.remove(workingCopy.definitionId(), workingCopy);
        }
    }

    /**
     * A document listener: a change of switch values only (a click, its undo or redo;
     * {@link CircuitDocument#changeLiveValues}) keeps the netlist, the flattened circuit and their token and only hands
     * the new values to the running switches, so wires never lose their colour for a snapshot and a click stays cheap
     * on a big circuit (decided 2026-10-28); any other change recompiles.
     */
    private void documentChanged(DocumentChange change) {
        boolean liveValuesOnly = document.structureRevision() == netlistToken;
        if (liveValuesOnly) {
            if (!followingRewind) {
                handOverLiveValues(change);
            }
        } else {
            synchronize();
        }
        if (!followingPlayback) {
            followStoredSwitchValues(change, liveValuesOnly);
        }
    }

    /** The changed components' parameters to the simulation, whose switches drive the values they do not yet. */
    private void handOverLiveValues(DocumentChange change) {
        Map<String, Map<String, Object>> parameters = new LinkedHashMap<>();
        for (ElementId id : change.changed()) {
            document.component(id).ifPresent(component -> parameters.put(id.value(), component.parameters()));
        }
        if (!parameters.isEmpty()) {
            simulationAtRest().takeLiveValues(parameters);
        }
    }

    /**
     * Recompiles and republishes the circuit. It runs as a document listener while a command is being applied, so it
     * never throws: a failure (for example sub-circuits nested too deep) pauses the simulation and shows up as the
     * snapshot's failure, and the command still reaches the undo history.
     */
    private void synchronize() {
        try {
            netlistCompiled = false;
            netlist = compiler.compile(document);
            netlistToken = document.structureRevision();
            netlistCompiled = true;
            forgetReconnectedPins();
            // One request with the circuit, so no tick runs between the new circuit and its channels (spec §3.4).
            FlatCircuit circuit = flattener.flatten(document, netlist);
            connectivityProblems = circuit.connectivityProblems();
            hasClock = circuit.components().stream()
                    .anyMatch(component -> component.type().id().equals(StandardComponentTypes.CLOCK));
            simulationAtRest().update(circuit, channelsFor(circuit));
            heldGamePads.follow(circuit);
        } catch (RuntimeException exception) {
            LOGGER.error("Could not prepare {} for simulation", displayName(), exception);
            probeNets = Map.of();
            machineChannels = Map.of();
            machineCopiesLeftOut = false;
            hasClock = false;
            connectivityProblems = List.of();
            if (netlistToken != document.structureRevision()) {
                netlist = Netlist.EMPTY;
                netlistToken = document.structureRevision();
            }
            simulation.reportFailure(exception);
        }
    }

    /**
     * The channels for the simulation of {@code circuit}: the probes' ({@link #updateProbeNets()}) and every machine
     * copy's ({@link MachineChannels}), which are kept for later probe changes.
     */
    private Map<String, String> channelsFor(FlatCircuit circuit) {
        Map<String, String> channels = new LinkedHashMap<>();
        for (MachineChannels.MachineChannel channel : MachineChannels.of(circuit)) {
            channels.put(channel.channelId(), channel.netId());
        }
        machineChannels = Collections.unmodifiableMap(channels);
        machineCopiesLeftOut = circuit.components().stream()
                .filter(component -> StateMachineTypes.machineOf(component.type()).isPresent())
                .anyMatch(component -> !channels.containsKey(MachineChannels.stateChannelId(component.id())));
        return simulationChannels();
    }

    /**
     * Whether this circuit records the channels of the machine copy at flat path {@code path}: false only for a copy
     * left out past {@link MachineChannels#MAXIMUM_CHANNELS}.
     */
    public boolean recordsMachineCopy(String path) {
        return !machineCopiesLeftOut || machineChannels.containsKey(MachineChannels.stateChannelId(path));
    }

    /** The probes' channels, freshly resolved, and the machine channels of the last flattened circuit. */
    private Map<String, String> simulationChannels() {
        Map<String, String> channels = updateProbeNets();
        channels.putAll(machineChannels);
        return channels;
    }

    /**
     * Resolves the probes against the current netlist into {@link #probeNets()} and returns the channels for the
     * simulation: every probe, an unresolved one with an empty net id, so its channel records a gap and keeps its
     * history until it resolves again.
     */
    private Map<String, String> updateProbeNets() {
        List<Probe> probes = document.probes();
        Map<String, String> resolved = ProbeResolver.resolve(probes, document, netlist);
        probeNets = resolved;
        Map<String, String> channels = new LinkedHashMap<>();
        for (Probe probe : probes) {
            channels.put(probe.id(), resolved.getOrDefault(probe.id(), ""));
        }
        return channels;
    }

    private void fireChanged() {
        changeListeners.forEach(Runnable::run);
    }
}
