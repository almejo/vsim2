package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.GameBoyCartridgeBehavior;
import cl.almejo.vsim.core.component.standard.GameBoyCoreBehavior;
import cl.almejo.vsim.core.component.standard.GameBoySoundBehavior;
import cl.almejo.vsim.core.component.standard.GameBoySystemBehavior;
import cl.almejo.vsim.core.component.standard.GameBoyVideoBehavior;
import cl.almejo.vsim.core.component.standard.MemoryBehavior;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.TerminalBehavior;
import cl.almejo.vsim.core.component.standard.TerminalScreenPart;
import cl.almejo.vsim.core.netlist.Netlist;
import cl.almejo.vsim.core.simulation.history.EngineState;
import cl.almejo.vsim.core.simulation.history.HistoryClearReason;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.terminal.TypingEdit;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.core.waveform.WaveformSnapshot;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.LongConsumer;

/**
 * Event-driven simulator. Single-threaded: call it only from one thread
 * (see {@link SimulationThread}). State of unchanged components survives {@link #update}.
 */
public final class SimulationEngine {

    private final Scheduler scheduler = new Scheduler();
    private Map<String, ComponentInstance> instances = new LinkedHashMap<>();
    /** The parts that make sound frames, in {@link #instances}' order; empty for most circuits. */
    private List<ComponentInstance> soundInstances = List.of();
    private Map<String, RuntimeNet> nets = new LinkedHashMap<>();
    private long revision;
    private long token;
    private final WaveformRecorder recorder = new WaveformRecorder();
    private int waveformRebinds;
    /** Alias id → the root net that carries it (FlatNet#aliases), rebuilt with the nets. */
    private Map<String, RuntimeNet> aliasRoots = Map.of();
    /** The wiring problems of the tunnels of the circuit last applied (FlatCircuit#tunnelProblems). */
    private List<TunnelProblem> tunnelProblems = List.of();
    private List<ConnectivityProblem> connectivityProblems = List.of();

    /** At most this many events run in one {@link #advanceToNextEvent()} (a zero-delay loop never lets time move). */
    public static final int STEP_EVENT_BUDGET = 100_000;

    /** At most this many event times run in one {@link #advanceToNextClockEdge(ClockEdgeMode)}. */
    public static final int CLOCK_EDGE_TIME_BUDGET = 1_000_000;
    /**
     * The {@link PauseNotice} message of an edge step refused because a clock's net has another driver, so it cannot
     * show the clock's edges (SIM-4); its first argument is the clock's name, which the UI adds.
     */
    public static final String CLOCK_EDGE_SHORTED_MESSAGE = "clock.edge.shorted";
    /** As {@link #CLOCK_EDGE_SHORTED_MESSAGE}, for a clock whose net has another width (it never shows a 0 or a 1). */
    public static final String CLOCK_EDGE_OTHER_WIDTH_MESSAGE = "clock.edge.otherWidth";
    /**
     * The {@link PauseNotice} message (of no part) of an edge step that ran {@link #CLOCK_EDGE_TIME_BUDGET} event times
     * without reaching the edge it looks for: it stops where it got, said by the notice's time.
     */
    public static final String CLOCK_EDGE_NOT_REACHED_MESSAGE = "clock.edge.notReached";
    /** Ids (with aliases) of the nets that changed since tracking started; null while not tracking (M6.1-B). */
    private Set<String> changedNets;
    /** The pause a part asked for and {@link #takePauseRequest()} did not take yet; null when none. */
    private PauseNotice pendingPause;
    /** How many pause requests were kept so far (never reset): the sequence of the next notice. */
    private long pauseRequests;
    /** Told of every input once it applied; null when nobody listens. */
    private InputListener inputListener;
    /** The history of «volver atrás»; null while it is off, which then costs nothing. */
    private EngineHistory history;
    /** The history's memory limit, last set by {@link #setHistoryEnabled}. */
    private long historyLimitBytes;
    /** Events between two photos of the history ({@link #setEventsPerPhoto}). */
    private int eventsPerPhoto = EngineHistory.EVENTS_PER_PHOTO;
    /** Why the history was last cleared, until {@link #takeHistoryCleared()} takes it; null when not. */
    private HistoryClearReason historyCleared;
    /** Whether an input discarded the future after a rewind, until {@link #takeFutureDiscarded()} takes it. */
    private boolean futureDiscarded;
    /** The parts of the inputs repeated going forward, until {@link #takeLiveValuesReplayed()} takes them. */
    private final Set<String> replayedForward = new LinkedHashSet<>();

    Scheduler scheduler() {
        return scheduler;
    }

    public long now() {
        return scheduler.now();
    }

    public long revision() {
        return revision;
    }

    /** How many events ran so far, for whoever needs to know whether anything happened since a moment. */
    long eventsRun() {
        return scheduler.eventsRun();
    }

    /** The waveforms forget what was recorded after now (a discarded future), showing the nets as they are now. */
    void discardRecordedFuture() {
        recorder.discardAfter(now(), nets.values());
    }

    WaveformRecorder recorder() {
        return recorder;
    }

    /**
     * Replaces the simulated circuit, keeping the state of unchanged components.
     * An invalid circuit throws IllegalArgumentException and leaves the engine untouched. With the history of «volver
     * atrás» on, an update the simulation does not see (the same parts, wiring and state: a note moved, a label
     * renamed) keeps it; any other clears it (spec 2026-12-14-volver-atras-design §4.6), as a memory edit when only
     * memories were rebuilt.
     */
    public void update(FlatCircuit circuit) {
        validate(circuit);
        if (history == null) {
            replaceCircuit(circuit);
            return;
        }
        Map<String, ComponentInstance> instancesBefore = instances;
        Map<String, List<FlatPinRef>> wiringBefore = wiring();
        long eventsBefore = eventsRun();
        boolean liveValuesHandedOver;
        try {
            liveValuesHandedOver = replaceCircuit(circuit);
        } catch (RuntimeException exception) {
            clearHistory(HistoryClearReason.EDIT);
            throw exception;
        }
        CircuitChange change = new CircuitChange(instancesBefore, instances, wiringBefore.equals(wiring()),
                eventsRun() != eventsBefore || liveValuesHandedOver);
        change.clearReason().ifPresent(this::clearHistoryAfterAnEdit);
    }

    /** Which pins each net joins, by net id: what an edit must keep for the history to stay valid. */
    private Map<String, List<FlatPinRef>> wiring() {
        Map<String, List<FlatPinRef>> wiring = new HashMap<>();
        for (RuntimeNet net : nets.values()) {
            wiring.put(net.id, net.pins.stream().map(pin -> new FlatPinRef(pin.instance.id, pin.index)).toList());
        }
        return wiring;
    }

    /**
     * {@link #update(FlatCircuit)} once the circuit is valid.
     *
     * @return whether a Switch's new live value was handed over (it ran events no input log holds)
     */
    private boolean replaceCircuit(FlatCircuit circuit) {
        Map<String, ComponentInstance> nextInstances = new LinkedHashMap<>();
        List<ComponentInstance> created = new ArrayList<>();
        Map<ComponentInstance, FlatComponent> newLiveValues = new LinkedHashMap<>();
        for (FlatComponent component : circuit.components()) {
            ComponentInstance existing = instances.get(component.id());
            if (existing != null && existing.matches(component)) {
                nextInstances.put(component.id(), existing);
                if (existing.hasOtherLiveValue(component)) {
                    newLiveValues.put(existing, component);
                }
            } else {
                ComponentInstance instance = new ComponentInstance(this, component);
                if (existing != null && existing.canHandOverTo(instance)) {
                    instance.behavior.adoptStateFrom(existing.behavior);
                }
                nextInstances.put(component.id(), instance);
                created.add(instance);
            }
        }
        for (ComponentInstance previous : instances.values()) {
            if (nextInstances.get(previous.id) != previous) {
                previous.removed = true;
            }
        }
        instances = nextInstances;
        soundInstances = instances.values().stream().filter(instance -> instance.behavior.makesSound()).toList();
        try {
            rewireAndInitialize(circuit, created);
        } catch (RuntimeException exception) {
            created.forEach(instance -> instance.initializationFailed = true);
            throw exception;
        } finally {
            // The nets may have been replaced even when initialization failed: the traces follow the live ones.
            rebindWaveforms();
        }
        handOverLiveValues(newLiveValues);
        token = circuit.token();
        tunnelProblems = circuit.tunnelProblems();
        connectivityProblems = circuit.connectivityProblems();
        revision++;
        return !newLiveValues.isEmpty();
    }

