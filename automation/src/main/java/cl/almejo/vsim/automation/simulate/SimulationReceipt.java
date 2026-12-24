package cl.almejo.vsim.automation.simulate;

import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.DocumentVersion;
import cl.almejo.vsim.automation.PinReference;
import cl.almejo.vsim.core.simulation.ClockEdge;
import cl.almejo.vsim.core.simulation.InputOutcome;
import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.core.simulation.PauseNotice;
import cl.almejo.vsim.core.simulation.RequestReport;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * The receipt of one simulation request (A§7): what it ran against and what it reached, all from one immutable report
 * of the simulation thread.
 * <ul>
 *   <li>{@code version} — the circuit version the request ran against; {@code currentVersion} — the version when the
 *   receipt was written. They differ when the user (or another call) changed the circuit meanwhile: the receipt then
 *   describes version {@code version}, not the circuit as it is now ({@link #stale()}).</li>
 *   <li>{@code netlistToken} — the compiled circuit the editor sent the request to; {@code ranOnThatCircuit} is false
 *   when the simulation was on another one (the circuit could not be prepared).</li>
 *   <li>{@code fromTime}, {@code time}, {@code nextEventTime} — simulation times as decimal strings.</li>
 *   <li>{@code eventsProcessed} of at most {@code eventBudget}; {@code outcome} {@link Outcome#BUDGET_EXCEEDED} when
 *   the budget ran out: the simulation stopped at {@code time} and paused, nothing rolled back.</li>
 *   <li>{@code running}, {@code failure} — the simulation's state right after the request.</li>
 *   <li>{@code inputs} — for {@code set_inputs}, each value in order; {@code signals} — for {@code read_signals}.</li>
 *   <li>{@code clockEdge} — for a clock-edge or clock-cycle step, the edge it stopped at (RISING, FALLING, or BOTH
 *   when two clocks changed opposite ways at that time); empty otherwise.</li>
 *   <li>{@code lastPause} — the last time a part paused the simulation by itself since it started (a Punto de
 *   parada, a Terminal's «Detener al recibir»): which part, when and why; empty when none did.</li>
 *   <li>{@code history} — for pause, resume, restart, a history switch and a backward step, what the history of
 *   «volver atrás» keeps once the request ran; empty for the others.</li>
 *   <li>{@code wireChange} — for a step to the next or previous change of a wire, how the last search ended, how many
 *   changes were found and the wire's value on each side of the last change (read forward in time); empty
 *   otherwise.</li>
 *   <li>{@code background} — for a running circuit that no tab in view shows and only the AI keeps going, that it will
 *   stop and when; empty otherwise.</li>
 * </ul>
 */
public record SimulationReceipt(DocumentId document, DocumentVersion version, DocumentVersion currentVersion,
                                long netlistToken, boolean ranOnThatCircuit, Outcome outcome, String fromTime,
                                String time, Optional<String> nextEventTime, long eventsProcessed, int eventBudget,
                                boolean running, Optional<String> failure, List<InputResult> inputs,
                                List<SignalValue> signals, Optional<ClockEdge> clockEdge,
                                Optional<PartPause> lastPause, Optional<HistoryStatus> history,
                                Optional<WireChange> wireChange, Optional<String> background) {

    public enum Outcome {
        COMPLETED,
        /** The event budget ran out: stopped at the time reached and paused. */
        BUDGET_EXCEEDED,
        /** A step while running: nothing ran ({@link SimulationOperations} turns it into SIMULATION_BUSY). */
        REFUSED_WHILE_RUNNING,
        /** A duration past the largest time: nothing ran ({@link SimulationOperations}: INVALID_PARAMETER). */
        REFUSED_TIME_OVERFLOW,
        /**
         * The engine failed: paused, with {@code failure}; or it reached one of its limits (a zero-delay loop, an event
         * past the largest time, a clock-edge step that found no edge), said by {@code lastPause} of no component
         * instead.
         */
        FAILED
    }

    /** A pin read by {@code read_signals} and the net (top-level or private) the editor found for it. */
    public record ObservedPin(PinReference pin, String netId) {
        public ObservedPin {
            Objects.requireNonNull(pin, "pin");
            Objects.requireNonNull(netId, "netId");
        }
    }

    /** What the request asked: the inputs of a {@code set_inputs} and the pins of a {@code read_signals}. */
    public record Asked(List<InputValue> inputs, List<ObservedPin> pins) {
    }

    /**
     * How a step to a wire's change ended: the {@code outcome} of the last search, the {@code found} changes of all
     * the searches of the step and the wire's value {@code before} and {@code after} the last change, read forward in
     * time (with an outcome other than FOUND, both the value where the simulation stands).
     */
    public record WireChange(NetChangeReport.Outcome outcome, int found, SignalValue before, SignalValue after) {
        public WireChange {
            Objects.requireNonNull(outcome, "outcome");
            Objects.requireNonNull(before, "before");
            Objects.requireNonNull(after, "after");
        }
    }

    public SimulationReceipt {
        Objects.requireNonNull(document, "document");
        Objects.requireNonNull(version, "version");
        Objects.requireNonNull(currentVersion, "currentVersion");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(fromTime, "fromTime");
        Objects.requireNonNull(time, "time");
        Objects.requireNonNull(nextEventTime, "nextEventTime");
        Objects.requireNonNull(failure, "failure");
        inputs = List.copyOf(inputs);
        signals = List.copyOf(signals);
        Objects.requireNonNull(clockEdge, "clockEdge");
        Objects.requireNonNull(lastPause, "lastPause");
        Objects.requireNonNull(history, "history");
        Objects.requireNonNull(wireChange, "wireChange");
        Objects.requireNonNull(background, "background");
    }

    /** A receipt of a request that stopped at no clock edge, with no pause a part asked for. */
    public SimulationReceipt(DocumentId document, DocumentVersion version, DocumentVersion currentVersion,
                             long netlistToken, boolean ranOnThatCircuit, Outcome outcome, String fromTime,
                             String time, Optional<String> nextEventTime, long eventsProcessed, int eventBudget,
                             boolean running, Optional<String> failure, List<InputResult> inputs,
                             List<SignalValue> signals) {
        this(document, version, currentVersion, netlistToken, ranOnThatCircuit, outcome, fromTime, time,
                nextEventTime, eventsProcessed, eventBudget, running, failure, inputs, signals, Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
    }

    /**
     * {@link #of(DocumentId, DocumentVersion, DocumentVersion, long, int, RequestReport, Asked, Function)} with
     * a part's pause said as its message key and arguments (for an editor without the user's words).
     */
    public static SimulationReceipt of(DocumentId document, DocumentVersion version, DocumentVersion currentVersion,
                                       long netlistToken, int eventBudget, RequestReport report,
                                       List<InputValue> askedInputs, List<ObservedPin> askedPins) {
        return of(document, version, currentVersion, netlistToken, eventBudget, report,
                new Asked(askedInputs, askedPins), notice -> notice.messageKey() + " " + notice.arguments());
    }

    /**
     * The receipt of {@code report}: {@code asked} has the values of a {@code set_inputs} in the order sent (matched
     * one to one with the report's outcomes) and the pins of a {@code read_signals}, and {@code reasonOf} says a
     * part's pause as the user reads it in the status bar.
     */
    public static SimulationReceipt of(DocumentId document, DocumentVersion version, DocumentVersion currentVersion,
                                       long netlistToken, int eventBudget, RequestReport report, Asked asked,
                                       Function<PauseNotice, String> reasonOf) {
        List<InputValue> askedInputs = asked.inputs();
        List<InputResult> inputs = new ArrayList<>();
        List<InputOutcome> outcomes = report.inputs();
        for (int index = 0; index < askedInputs.size(); index++) {
            InputValue value = askedInputs.get(index);
            inputs.add(index < outcomes.size()
                    ? new InputResult(value.elementId(), value.value(), outcomes.get(index).accepted(),
                    outcomes.get(index).reason())
                    : new InputResult(value.elementId(), value.value(), false, "not set"));
        }
        List<SignalValue> signals = asked.pins().stream()
                .map(pin -> SignalValue.of(pin.pin(), report.snapshot().netValue(pin.netId())))
                .toList();
        return new SimulationReceipt(document, version, currentVersion, netlistToken,
                report.snapshot().token() == netlistToken, outcomeOf(report.status()),
                Long.toString(report.fromTime()), Long.toString(report.snapshot().time()),
                report.nextEventTime().isPresent()
                        ? Optional.of(Long.toString(report.nextEventTime().getAsLong())) : Optional.empty(),
                report.eventsProcessed(), eventBudget, report.snapshot().running(), report.snapshot().failure(),
                inputs, signals, report.clockEdge(), report.lastPause().map(notice -> new PartPause(
                        notice.componentId(), Long.toString(notice.time()), reasonOf.apply(notice))),
                Optional.empty(), Optional.empty(), Optional.empty());
    }

    /** This receipt with the status of the history after the request. */
    public SimulationReceipt withHistory(HistoryStatus status) {
        return new SimulationReceipt(document, version, currentVersion, netlistToken, ranOnThatCircuit, outcome,
                fromTime, time, nextEventTime, eventsProcessed, eventBudget, running, failure, inputs, signals,
                clockEdge, lastPause, Optional.of(status), wireChange, background);
    }

    /** This receipt with how a step to a wire's change ended. */
    public SimulationReceipt withWireChange(WireChange change) {
        return new SimulationReceipt(document, version, currentVersion, netlistToken, ranOnThatCircuit, outcome,
                fromTime, time, nextEventTime, eventsProcessed, eventBudget, running, failure, inputs, signals,
                clockEdge, lastPause, history, Optional.of(change), background);
    }

    /** This receipt of a circuit that {@code stops} when the AI leaves it, said for the AI to read. */
    public SimulationReceipt withBackground(String stops) {
        return new SimulationReceipt(document, version, currentVersion, netlistToken, ranOnThatCircuit, outcome,
                fromTime, time, nextEventTime, eventsProcessed, eventBudget, running, failure, inputs, signals,
                clockEdge, lastPause, history, wireChange, Optional.of(stops));
    }

    private static Outcome outcomeOf(RequestReport.Status status) {
        return switch (status) {
            case COMPLETED -> Outcome.COMPLETED;
            case BUDGET_EXCEEDED -> Outcome.BUDGET_EXCEEDED;
            case REFUSED_WHILE_RUNNING -> Outcome.REFUSED_WHILE_RUNNING;
            case REFUSED_TIME_OVERFLOW -> Outcome.REFUSED_TIME_OVERFLOW;
            case FAILED -> Outcome.FAILED;
        };
    }

    /** True when the event budget ran out (the tools answer it as BUDGET_EXCEEDED, with this receipt). */
    public boolean budgetExceeded() {
        return outcome == Outcome.BUDGET_EXCEEDED;
    }

    /** True when the circuit changed after the request ran: this receipt describes {@link #version()}. */
    public boolean stale() {
        return !version.equals(currentVersion);
    }
}
