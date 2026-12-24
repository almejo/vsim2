package cl.almejo.vsim.ui.background;

import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.DocumentWindows;
import cl.almejo.vsim.ui.app.Listeners;
import cl.almejo.vsim.ui.app.OpenDocument;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Holds the simulation of the open circuits nobody has a reason to run, so the processor goes to the ones that do
 * (spec 2026-12-24-pausa-en-segundo-plano-design §2). The unit is the circuit: its component tabs count as it. One for
 * the whole application; what shows or works on a circuit gives its {@link Reason} and takes it back. Holding is
 * neither a pause nor an edit: what ran goes on when it is let go ({@link OpenDocument#setHeld}). EDT only.
 */
public final class BackgroundCircuits {

    /** What is known of one circuit, from its first reason or its opening until it closes. */
    private static final class Entry {
        private final OpenDocument circuit;
        private final Map<Reason, Integer> reasons = new EnumMap<>(Reason.class);
        private boolean kept;
        /** Whether a window has a tab of it: only then it may be held. */
        private boolean open;
        private boolean forgotten;
        private Told told = new Told(CircuitState.RUNNING, false, false);

        private Entry(OpenDocument circuit) {
            this.circuit = circuit;
        }

        /** A hold does not hide a pause: that circuit stays still when it is seen again. */
        private CircuitState state() {
            if (!circuit.latestSnapshot().running()) {
                return CircuitState.PAUSED;
            }
            return circuit.isHeld() ? CircuitState.HELD : CircuitState.RUNNING;
        }

        private Told now() {
            return new Told(state(), reasons.containsKey(Reason.IN_VIEW), kept);
        }

        /** Whether something other than the preference makes it run. */
        private boolean isWanted() {
            return kept || !reasons.isEmpty();
        }
    }

    /** What the listeners were last told of a circuit. */
    private record Told(CircuitState state, boolean inView, boolean kept) {
    }

    private final BooleanSupplier everyCircuitRuns;
    private final Supplier<List<OpenDocument>> openCircuits;
    private final Executor later;
    private final Map<OpenDocument, Entry> entries = new HashMap<>();
    private final Listeners<Runnable> listeners = new Listeners<>();
    private boolean toldEveryCircuitRuns;

    /**
     * @param everyCircuitRuns the preference «Simular todos los circuitos abiertos»; {@link #refresh} after it changes
     * @param openCircuits     the circuits with a tab in some window; {@link #refresh} after it changes
     * @param later            runs a task after the events being handled (the EDT's queue): switching tabs hides one
     *                         before it shows the next, and the circuit must not be held in between
     */
    public BackgroundCircuits(BooleanSupplier everyCircuitRuns, Supplier<List<OpenDocument>> openCircuits,
                              Executor later) {
        this.everyCircuitRuns = Objects.requireNonNull(everyCircuitRuns, "everyCircuitRuns");
        this.openCircuits = Objects.requireNonNull(openCircuits, "openCircuits");
        this.later = Objects.requireNonNull(later, "later");
    }

    /** The one of the application: up to date with the preference and with the circuits of {@code windows}. */
    public static BackgroundCircuits of(AppPreferences preferences, DocumentWindows<?> windows, Executor later) {
        BackgroundCircuits circuits = new BackgroundCircuits(preferences::simulatesEveryOpenCircuit,
                windows::documents, later);
        preferences.addListener(circuits::refresh); // both live as long as the application
        windows.addChangeListener(circuits::refresh);
        return circuits;
    }

    /** One that never holds anything, for views outside the application's windows. */
    public static BackgroundCircuits holdingNothing() {
        return new BackgroundCircuits(() -> false, List::of, Runnable::run);
    }

    /**
     * The circuit of {@code place} has one more {@code reason} to run, and is let go at once. The returned runnable
     * takes it back (once); the circuit is held after the events being handled, if no reason is left.
     */
    public Runnable addReason(OpenDocument place, Reason reason) {
        Entry entry = entries.computeIfAbsent(place.circuit(), Entry::new);
        entry.reasons.merge(reason, 1, Integer::sum);
        settle(entry);
        return new Runnable() {
            private boolean takenBack;

            @Override
            public void run() {
                if (!takenBack) {
                    takenBack = true;
                    entry.reasons.computeIfPresent(reason, (key, count) -> count == 1 ? null : count - 1);
                    later.execute(() -> settle(entry));
                }
            }
        };
    }

    /** The preference or the open circuits changed: a circuit opened behind is held, a closed one is forgotten. */
    public void refresh() {
        Set<OpenDocument> open = new HashSet<>(openCircuits.get());
        for (Entry entry : List.copyOf(entries.values())) {
            if (entry.open && !open.contains(entry.circuit)) {
                entry.forgotten = true;
                entries.remove(entry.circuit);
            }
        }
        open.forEach(circuit -> entries.computeIfAbsent(circuit, Entry::new).open = true);
        List.copyOf(entries.values()).forEach(this::settle);
        if (toldEveryCircuitRuns != everyCircuitRuns()) {
            toldEveryCircuitRuns = everyCircuitRuns();
            listeners.fire(Runnable::run);
        }
    }

    /**
     * Tells the listeners when a circuit started or paused since the last time: also one out of view, which may pause
     * by itself and has no frames of its own. Called every so often while a window is open.
     */
    public void tellRunStateChanges() {
        List.copyOf(entries.values()).forEach(this::tell);
    }

    /** The preference «Simular todos los circuitos abiertos». */
    public boolean everyCircuitRuns() {
        return everyCircuitRuns.getAsBoolean();
    }

    /** Whether a tab of the circuit of {@code place} is in view. */
    public boolean isInView(OpenDocument place) {
        Entry entry = entries.get(place.circuit());
        return entry != null && entry.reasons.containsKey(Reason.IN_VIEW);
    }

    /** Whether the circuit would stop as soon as the AI leaves it. */
    public boolean runsOnlyForTheAi(OpenDocument place) {
        Entry entry = entries.get(place.circuit());
        return entry != null && entry.open && !entry.kept && !everyCircuitRuns()
                && entry.reasons.keySet().equals(Set.of(Reason.AI));
    }

    /** Whether the user keeps the circuit going: «Seguir simulando en segundo plano». */
    public boolean isKept(OpenDocument place) {
        Entry entry = entries.get(place.circuit());
        return entry != null && entry.kept;
    }

    /** «Seguir simulando en segundo plano», until the circuit closes. */
    public void keep(OpenDocument place, boolean kept) {
        Entry entry = entries.computeIfAbsent(place.circuit(), Entry::new);
        entry.kept = kept;
        settle(entry);
    }

    public CircuitState stateOf(OpenDocument place) {
        OpenDocument circuit = place.circuit();
        Entry entry = entries.get(circuit);
        return (entry != null ? entry : new Entry(circuit)).state();
    }

    /**
     * The click on the tab's icon: a paused circuit starts, and goes on out of view; a held one goes on out of view; a
     * running one pauses, but when only the user's keeping makes it run, it just stops being kept.
     */
    public void toggle(OpenDocument place) {
        OpenDocument circuit = place.circuit();
        switch (stateOf(circuit)) {
            case PAUSED -> {
                circuit.resume();
                if (!isInView(circuit)) {
                    keep(circuit, true);
                }
            }
            case HELD -> keep(circuit, true);
            case RUNNING -> {
                if (runsOnlyBecauseKept(circuit)) {
                    keep(circuit, false);
                } else {
                    circuit.pauseByUser();
                }
            }
        }
    }

    /** {@code listener} runs when a circuit's state changes, or whether it is in view or kept, or the preference. */
    public Runnable addListener(Runnable listener) {
        return listeners.add(listener);
    }

    private boolean runsOnlyBecauseKept(OpenDocument circuit) {
        Entry entry = entries.get(circuit);
        return entry != null && entry.kept && entry.reasons.isEmpty() && !everyCircuitRuns();
    }

    private void settle(Entry entry) {
        if (entry.forgotten) {
            return;
        }
        if (!entry.open && !entry.isWanted()) {
            entries.remove(entry.circuit, entry); // its view closed before any window took it
            return;
        }
        // asked to the circuit: the application opens its files held already
        boolean held = entry.open && !entry.isWanted() && !everyCircuitRuns();
        if (held != entry.circuit.isHeld()) {
            entry.circuit.setHeld(held);
        }
        tell(entry);
    }

    private void tell(Entry entry) {
        Told now = entry.now();
        if (!now.equals(entry.told)) {
            entry.told = now;
            listeners.fire(Runnable::run);
        }
    }
}