    /**
     * A Switch whose «Valor» changed keeps running and drives the new value now, like a click (an undo of a click, a
     * value typed in Propiedades); one that drives it already, because the click reached the engine first, fires
     * nothing.
     */
    private void handOverLiveValues(Map<ComponentInstance, FlatComponent> newLiveValues) {
        if (newLiveValues.isEmpty()) {
            return;
        }
        newLiveValues.forEach(ComponentInstance::takeLiveValue);
        scheduler.runUntil(now());
    }

    /**
     * Replaces the circuit and sets the waveform channels with a single rebind (as {@link #update(FlatCircuit)} then
     * {@link #setProbes}, which would rebind twice). The channels are bound even when the circuit is rejected.
     */
    public void update(FlatCircuit circuit, Map<String, String> channels) {
        recorder.setChannels(channels, nets.values(), now());
        int before = waveformRebinds;
        try {
            update(circuit);
        } finally {
            if (waveformRebinds == before) {
                rebind();
            }
        }
    }

    /**
     * Makes input component {@code componentId} (a switch, a push button or an input pin) drive {@code value} and
     * applies the zero-delay effects now, like {@link #interact}. Used by the truth-table evaluator (M6.1-C) on its own
     * engines.
     * An unknown id, a component that is not an input or a value of another width throws IllegalArgumentException.
     */
    public void setInput(String componentId, Value value) {
        apply(new SimulationInput.SetInput(componentId, value));
    }

    private void applySetInput(String componentId, Value value) {
        ComponentInstance instance = instances.get(componentId);
        if (instance == null) {
            throw new IllegalArgumentException("no component " + componentId);
        }
        if (!instance.behavior.setValue(instance, value)) {
            throw new IllegalArgumentException(componentId + " (" + instance.type.id() + ") is not an input");
        }
        scheduler.runUntil(now());
    }

    /**
     * «Reiniciar» (M6.1-B): simulates {@code circuit} from scratch at time 0 — every component new (flip-flops at
     * Q = 0, clocks from their start), no event left from before, the waveforms cleared and started again at t = 0 —
     * except that every switch and input pin keeps the value it has now ({@link Behavior#setValue}); a push button
     * starts released. The channels are bound as in {@link #update(FlatCircuit, Map)}. A circuit rejected by validation
     * throws IllegalArgumentException and leaves the engine untouched; a failure while initializing the components
     * leaves it reset (time 0, switches not restored).
     */
    public void restart(FlatCircuit circuit, Map<String, String> channels) {
        validate(circuit);
        EngineHistory kept = history;
        if (kept != null) {
            kept.stop();
            history = null;
        }
        try {
            restartCircuit(circuit, channels);
        } finally {
            if (kept != null) {
                history = kept;
                clearHistory(HistoryClearReason.RESTART);
            }
        }
    }

    /** {@link #restart} once the circuit is valid, with the history (if on) set aside. */
    private void restartCircuit(FlatCircuit circuit, Map<String, String> channels) {
        Map<String, Value> inputs = new LinkedHashMap<>();
        for (ComponentInstance instance : instances.values()) {
            if (instance.behavior.keepsValueOnRestart()
                    && instance.behavior.visibleState() instanceof VisibleState.SwitchState state) {
                inputs.put(instance.id, state.value());
            }
            instance.removed = true;
        }
        instances = new LinkedHashMap<>();
        soundInstances = List.of();
        nets = new LinkedHashMap<>();
        aliasRoots = Map.of();
        scheduler.reset();
        pendingPause = null;
        recorder.clear();
        update(circuit, channels);
        inputs.forEach(this::restoreSwitchValue);
        scheduler.runUntil(now());
        // the traces start at t = 0 with the switches already in place
        recorder.clear();
        rebind();
    }

    /** Puts a switch back at the value it had before a restart, when it still exists with the same width. */
    private void restoreSwitchValue(String id, Value value) {
        ComponentInstance instance = instances.get(id);
        if (instance != null && instance.behavior.visibleState() instanceof VisibleState.SwitchState state
                && state.value().width() == value.width()) {
            instance.behavior.setValue(instance, value);
        }
    }

    private void rebindWaveforms() {
        if (recorder.hasChannels()) {
            rebind();
        }
    }

    private void rebind() {
        recorder.rebind(this::netWithId, nets.values(), now());
        waveformRebinds++;
    }

    /** For tests: how many times the waveform channels were attached to the nets again. */
    int waveformRebinds() {
        return waveformRebinds;
    }

    private void rewireAndInitialize(FlatCircuit circuit, List<ComponentInstance> created) {
        for (ComponentInstance instance : instances.values()) {
            for (PinState pin : instance.pins) {
                pin.net = null;
            }
        }

        Map<String, RuntimeNet> previousNets = nets;
        Map<String, RuntimeNet> nextNets = new LinkedHashMap<>();
        Map<String, RuntimeNet> nextAliases = new HashMap<>();
        for (FlatNet flatNet : circuit.nets()) {
            RuntimeNet net = new RuntimeNet(flatNet.id(), flatNet.width(), flatNet.widthMismatch());
            net.aliases = flatNet.aliases();
            for (String alias : flatNet.aliases()) {
                nextAliases.put(alias, net);
            }
            RuntimeNet previous = previousNets.get(flatNet.id());
            if (previous != null) {
                net.conflictSince = previous.conflictSince;
            }
            for (FlatPinRef reference : flatNet.pins()) {
                ComponentInstance instance = instances.get(reference.componentId());
                PinState pin = instance.pins[reference.pinIndex()];
                pin.net = net;
                net.add(pin);
            }
            nextNets.put(net.id, net);
        }
        addPrivateNets(nextNets);
        nets = nextNets;
        aliasRoots = nextAliases;
        nets.values().forEach(net -> net.resolve(now()));
        initializeCreated(created);
        // Apply zero-delay drives due now (initial values of new components) before notifying inputs,
        // so replacing a component never exposes a transient Z to its neighbours.
        scheduler.runUntil(now());
        nets.values().forEach(this::deliver);
    }

    /** A net of its own for each pin the netlist leaves unconnected, so every pin has one. */
    private void addPrivateNets(Map<String, RuntimeNet> nextNets) {
        for (ComponentInstance instance : instances.values()) {
            for (PinState pin : instance.pins) {
                if (pin.net == null) {
                    RuntimeNet privateNet = new RuntimeNet(Netlist.privateNetId(instance.id, pin.index),
                            pin.spec.width(), false);
                    pin.net = privateNet;
                    privateNet.add(pin);
                    nextNets.put(privateNet.id, privateNet);
                }
            }
        }
    }

    private void initializeCreated(List<ComponentInstance> created) {
        for (ComponentInstance instance : created) {
            for (PinState pin : instance.pins) {
                pin.lastSeen = instance.input(pin.index);
            }
            instance.behavior.initialize(instance);
        }
    }

