package cl.almejo.vsim.automation.simulate;

import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.DocumentVersion;
import cl.almejo.vsim.automation.PinReference;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One simulation request of the AI, already checked by {@link SimulationOperations} (budgets in range, sizes
 * bounded), for the editor to run ({@link cl.almejo.vsim.automation.SimulationHost#simulate}). Every request runs on
 * the document's simulation thread with an event budget where it runs events, and is answered with one
 * {@link SimulationReceipt}.
 */
public sealed interface SimulationRequest {

    DocumentId document();

    /** Pauses, as «Pausar» does; the receipt is the state once paused. */
    record Pause(DocumentId document) implements SimulationRequest {
        public Pause {
            Objects.requireNonNull(document, "document");
        }
    }

    /** Runs the simulation, as «Iniciar» does. */
    record Resume(DocumentId document) implements SimulationRequest {
        public Resume {
            Objects.requireNonNull(document, "document");
        }
    }

    /** «Reiniciar» within {@code eventBudget} events: time 0, switches where they are, running or paused as it was. */
    record Restart(DocumentId document, int eventBudget) implements SimulationRequest {
        public Restart {
            Objects.requireNonNull(document, "document");
        }
    }

    /**
     * Sets top-level inputs one after another in the order given (sequential: each with its zero-delay effects before
     * the next), within {@code eventBudget} events, if the circuit is still at {@code version}.
     */
    record SetInputs(DocumentId document, DocumentVersion version, List<InputValue> values, int eventBudget)
            implements SimulationRequest {
        public SetInputs {
            Objects.requireNonNull(document, "document");
            Objects.requireNonNull(version, "version");
            values = List.copyOf(values);
        }
    }

    /** One step of {@code kind} (see {@link StepKind} for {@code amount}) within {@code eventBudget}; paused only. A
     * backward kind with the history off, or with nothing earlier, is refused (NOT_ALLOWED) by the editor. */
    record Step(DocumentId document, StepKind kind, long amount, int eventBudget) implements SimulationRequest {
        public Step {
            Objects.requireNonNull(document, "document");
            if (Objects.requireNonNull(kind, "kind").watchesWire()) {
                throw new IllegalArgumentException(kind + " needs a pin: it is a WireChange");
            }
        }
    }

    /**
     * {@code amount} times «Avanzar hasta que cambie» ({@link StepKind#NEXT_WIRE_CHANGE}) or «Retroceder hasta que
     * cambie» the net joined to {@code pin}, up to the first search that finds no change, within {@code eventBudget}
     * events; paused only. Refused (NOT_ALLOWED) by the editor for a pin joined to no wire, a net nothing drives, and a
     * backward search with the history off or nothing earlier.
     */
    record WireChange(DocumentId document, StepKind kind, PinReference pin, long amount, int eventBudget)
            implements SimulationRequest {
        public WireChange {
            Objects.requireNonNull(document, "document");
            Objects.requireNonNull(pin, "pin");
            if (!Objects.requireNonNull(kind, "kind").watchesWire()) {
                throw new IllegalArgumentException(kind + " does not watch a wire");
            }
        }
    }

    /**
     * Switches the history of «volver atrás» on or off ({@code enabled} present; on keeps the user's MB limit) and
     * answers its status; with {@code enabled} empty only the status. Nothing runs.
     */
    record History(DocumentId document, Optional<Boolean> enabled) implements SimulationRequest {
        public History {
            Objects.requireNonNull(document, "document");
            Objects.requireNonNull(enabled, "enabled");
        }
    }

    /** Reads the values on {@code pins} once every earlier request ran; nothing runs. */
    record ReadSignals(DocumentId document, List<PinReference> pins) implements SimulationRequest {
        public ReadSignals {
            Objects.requireNonNull(document, "document");
            pins = List.copyOf(pins);
        }
    }
}
