package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.sound.PcmSink;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;

/**
 * One {@link GameBoySoundHearing} per circuit, whatever views show it: a component tab («editar por dentro») shares its
 * circuit's simulation, and the simulation has one sound listener, so the tabs must not each set their own. The circuit
 * is heard while a pane of any of its views is on screen.
 */
final class GameBoySoundSharing {

    private final PcmSink sink;
    private final Executor later;
    private final Map<OpenDocument, Shared> byCircuit = new HashMap<>();

    /**
     * {@code later} runs a task after the events being handled (the EDT's queue): switching tabs hides one pane before
     * it shows the next, and the sound must not stop in between.
     */
    GameBoySoundSharing(PcmSink sink, Executor later) {
        this.sink = Objects.requireNonNull(sink, "sink");
        this.later = Objects.requireNonNull(later, "later");
    }

    /** A view on {@code place} (a circuit or a body place of one) starts taking part in its circuit's sound. */
    Seat join(OpenDocument place) {
        Shared shared = byCircuit.computeIfAbsent(place.circuit(),
                circuit -> new Shared(circuit, new GameBoySoundHearing(circuit, sink)));
        shared.seats++;
        return new Seat(shared);
    }

    /** What the views of one circuit share. */
    private static final class Shared {
        private final OpenDocument circuit;
        private final GameBoySoundHearing hearing;
        private final Set<Object> showing = new HashSet<>();
        private int seats;
        private boolean disposed;

        private Shared(OpenDocument circuit, GameBoySoundHearing hearing) {
            this.circuit = circuit;
            this.hearing = hearing;
        }

        private void settle() {
            if (!disposed) {
                hearing.hear(!showing.isEmpty());
            }
        }
    }

    /** One view's part in its circuit's sound. */
    final class Seat {

        private final Shared shared;
        private final Set<Object> panes = new HashSet<>();

        private Seat(Shared shared) {
            this.shared = shared;
        }

        GameBoySoundHearing hearing() {
            return shared.hearing;
        }

        /** {@code pane}, one of the view's, is on screen or not. It starts to sound at once and stops later. */
        void shown(Object pane, boolean onScreen) {
            if (onScreen) {
                panes.add(pane);
                shared.showing.add(pane);
                shared.settle();
            } else if (panes.remove(pane)) {
                shared.showing.remove(pane);
                later.execute(shared::settle);
            }
        }

        /** The view closes: its panes are no longer on screen, and the last view to leave stops listening. */
        void leave() {
            shared.showing.removeAll(panes);
            panes.clear();
            shared.seats--;
            if (shared.seats == 0) {
                shared.disposed = true;
                byCircuit.remove(shared.circuit);
                shared.hearing.dispose();
            } else {
                later.execute(shared::settle);
            }
        }
    }
}