    private static void validate(FlatCircuit circuit) {
        Map<String, FlatComponent> componentsById = new HashMap<>();
        for (FlatComponent component : circuit.components()) {
            if (componentsById.putIfAbsent(component.id(), component) != null) {
                throw new IllegalArgumentException("duplicate component id " + component.id());
            }
        }
        for (FlatNet net : circuit.nets()) {
            for (FlatPinRef reference : net.pins()) {
                FlatComponent component = componentsById.get(reference.componentId());
                if (component == null) {
                    throw new IllegalArgumentException("net " + net.id() + " references unknown component "
                            + reference.componentId());
                }
                if (reference.pinIndex() < 0 || reference.pinIndex() >= component.type().pinCount()) {
                    throw new IllegalArgumentException("net " + net.id() + " references pin " + reference.pinIndex()
                            + " of " + component.id() + ", which has " + component.type().pinCount() + " pins");
                }
            }
        }
    }

    public void runUntil(long time) {
        scheduler.runUntil(time);
    }

    /**
     * The time of the earliest pending event, empty when the circuit is stable. Used by «Avanzar» (M6.1-B) and by the
     * truth-table evaluator (M6.1-C) to run one simulation time at a time with {@link #runUntil(long)}.
     */
    public OptionalLong nextEventTime() {
        return scheduler.nextEventTime();
    }

    /** Runs {@code duration} units on; the time stops at {@code Long.MAX_VALUE} rather than wrap. */
    public void advance(long duration) {
        runUntil(Scheduler.later(now(), duration));
    }

    /**
     * {@link #advance} that stops once every event of the time at which a part asked to pause
     * ({@link #requestPause}) ran, leaving the time there; what the running simulation uses, so it pauses like at a
     * breakpoint. A request that waits from before stops it before the next time.
     *
     * @return true when a pause request stopped it before {@code duration}
     */
    public boolean advanceUntilPause(long duration) {
        return !scheduler.runUntilHalted(Scheduler.later(now(), duration));
    }

    /**
     * {@link #advanceUntilPause} at «Máxima» (SIM-2): the time jumps to the next pending event, runs the events of the
     * {@code duration} units that start there and stays at the last one run; with nothing pending it does not move,
     * like Logisim's time, which only jumps to events.
     *
     * @return true when a pause request stopped it
     */
    public boolean advanceThroughEventsUntilPause(long duration) {
        if (duration < 1) {
            throw new IllegalArgumentException("the duration must be positive: " + duration);
        }
        OptionalLong next = nextEventTime();
        long until = next.isEmpty() ? now() : Scheduler.later(Math.max(now(), next.getAsLong()), duration - 1);
        return !scheduler.runEventsUntilHalted(until);
    }

    /**
     * Component {@code componentId} asks to pause ({@link cl.almejo.vsim.core.component.BehaviorContext#requestPause}).
     * Kept until {@link #takePauseRequest()}; while one waits, later ones are dropped.
     */
    void requestPause(String componentId, String messageKey, List<String> arguments) {
        if (pendingPause != null || (history != null && history.rebuilding())) {
            return;
        }
        pauseRequests++;
        pendingPause = new PauseNotice(componentId, messageKey, arguments, now(), pauseRequests);
        scheduler.requestHalt();
    }

    /** The pause asked for (by a part, or of no part at a limit) that nobody took yet, left in place. */
    Optional<PauseNotice> pendingPause() {
        return Optional.ofNullable(pendingPause);
    }

    /** The pause a part asked for and nobody took yet; taking it lets {@link #advanceUntilPause} run on. */
    public Optional<PauseNotice> takePauseRequest() {
        Optional<PauseNotice> taken = Optional.ofNullable(pendingPause);
        pendingPause = null;
        scheduler.clearHalt();
        return taken;
    }

    public void interact(String componentId) {
        apply(new SimulationInput.Interact(componentId));
    }

    private void applyInteract(String componentId) {
        ComponentInstance instance = instances.get(componentId);
        if (instance != null && instance.behavior.isInteractive()) {
            instance.behavior.interact(instance);
            // Apply zero-delay effects now so a paused simulation shows a consistent picture.
            scheduler.runUntil(now());
        }
    }

    /** Clicks bit {@code bit} of a multi-bit switch ({@link Behavior#interactBit}); applies its effects now. */
    public void interactBit(String componentId, int bit) {
        apply(new SimulationInput.InteractBit(componentId, bit));
    }

    private void applyInteractBit(String componentId, int bit) {
        ComponentInstance instance = instances.get(componentId);
        if (instance != null && instance.behavior.isInteractive()) {
            instance.behavior.interactBit(instance, bit);
            scheduler.runUntil(now());
        }
    }

    /**
     * Bytes typed into component {@code componentId} (a Teclado, {@link Behavior#acceptBytes}) at the current time; its
     * zero-delay effects apply now, like {@link #interact}. Returns how many bytes it took: 0 for an unknown id or a
     * component that does not take typing.
     */
    public int typeBytes(String componentId, byte[] bytes) {
        return apply(new SimulationInput.TypeBytes(componentId, bytes)).taken();
    }

    private int applyTypeBytes(String componentId, byte[] bytes) {
        ComponentInstance instance = instances.get(componentId);
        if (instance == null || !instance.behavior.acceptsTyping()) {
            return 0;
        }
        int accepted = instance.behavior.acceptBytes(instance, bytes.clone());
        scheduler.runUntil(now());
        return accepted;
    }

    /**
     * Typed characters (each one's bytes) into component {@code componentId}, in order, stopping at the first one it
     * does not take whole (a paste into a queue that fills up): returns how many characters it took. A character it
     * took only in part counts as not taken.
     */
    public int typeCharacters(String componentId, List<byte[]> characters) {
        return apply(new SimulationInput.TypeCharacters(componentId, characters)).taken();
    }

    private int applyTypeCharacters(String componentId, List<byte[]> characters) {
        int taken = 0;
        for (byte[] character : characters) {
            if (applyTypeBytes(componentId, character) < character.length) {
                break;
            }
            taken++;
        }
        return taken;
    }

    /**
     * An edit of the not-yet-read typed text of component {@code componentId} ({@link Behavior#editTyping}); its
     * zero-delay effects apply now. An unknown id or a component that does not take typing changes nothing.
     */
    public void editTyping(String componentId, TypingEdit edit) {
        apply(new SimulationInput.EditTyping(componentId, edit));
    }

    private void applyEditTyping(String componentId, TypingEdit edit) {
        Objects.requireNonNull(edit, "edit");
        ComponentInstance instance = instances.get(componentId);
        if (instance != null && instance.behavior.acceptsTyping()) {
            instance.behavior.editTyping(instance, edit);
            scheduler.runUntil(now());
        }
    }

    /**
     * «Restaurar contenido inicial»: component {@code componentId} (a RAM) goes back to its initial contents
     * ({@link Behavior#restoreInitialState}) and its zero-delay effects apply now; the rest of the circuit and the
     * time go on. An unknown id or a component without contents changes nothing.
     */
    public void restoreInitialState(String componentId) {
        apply(new SimulationInput.RestoreMemory(componentId));
    }

    private void applyRestoreMemory(String componentId) {
        ComponentInstance instance = instances.get(componentId);
        if (instance != null) {
            instance.behavior.restoreInitialState(instance);
            scheduler.runUntil(now());
        }
    }

    /** The bytes the typing queue of the part simulated as {@code componentId} holds; empty without such a queue. */
    public OptionalInt typingQueueSize(String componentId) {
        ComponentInstance instance = instances.get(componentId);
        if (instance == null || !instance.behavior.acceptsTyping()) {
            return OptionalInt.empty();
        }
        return switch (instance.behavior.visibleState()) {
            case VisibleState.KeyboardState keyboard -> OptionalInt.of(keyboard.size());
            case VisibleState.UartState uart -> OptionalInt.of(uart.received());
            default -> OptionalInt.empty();
        };
    }

    /**
     * The Terminal screen of the part simulated as {@code componentId} (flat id): a Terminal, or a UART 16550 with its
     * integrated screen; empty when there is none or the part shows no screen.
     */
    public Optional<TerminalScreenPart> terminal(String componentId) {
        ComponentInstance instance = instances.get(componentId);
        return instance != null && instance.behavior instanceof TerminalScreenPart terminal && terminal.showsScreen()
                ? Optional.of(terminal) : Optional.empty();
    }

    /**
     * «Limpiar» on the Terminal simulated as {@code componentId}: its screen and history empty as with CLR; the time
     * and every other part go on. An unknown id or another part changes nothing. Not an edit, not a step.
     */
    public void clearTerminal(String componentId) {
        apply(new SimulationInput.ClearTerminal(componentId));
    }

    private void applyClearTerminal(String componentId) {
        terminal(componentId).ifPresent(TerminalScreenPart::clearScreen);
    }

    /**
     * «Releer la ROM de caracteres» on the Terminal simulated as {@code componentId}: it forgets its glyphs and starts
     * reading the codes on its screen again ({@link TerminalBehavior#rereadGlyphs}); its zero-delay effects apply now
     * and the reading goes on as the simulation runs. An unknown id or another part changes nothing. Not an edit.
     */
    public void rereadTerminalGlyphs(String componentId) {
        apply(new SimulationInput.RereadGlyphs(componentId));
    }

    private void applyRereadGlyphs(String componentId) {
        ComponentInstance instance = instances.get(componentId);
        if (instance != null && instance.behavior instanceof TerminalBehavior terminal) {
            terminal.rereadGlyphs(instance);
            scheduler.runUntil(now());
        }
    }

    /** The memory simulated as {@code componentId} (flat id), empty when there is none or it is not a RAM or ROM. */
    public Optional<MemoryBehavior> memory(String componentId) {
        ComponentInstance instance = instances.get(componentId);
        return instance != null && instance.behavior instanceof MemoryBehavior memory
                ? Optional.of(memory) : Optional.empty();
    }

    /**
     * «Avanzar» (M6.1-B): runs every event of the next pending time, zero-delay effects at that time included, and
     * reports the nets that changed. When nothing is pending nothing runs and the result is idle.
     *
     * @throws SimulationLimitException when more than {@link #STEP_EVENT_BUDGET} events would run at that time
     */
    public StepResult advanceToNextEvent() {
        return advanceToNextEvent(STEP_EVENT_BUDGET);
    }

    /**
     * The edge steps: runs event times, each like {@link #advanceToNextEvent()}, until one at which the output of a
     * clock (any clock, also inside a user component) changes the way {@code mode} asks — «Avanzar al próximo flanco
     * de reloj» ({@link ClockEdgeMode#ANY}): from 0 to 1 or from 1 to 0, half a cycle; «Avanzar un ciclo de reloj»
     * ({@link ClockEdgeMode#FALLING}): from 1 to 0, the edge the D flip-flops latch on — and stops right after that
     * time, so the next «Avanzar» shows the flip-flops reacting. The result goes from the time before the first one to
     * the edge time, carries the nets that changed at the edge time only and names the edge
     * ({@link ClockEdge#BOTH} when another clock changed the opposite way at that time). Without a clock nothing runs.
     * A clock whose net cannot show its edges (another driver on it, another width: SIM-4) is left out; when no clock
     * is left, nothing runs and a {@link PauseNotice} of the first clock says why
     * ({@link #CLOCK_EDGE_SHORTED_MESSAGE}, {@link #CLOCK_EDGE_OTHER_WIDTH_MESSAGE}), as it does when a short hides
     * the edge the step reached. When no such edge comes within {@link #CLOCK_EDGE_TIME_BUDGET} event times the step
     * stops where it got, with the nets of its last time, and a notice of no part says so
     * ({@link #CLOCK_EDGE_NOT_REACHED_MESSAGE}).
     *
     * @throws SimulationLimitException when one event time runs too many events ({@link #advanceToNextEvent()})
     */
    public StepResult advanceToNextClockEdge(ClockEdgeMode mode) {
        return advanceToNextClockEdge(mode, CLOCK_EDGE_TIME_BUDGET, STEP_EVENT_BUDGET);
    }

    /**
     * {@link #advanceToNextClockEdge(ClockEdgeMode)} within {@code maximumEventTimes} event times, each limited to
     * {@code maximumEventsPerTime} events.
     */
    StepResult advanceToNextClockEdge(ClockEdgeMode mode, int maximumEventTimes, int maximumEventsPerTime) {
        Objects.requireNonNull(mode, "mode");
        long fromTime = now();
        List<PinState> clocks = clockPins();
        if (clocks.isEmpty()) {
            return new StepResult(fromTime, fromTime, Set.of(), nextEventTime());
        }
        List<PinState> showingEdges = clocks.stream().filter(clock -> edgeBlocker(clock).isEmpty()).toList();
        if (showingEdges.isEmpty()) {
            return refusedEdgeStep(clocks.getFirst(), fromTime, fromTime, Set.of());
        }
        Set<String> lastChanged = Set.of();
        for (int eventTimes = 0; eventTimes < maximumEventTimes; eventTimes++) {
            List<Value> before = showingEdges.stream().map(clock -> clock.driven).toList();
            StepResult step = advanceToNextEvent(maximumEventsPerTime);
            lastChanged = step.changedNets();
            if (step.isIdle()) {
                return new StepResult(fromTime, now(), Set.of(), OptionalLong.empty());
            }
            Optional<ClockEdge> edge = edgeSince(before, showingEdges);
            if (edge.isPresent() && mode.stopsAt(edge.get())) {
                Optional<PinState> hidden = showingEdges.stream()
                        .filter(clock -> !clock.net.value.equals(clock.driven)).findFirst();
                if (hidden.isPresent()) {
                    return refusedEdgeStep(hidden.get(), fromTime, step.time(), step.changedNets());
                }
                return new StepResult(fromTime, step.time(), step.changedNets(), step.nextEventTime(), edge);
            }
        }
        // Out of budget: rolling the engine back is not cheap (no copy of its state), so the step stops where it got
        // and a notice of no part says so, with that time.
        requestPause("", CLOCK_EDGE_NOT_REACHED_MESSAGE, List.of());
        return new StepResult(fromTime, now(), lastChanged, nextEventTime());
    }

    /**
     * A {@link PauseNotice} of no part for a limit the engine reached ({@code limit}), numbered after every pause
     * request so far; the simulation thread publishes it instead of a failure.
     */
    PauseNotice limitNotice(SimulationLimitException limit) {
        pauseRequests++;
        return new PauseNotice("", limit.messageKey(), limit.arguments(), limit.time(), pauseRequests);
    }

    /**
     * The edge the clocks made since they drove {@code before}: a direct 0 → 1 rises, 1 → 0 falls. Read from what each
     * clock drives, not from its net (SIM-4), so a step always ends within a clock period.
     */
    static Optional<ClockEdge> edgeSince(List<Value> before, List<PinState> clocks) {
        boolean rose = false;
        boolean fell = false;
        for (int index = 0; index < clocks.size(); index++) {
            Value previous = before.get(index);
            Value current = clocks.get(index).driven;
            rose |= previous.equals(Value.ZERO) && current.equals(Value.ONE);
            fell |= previous.equals(Value.ONE) && current.equals(Value.ZERO);
        }
        return ClockEdge.of(rose, fell);
    }

    /** The output pins of the clocks whose net shows their edges, as an edge step uses them («volver atrás»). */
    List<PinState> clocksShowingEdges() {
        return clockPins().stream().filter(clock -> edgeBlocker(clock).isEmpty()).toList();
    }

    /** The output pins of the clocks (also nested clocks, and an unconnected clock's on its private net). */
    private List<PinState> clockPins() {
        List<PinState> clocks = new ArrayList<>();
        for (ComponentInstance instance : instances.values()) {
            if (instance.type.id().equals(StandardComponentTypes.CLOCK)) {
                clocks.add(instance.pins[0]);
            }
        }
        return clocks;
    }

    /**
     * Why the net of {@code clock} cannot show its edges, as the message of a {@link PauseNotice}: it has another
     * width (its value is never a 0 or a 1), or another pin drives it now (the two fight whenever they disagree, as a
     * Constante 1 does each time the clock goes low); empty when the net follows the clock.
     */
    private static Optional<String> edgeBlocker(PinState clock) {
        RuntimeNet net = clock.net;
        if (net.widthMismatch) {
            return Optional.of(CLOCK_EDGE_OTHER_WIDTH_MESSAGE);
        }
        boolean otherDriver = net.drivers.stream()
                .anyMatch(pin -> pin != clock && !pin.driven.isFullyHighImpedance());
        return otherDriver || net.value.conflict() ? Optional.of(CLOCK_EDGE_SHORTED_MESSAGE) : Optional.empty();
    }

    /**
     * An edge step that stops because the net of {@code clock} cannot show its edges: the time stays where the step got
     * ({@code time}; at once, where it started) and the reason goes out as a {@link PauseNotice} of the clock, which
     * the status bar and the AI's receipt say.
     */
    private StepResult refusedEdgeStep(PinState clock, long fromTime, long time, Set<String> changed) {
        String message = edgeBlocker(clock).orElse(CLOCK_EDGE_SHORTED_MESSAGE);
        requestPause(clock.instance.id, message, List.of());
        return new StepResult(fromTime, time, changed, nextEventTime());
    }

    /**
     * «Avanzar N t» while paused (M6.1-B, spec §4.4): {@link #advance(long)} that also reports every net that changed
     * anywhere in the jump. No event budget, like a running simulation.
     */
    public StepResult advanceBy(long duration) {
        long fromTime = now();
        Set<String> changed = startTracking();
        try {
            advance(duration);
        } finally {
            changedNets = null;
        }
        return new StepResult(fromTime, now(), changed, nextEventTime());
    }

    /**
     * Hands components the new {@linkplain cl.almejo.vsim.core.component.ParameterSpec#liveValue() live values} of
     * their raw parameters {@code parametersById} (a Switch's «Valor» set by a click, its undo or redo) without
     * building anything again: the circuit, its nets and its token stay, a switch drives the new value now unless it
     * drives it already (the click reached the engine first) and the zero-delay effects apply now. An id that is gone,
     * or whose parameters differ in more than live values, is skipped (only {@link #update} can apply those).
     *
     * @return whether some component shows another state after it (false: every value was driven already)
     */
    public boolean takeLiveValues(Map<String, Map<String, Object>> parametersById) {
        return apply(new SimulationInput.TakeLiveValues(parametersById)).changed();
    }

    private boolean applyTakeLiveValues(Map<String, Map<String, Object>> parametersById) {
        boolean changed = false;
        for (Map.Entry<String, Map<String, Object>> entry : parametersById.entrySet()) {
            ComponentInstance instance = instances.get(entry.getKey());
            if (instance == null || !instance.differsOnlyInLiveValues(entry.getValue())
                    || !instance.hasOtherLiveValue(entry.getValue())) {
                continue;
            }
            VisibleState before = instance.behavior.visibleState();
            instance.takeLiveValue(entry.getValue());
            changed |= !before.equals(instance.behavior.visibleState());
        }
        scheduler.runUntil(now());
        return changed;
    }

    /**
     * {@link #takeLiveValues} that also reports the nets that changed (an undo of a click while paused), as a click
     * does; empty when no component changed, so a click's own step is not covered by an empty one.
     */
    public Optional<StepResult> takeLiveValuesTracked(Map<String, Map<String, Object>> parametersById) {
        InputResult.Tracked tracked = applyTracked(new SimulationInput.TakeLiveValues(parametersById));
        return tracked.result().changed() ? Optional.of(tracked.step()) : Optional.empty();
    }

    /** {@link #interact} that also reports the nets that changed (a switch clicked while paused, M6.1-B). */
    public StepResult interactTracked(String componentId) {
        return applyTracked(new SimulationInput.Interact(componentId)).step();
    }

    /**
     * Applies one {@link SimulationInput}, the single way an input reaches the engine (the public input methods and
     * the simulation thread end here): its effects apply at the current time, zero-delay ones included, then the
     * {@linkplain #setInputListener input listener} is told. With the history on it is logged, and after a rewind it
     * first discards the saved future ({@link #takeFutureDiscarded()}), letting go the push buttons that were to be
     * released in it; live values that change nothing are neither.
     *
     * @throws IllegalArgumentException for {@link SimulationInput.SetInput} on an unknown id, a part that is not an
     *                                  input or a value of another width
     */
    public InputResult apply(SimulationInput input) {
        Objects.requireNonNull(input, "input");
        boolean logged = history != null && changesSomething(input);
        if (logged) {
            discardTheFutureFor(input);
        }
        long eventsRunBefore = scheduler.eventsRun();
        InputResult result = logged ? history.applyLogged(input, () -> applyEffect(input)) : applyEffect(input);
        if (inputListener != null) {
            inputListener.inputApplied(eventsRunBefore, input);
        }
        return result;
    }

    /** The future left behind by a rewind goes, and with it the hands on the buttons other than the one set now. */
    private void discardTheFutureFor(SimulationInput input) {
        Set<String> leftPressed = history.buttonsReleasedLater();
        history.makeWayForAnInput();
        leftPressed.remove(input.componentId());
        release(leftPressed);
    }

    /**
     * Whether {@code input} would change anything: only live values handed back as the parts already have them (the
     * document writing a rewound simulation's switches back) are known to change nothing beforehand.
     */
    private boolean changesSomething(SimulationInput input) {
        if (!(input instanceof SimulationInput.TakeLiveValues live)) {
            return true;
        }
        return live.parametersById().entrySet().stream().anyMatch(this::takesLiveValue);
    }

    private boolean takesLiveValue(Map.Entry<String, Map<String, Object>> entry) {
        ComponentInstance instance = instances.get(entry.getKey());
        return instance != null && instance.differsOnlyInLiveValues(entry.getValue())
                && instance.hasOtherLiveValue(entry.getValue());
    }

    /** What {@code input} does to the engine, logged or not: {@link #apply}'s work, and the history's replay. */
    InputResult applyEffect(SimulationInput input) {
        return switch (input) {
            case SimulationInput.Interact interact -> applied(() -> applyInteract(interact.componentId()));
            case SimulationInput.InteractBit click -> applied(() -> applyInteractBit(click.componentId(), click.bit()));
            case SimulationInput.SetInput set -> applied(() -> applySetInput(set.componentId(), set.value()));
            case SimulationInput.TakeLiveValues live ->
                    new InputResult(0, applyTakeLiveValues(live.parametersById()));
            case SimulationInput.TypeBytes typing ->
                    new InputResult(applyTypeBytes(typing.componentId(), typing.bytes()), true);
            case SimulationInput.TypeCharacters typing ->
                    new InputResult(applyTypeCharacters(typing.componentId(), typing.characters()), true);
            case SimulationInput.EditTyping edit -> applied(() -> applyEditTyping(edit.componentId(), edit.edit()));
            case SimulationInput.RestoreMemory restore -> applied(() -> applyRestoreMemory(restore.componentId()));
            case SimulationInput.ClearTerminal clear -> applied(() -> applyClearTerminal(clear.componentId()));
            case SimulationInput.RereadGlyphs reread -> applied(() -> applyRereadGlyphs(reread.componentId()));
        };
    }

    private static InputResult applied(Runnable effect) {
        effect.run();
        return InputResult.APPLIED;
    }

    /**
     * {@link #apply} that also reports the nets that changed (an input while paused is shown as a step, like a click).
     */
    public InputResult.Tracked applyTracked(SimulationInput input) {
        Set<String> changed = startTracking();
        InputResult result;
        try {
            result = apply(input);
        } finally {
            changedNets = null;
        }
        return new InputResult.Tracked(result, new StepResult(now(), now(), changed, nextEventTime()));
    }

    /**
     * Sets the {@link InputListener} told of every input {@link #apply} applied (not of a refused one); null (the
     * default) for none.
     */
    public void setInputListener(InputListener listener) {
        inputListener = listener;
    }

    /**
     * Runs {@code work} (any calls on this engine: inputs, clicks, steps, an update or a restart) allowing at most
     * {@code maximumEvents} events in all, zero-delay effects and component initialization included (IA.1, A§7: the
     * AI's requests never hang the simulation thread). When the next event would go over the budget the work stops
     * there: the engine stays at the time it reached with that event pending, and nothing is rolled back. Outside this
     * call the engine is unlimited, as for the user. A failure other than the budget reaches the caller.
     *
     * @throws IllegalArgumentException when {@code maximumEvents} is not positive
     */
    public EventBudgetRun runWithEventBudget(long maximumEvents, Runnable work) {
        if (maximumEvents <= 0) {
            throw new IllegalArgumentException("the event budget must be positive: " + maximumEvents);
        }
        long previousLimit = scheduler.eventLimit();
        long start = scheduler.eventsRun();
        scheduler.limitEvents(maximumEvents);
        if (previousLimit < scheduler.eventLimit()) {
            scheduler.restoreEventLimit(previousLimit); // a budget inside another never widens it
        }
        try {
            work.run();
            return new EventBudgetRun(scheduler.eventsRun() - start, false);
        } catch (EventBudgetExceededException exception) {
            return new EventBudgetRun(scheduler.eventsRun() - start, true);
        } finally {
            scheduler.restoreEventLimit(previousLimit);
        }
    }

    /**
     * {@link #advanceToNextEvent()} with another per-time event limit: {@link SimulationThread}'s budgeted step passes
     * {@code Integer.MAX_VALUE} so that only its budget stops a zero-delay loop.
     */
    StepResult advanceToNextEvent(int maximumEvents) {
        return advanceTo(nextEventTime(), time -> scheduler.runUntil(time, maximumEvents));
    }

    /**
     * {@link #advanceToNextEvent(int)} that stops at every instant the history tells apart: over the saved future left
     * behind by a rewind, the inputs given at a time are a step of their own ({@link EngineHistory#nextInstantTime}).
     */
    StepResult advanceToNextInstant(int maximumEvents) {
        if (history == null) {
            return advanceToNextEvent(maximumEvents);
        }
        return advanceTo(history.nextInstantTime(),
                time -> history.apart(() -> scheduler.runUntil(time, maximumEvents)));
    }

    /** Runs up to {@code next} with {@code run}, telling the nets that changed; idle when there is no such time. */
    private StepResult advanceTo(OptionalLong next, LongConsumer run) {
        long fromTime = now();
        if (next.isEmpty()) {
            return StepResult.idle(fromTime);
        }
        Set<String> changed = startTracking();
        try {
            run.accept(next.getAsLong());
        } finally {
            changedNets = null;
        }
        return new StepResult(fromTime, now(), changed, nextEventTime());
    }

    /** Whether something is left to happen going forward: an event, or an input of the saved future. */
    boolean hasNextInstant() {
        return (history == null ? nextEventTime() : history.nextInstantTime()).isPresent();
    }

    private Set<String> startTracking() {
        Set<String> changed = new LinkedHashSet<>();
        changedNets = changed;
        return changed;
    }

    /**
     * The components with an event at {@link #nextEventTime()} (M6.1-B): the gates whose output is about to change and
     * the clocks about to tick, by flat id (a nested one as {@code instance/child}). Empty when nothing is pending.
     * Walks the event queue: call it while paused.
     */
    public Set<String> pendingComponents() {
        OptionalLong next = nextEventTime();
        if (next.isEmpty()) {
            return Set.of();
        }
        Set<String> pending = new LinkedHashSet<>();
        for (ComponentInstance owner : scheduler.ownersAt(next.getAsLong())) {
            if (!owner.removed) {
                pending.add(owner.id);
            }
        }
        return Collections.unmodifiableSet(pending);
    }

    /**
     * Binds waveform channels: channel id → net id (a top-level id, an alias or a nested id; an empty or unknown id
     * records a gap). The others keep their history, even when their net id changed (spec §3.3). A channel left out
     * is parked with its history, a gap from now on, and gets it back when a channel with its id is bound again (the
     * undo of a deletion or of a removed signal); only the most recently parked are kept
     * ({@code WaveformRecorder.MAXIMUM_PARKED_CHANNELS} channels, {@code MAXIMUM_PARKED_EVENTS} events in all), and
     * «Limpiar trazas» and a restart forget them. Every channel
     * is sampled now.
     */
    public void setProbes(Map<String, String> channels) {
        recorder.setChannels(channels, nets.values(), now());
        rebind();
    }

    /** «Limpiar trazas»: drops every recorded event; each channel starts again at its current value. */
    public void clearWaveforms() {
        recorder.clear();
        rebind();
    }

    /** Grows whenever a trace or the set of channels changes. */
    public long waveformVersion() {
        return recorder.version();
    }

    public boolean hasWaveformChannels() {
        return recorder.hasChannels();
    }

    public WaveformSnapshot waveforms() {
        return recorder.snapshot(now());
    }

    /**
     * Where the CPU part {@code componentId} (flat id) is in its program; empty for an unknown id and for a part that
     * is no CPU. Simulation thread only.
     */
    public Optional<InstructionProgress> instructionProgress(String componentId) {
        ComponentInstance instance = instances.get(componentId);
        return instance == null ? Optional.empty() : instance.behavior.instructionProgress();
    }

    /**
     * The value net {@code netId} (or one of its aliases) carries now, as {@link #snapshot()} would give it, without
     * copying every net: high impedance for an unknown id.
     */
    public Value netValue(String netId) {
        RuntimeNet net = netWithId(netId);
        return net == null ? Value.HIGH_IMPEDANCE : net.value;
    }

    /** Whether {@code netId} is a net of the circuit, or an alias of one. */
    boolean hasNet(String netId) {
        return netWithId(netId) != null;
    }

    private RuntimeNet netWithId(String id) {
        RuntimeNet net = nets.get(id);
        return net != null ? net : aliasRoots.get(id);
    }

    void netChanged(RuntimeNet net) {
        if (net != null && net.resolve(now())) {
            if (!net.recorders.isEmpty()) {
                recorder.record(net, now(), scheduler.eventsRun());
            }
            if (changedNets != null) {
                changedNets.add(net.id);
                changedNets.addAll(net.aliases);
            }
            deliver(net);
        }
    }

    private void deliver(RuntimeNet net) {
        List<PinState> inputs = net.inputs;
        for (int index = 0; index < inputs.size(); index++) {
            PinState pin = inputs.get(index);
            if (pin.instance.removed || pin.net != net) {
                continue;
            }
            Value seen = net.valueFor(pin);
            Value before = pin.lastSeen;
            if (!seen.equals(before)) {
                pin.lastSeen = seen;
                if (pin.ignoredStep != null && pin.ignoredStep.isFrom(before, seen)) {
                    continue;
                }
                pin.instance.behavior.inputChanged(pin.instance, pin.index);
            }
        }
    }

    /**
     * The soft warning of a 7-segment display whose bus input and at least one bit input are both joined to a driver
     * pin (a wiring check: what the drivers drive does not matter).
     */
    private static Optional<Problem> displayBusOverride(ComponentInstance instance) {
        if (!StandardComponentTypes.isSevenSegmentsDisplay(instance.type.id())) {
            return Optional.empty();
        }
        int busPin = StandardComponentTypes.sevenSegmentsBusPin(instance.type);
        RuntimeNet bus = instance.pins[busPin].net;
        if (!hasDriver(bus)) {
            return Optional.empty();
        }
        for (int bit = 0; bit < busPin; bit++) {
            if (hasDriver(instance.pins[bit].net)) {
                return Optional.of(new DisplayBusOverride(bus.id, instance.id));
            }
        }
        return Optional.empty();
    }

    private static boolean hasDriver(RuntimeNet net) {
        return net != null && net.pins.stream().anyMatch(pin -> pin.spec.isDriver());
    }

    public SimulationSnapshot snapshot() {
        Map<String, Value> netValues = netValuesById();
        Map<String, VisibleState> states = new HashMap<>();
        for (ComponentInstance instance : instances.values()) {
            VisibleState state = instance.behavior.visibleState();
            if (!(state instanceof VisibleState.None)) {
                states.put(instance.id, state);
            }
        }
        return new SimulationSnapshot(revision, token, now(), false, netValues, states, problems(), Optional.empty());
    }

    /** The nets and the parts of the circuit, for {@link ShownValues}, in an order that stays while it does. */
    Collection<RuntimeNet> runtimeNets() {
        return nets.values();
    }

    Collection<ComponentInstance> parts() {
        return instances.values();
    }

    /** The memory map lights none of the accesses made so far: they were re-simulated to get where the engine is. */
    void forgetRecentAccesses() {
        for (ComponentInstance instance : instances.values()) {
            if (instance.behavior instanceof MemoryBehavior memory) {
                memory.accessLog().drainRecent();
            }
        }
    }

    /**
     * The sound frames the parts that make sound produced since the last call, by part id (none for a part that made
     * none); empty and free for a circuit without them. Simulation thread only.
     */
    public Map<String, int[]> takeSound() {
        if (soundInstances.isEmpty()) {
            return Map.of();
        }
        Map<String, int[]> taken = new LinkedHashMap<>();
        for (ComponentInstance instance : soundInstances) {
            int[] frames = instance.behavior.takeSoundFrames();
            if (frames.length > 0) {
                taken.put(instance.id, frames);
            }
        }
        return taken;
    }

    /** Drops the sound frames nobody takes: a step, a rewind or a search is silent. */
    void discardSound() {
        for (ComponentInstance instance : soundInstances) {
            instance.behavior.discardSoundFrames();
        }
    }

    /** Every problem of the circuit now: shorts and what is wrong in the wiring. */
    List<Problem> problems() {
        List<Problem> problems = new ArrayList<>();
        for (RuntimeNet net : nets.values()) {
            if (net.widthMismatch) {
                problems.add(new WidthMismatch(net.id, net.pins.stream()
                        .map(pin -> new FlatPinRef(pin.instance.id, pin.index))
                        .toList()));
            } else if (net.value.conflict()) {
                problems.add(new ShortCircuit(net.id, net.pins.stream()
                        .filter(pin -> pin.spec.isDriver() && !pin.driven.isFullyHighImpedance())
                        .map(pin -> new DriverRef(pin.instance.id, pin.index, pin.driven))
                        .toList(), net.conflictSince));
            }
        }
        problems.addAll(tunnelProblems);
        problems.addAll(connectivityProblems);
        for (ComponentInstance instance : instances.values()) {
            displayBusOverride(instance).ifPresent(problems::add);
            if (instance.behavior instanceof GameBoyCoreBehavior core) {
                problems.addAll(core.problems(instance.id));
            } else if (instance.behavior instanceof GameBoyVideoBehavior video) {
                problems.addAll(video.problems(instance.id));
            } else if (instance.behavior instanceof GameBoySystemBehavior system) {
                problems.addAll(system.problems(instance.id));
            } else if (instance.behavior instanceof GameBoyCartridgeBehavior cartridge) {
                problems.addAll(cartridge.problems(instance.id));
            } else if (instance.behavior instanceof GameBoySoundBehavior sound) {
                problems.addAll(sound.problems(instance.id));
            }
        }
        return problems;
    }

    /**
     * Switches the history of «volver atrás» on or off (spec 2026-12-14-volver-atras-design §1, §4.7): on, the engine
     * takes a restorable photo every so many events ({@link #setEventsPerPhoto}) and logs the inputs, keeping about
     * {@code limitBytes} (when on already, only the limit changes: a smaller one drops old steps at once); off, it
     * forgets everything ({@link HistoryClearReason#TURNED_OFF}) and costs nothing.
     */
    public void setHistoryEnabled(boolean enabled, long limitBytes) {
        if (limitBytes <= 0) {
            throw new IllegalArgumentException("the history's limit must be positive: " + limitBytes);
        }
        historyLimitBytes = limitBytes;
        if (enabled && history == null) {
            history = new EngineHistory(this, limitBytes, eventsPerPhoto);
        } else if (enabled) {
            history.setLimitBytes(limitBytes);
        } else if (history != null) {
            Set<String> leftPressed = history.buttonsReleasedLater();
            history.stop();
            history = null;
            historyCleared = HistoryClearReason.TURNED_OFF;
            release(leftPressed);
        }
    }

    /** The history of «volver atrás», for «Play hacia atrás» ({@link ReversePlayback}); empty while it is off. */
    Optional<EngineHistory> engineHistory() {
        return Optional.ofNullable(history);
    }

    /** What the history keeps and where the engine is in it, for the step bar and the ◀ actions. */
    public HistorySummary historySummary() {
        return history == null ? HistorySummary.off(historyLimitBytes) : history.summary();
    }

    /**
     * «Retroceder» (spec §3.1, §4.4, §4.5): goes back to the end of the previous time with events
     * ({@link RewindKind#EVENT}), with a clock edge ({@link RewindKind#CLOCK_EDGE}) or with a falling one
     * ({@link RewindKind#CLOCK_CYCLE}), re-simulating silently from the newest photo before it (no pause, nothing
     * recorded twice), or to the oldest saved position when no such end is kept. Going forward afterwards
     * re-simulates and replays the logged inputs; a new input discards that future. No pause is left waiting.
     *
     * @return what it did; empty with the history off, at the oldest saved position, or for an edge without a clock
     *         that shows its edges (as an edge step does nothing then)
     */
    public Optional<RewindResult> rewind(RewindKind kind) {
        return rewind(kind, 1);
    }

    /**
     * {@code count} times {@link #rewind(RewindKind)} as one: lands where the last of them would (the oldest saved
     * position when fewer are kept), re-simulating once instead of {@code count} times. For the repeats of a held key
     * that queued up while a rewind ran.
     *
     * @throws IllegalArgumentException when {@code count} is not positive
     */
    public Optional<RewindResult> rewind(RewindKind kind, int count) {
        Objects.requireNonNull(kind, "kind");
        if (count < 1) {
            throw new IllegalArgumentException("at least one rewind: " + count);
        }
        return history == null ? Optional.empty() : history.rewind(kind, count);
    }

    /**
     * Goes to {@code time} in the saved history, backward or forward («arrastrar las ondas»): the engine ends as it
     * was once everything that happened by then had, the inputs given at that very time included, and {@link #now()}
     * is that time even between two events. A time before the oldest saved one or after the newest simulated one stops
     * there; at the newest no future is left and the run goes on as if it had never gone back. Elsewhere going forward
     * and new inputs work as after a {@link #rewind}. The states kept to go quickly from one time to another stay
     * until {@link #releaseKeptStates()} or until the history loses what they are from.
     *
     * @return where it ended; empty with the history off, nothing touched
     */
    public Optional<Position> goToTime(long time) {
        return history == null ? Optional.empty() : Optional.of(history.goToTime(time));
    }

    /** Forgets the states kept by {@link #goToTime}: nobody goes from one time to another any more. */
    public void releaseKeptStates() {
        if (history != null) {
            history.keptStates().clear();
        }
    }

    /** For tests and measurements: rough bytes of the states {@link #goToTime} keeps now. */
    long keptStatesBytes() {
        return history == null ? 0 : history.keptStates().estimatedBytes();
    }

    /** Why the history was cleared since the last call (an edit, «Reiniciar», a memory edit, switched off), once. */
    public Optional<HistoryClearReason> takeHistoryCleared() {
        Optional<HistoryClearReason> taken = Optional.ofNullable(historyCleared);
        historyCleared = null;
        return taken;
    }

    /** Whether an input discarded the saved future after a rewind since the last call, said once. */
    public boolean takeFutureDiscarded() {
        boolean taken = futureDiscarded;
        futureDiscarded = false;
        return taken;
    }

    void noteFutureDiscarded() {
        futureDiscarded = true;
    }

    /**
     * The live values now of the parts whose inputs were repeated going forward after a rewind since the last call (a
     * click on a Switch gives its «Valor» again), said once, so the document follows them.
     */
    Map<String, Map<String, Object>> takeLiveValuesReplayed() {
        if (replayedForward.isEmpty()) {
            return Map.of();
        }
        Map<String, Map<String, Object>> values = new LinkedHashMap<>(liveValueParameters());
        values.keySet().retainAll(replayedForward);
        replayedForward.clear();
        return values;
    }

    void noteReplayedForward(String componentId) {
        replayedForward.add(componentId);
    }

    /**
     * The raw parameters of every part with a {@linkplain cl.almejo.vsim.core.component.ParameterSpec#liveValue() live
     * value} (a Switch's «Valor»), by id: a rewind gives them back from its photo, and the document follows them.
     */
    Map<String, Map<String, Object>> liveValueParameters() {
        Map<String, Map<String, Object>> parameters = new LinkedHashMap<>();
        for (ComponentInstance instance : instances.values()) {
            if (!instance.type.liveValueParameters(instance.parameters()).isEmpty()) {
                parameters.put(instance.id, instance.parameters());
            }
        }
        return parameters;
    }

    /** An edit while behind the head also drops the releases of the buttons pressed there: they are let go. */
    private void clearHistoryAfterAnEdit(HistoryClearReason reason) {
        Set<String> leftPressed = history.buttonsReleasedLater();
        clearHistory(reason);
        release(leftPressed);
    }

    /**
     * Lets go the push buttons and game pads whose logged release went away with a discarded future: nobody holds
     * them. A game pad lets go of all its eight buttons.
     */
    private void release(Set<String> buttons) {
        for (String button : buttons) {
            ComponentInstance instance = instances.get(button);
            if (instance != null && instance.behavior.visibleState() instanceof VisibleState.SwitchState state) {
                apply(new SimulationInput.SetInput(button, Value.of(state.value().width(), 0L)));
            }
        }
    }

    /** Whether {@code componentId} is a push button that drives 1, or a game pad with a button held. */
    boolean isPressedButton(String componentId) {
        ComponentInstance instance = instances.get(componentId);
        return instance != null && isHeldByHand(instance.type.id())
                && instance.behavior.visibleState() instanceof VisibleState.SwitchState state
                && !isReleased(state.value());
    }

    /** The parts a hand holds down, that a restart lets go of: the push button and the game pad. */
    private static boolean isHeldByHand(String typeId) {
        return typeId.equals(StandardComponentTypes.PUSH_BUTTON) || typeId.equals(StandardComponentTypes.GAME_PAD);
    }

    /** Whether {@code value}, a push button's or a game pad's, is every button let go. */
    static boolean isReleased(Value value) {
        return value.isFullyDefined() && value.bits() == 0L;
    }

    private void clearHistory(HistoryClearReason reason) {
        history.startAgain();
        historyCleared = reason;
    }

    /**
     * Events between two photos of the history ({@link HistoryLimits#eventsPerPhoto()}; Preferencias ▸ Simulación):
     * a running history takes it from its next photo, keeping what it holds.
     *
     * @throws IllegalArgumentException when {@code events} is less than one
     */
    public void setEventsPerPhoto(int events) {
        if (events < 1) {
            throw new IllegalArgumentException("at least one event between photos: " + events);
        }
        eventsPerPhoto = events;
        if (history != null) {
            history.setEventsPerPhoto(events);
        }
    }

    /** For tests: whether re-simulated waveform values are checked against the recorded ones (spec §4.8). */
    void checkWaveformReplay(boolean check) {
        recorder.checkReplay(check);
    }

    /** For tests: how many inputs the history logged in all (0 with it off). */
    long historyInputCount() {
        return history == null ? 0 : history.inputCount();
    }

    /** For tests: how many logged inputs the engine has applied where it is now (0 with it off). */
    long historyInputsApplied() {
        return history == null ? 0 : history.inputsApplied();
    }

    /** Every net's value by id and alias, for a rewind's difference of values. */
    Map<String, Value> netValuesById() {
        Map<String, Value> values = new HashMap<>();
        for (RuntimeNet net : nets.values()) {
            values.put(net.id, net.value);
            for (String alias : net.aliases) {
                values.put(alias, net.value);
            }
        }
        return values;
    }

    /**
     * A restorable photo of the whole engine now («volver atrás», spec 2026-12-14-volver-atras-design §4.3): the
     * event queue, every part's behaviour state and live parameters, every pin's drives, every net's value by id and
     * the pause waiting. The waveforms, the circuit and the count of pause requests are not part of it.
     */
    public EngineState saveState() {
        List<BehaviorState> behaviors = new ArrayList<>(instances.size());
        List<Map<String, Object>> liveParameters = new ArrayList<>(instances.size());
        List<PinSnapshot> pins = new ArrayList<>();
        for (ComponentInstance instance : instances.values()) {
            behaviors.add(instance.behavior.saveState());
            liveParameters.add(instance.parameters());
            for (PinState pin : instance.pins) {
                pins.add(PinSnapshot.of(pin));
            }
        }
        Map<String, NetSnapshot> netStates = new HashMap<>();
        for (RuntimeNet net : nets.values()) {
            netStates.put(net.id, net.snapshot());
        }
        return new EngineState(new Position(eventsRun(), now()), new EngineLayout(instances.values()),
                scheduler.save(), behaviors, liveParameters, pins, netStates, Optional.ofNullable(pendingPause));
    }

    /**
     * Puts the engine back at a photo {@link #saveState} took earlier: from here on it runs exactly as it did from
     * there. The count of events run goes back too, so whoever compares it to tell that something ran (the simulation
     * thread's snapshot) must publish anew after a restore, as every request it runs does. The circuit, its token and
     * revision, the waveforms and the count of pause requests stay as they are.
     *
     * @throws IllegalArgumentException when the photo was taken from other parts (an edit added, removed or rebuilt
     *                                  one since) or other nets (the wiring changed); the engine is left untouched
     */
    public void restoreState(EngineState state) {
        Objects.requireNonNull(state, "state");
        if (!state.layout().matches(instances.values())) {
            throw new IllegalArgumentException("the state was taken from other parts than the simulated ones");
        }
        if (!state.nets().keySet().equals(nets.keySet())) {
            throw new IllegalArgumentException("the state was taken from other nets than the simulated ones");
        }
        scheduler.restore(state.scheduler());
        restoreParts(state);
        for (RuntimeNet net : nets.values()) {
            NetSnapshot saved = state.nets().get(net.id);
            net.value = saved.value();
            net.conflictSince = saved.conflictSince();
        }
        pendingPause = state.pendingPause().orElse(null);
    }

    /** Each part's live parameters, behaviour state and pins from {@code state}, by part and pin order. */
    private void restoreParts(EngineState state) {
        int partIndex = 0;
        int pinIndex = 0;
        for (ComponentInstance instance : instances.values()) {
            instance.restoreParameters(state.liveParameters().get(partIndex));
            instance.behavior.restoreState(state.behaviors().get(partIndex));
            for (PinState pin : instance.pins) {
                state.pins().get(pinIndex).restoreInto(pin);
                pinIndex++;
            }
            partIndex++;
        }
    }
}
