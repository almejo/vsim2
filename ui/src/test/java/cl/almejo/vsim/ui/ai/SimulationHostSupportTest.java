package cl.almejo.vsim.ui.ai;

import static cl.almejo.vsim.ui.UiTestSupport.waitUntil;
import cl.almejo.vsim.automation.AutomationApi;
import cl.almejo.vsim.automation.AutomationError;
import cl.almejo.vsim.automation.AutomationException;
import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.DocumentSummary;
import cl.almejo.vsim.automation.DocumentVersion;
import cl.almejo.vsim.automation.PinReference;
import cl.almejo.vsim.automation.simulate.InputResult;
import cl.almejo.vsim.automation.simulate.InputValue;
import cl.almejo.vsim.automation.simulate.SignalValue;
import cl.almejo.vsim.automation.simulate.SimulationReceipt;
import cl.almejo.vsim.automation.simulate.SimulationRequest;
import cl.almejo.vsim.automation.simulate.StepKind;
import cl.almejo.vsim.automation.simulate.TruthTableView;
import cl.almejo.vsim.core.bundled.BundledExamples;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.simulation.ClockEdge;
import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.core.simulation.history.HistoryOverride;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.background.AiCircuits;
import cl.almejo.vsim.ui.background.BackgroundCircuits;
import cl.almejo.vsim.ui.background.CircuitState;
import cl.almejo.vsim.ui.background.Reason;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static cl.almejo.vsim.ui.UiTestSupport.addWire;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The AI's simulation through the real editor host and simulation threads (IA.1 Task 4, Review Focus 3). */
class SimulationHostSupportTest {

    private static final String ADDER_CARRY_LED = "c79";
    private static final String COUNTER_LEDS_FROM_Q0 = "c12,c28,c43,c58";

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final List<OpenDocument> open = new ArrayList<>();
    private final EditorAutomationHost host = new EditorAutomationHost(() -> List.copyOf(open));
    private final AutomationApi api = new AutomationApi(host);

    @AfterEach
    void closeDocuments() {
        open.forEach(OpenDocument::close);
    }

    private OpenDocument example(String id) throws Exception {
        OpenDocument document = new OpenDocument(BundledExamples.open(id, registry), registry, null, false);
        open.add(document);
        return document;
    }

    private DocumentSummary summary() {
        return api.listDocuments().get(0);
    }

    private static void assertError(Runnable call, AutomationError error) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(AutomationException.class,
                exception -> assertThat(exception.error()).isEqualTo(error));
    }

    private String read(DocumentId document, String elementId, String pinName) {
        return api.readSignals(document, List.of(new PinReference(elementId, pinName, 0))).signals().get(0).bits();
    }

    @Test
    void inputsSetInOrderThenStepsThenTheCarryIsRead() throws Exception {
        example("adder-4-bits");
        DocumentSummary adder = summary();
        assertThat(api.pause(adder.id()).running()).isFalse();

        SimulationReceipt set = api.setInputs(adder.id(), adder.version(), "op-1",
                List.of(new InputValue("c58", "1"), new InputValue("c59", "0b1")));
        SimulationReceipt settled = api.step(adder.id(), StepKind.NEXT_EVENT, 1_000, 0);

        assertThat(set.inputs()).extracting(InputResult::accepted).containsExactly(true, true);
        assertThat(set.version()).isEqualTo(adder.version());
        assertThat(set.stale()).isFalse();
        assertThat(set.ranOnThatCircuit()).isTrue();
        assertThat(settled.outcome()).isEqualTo(SimulationReceipt.Outcome.COMPLETED);
        assertThat(settled.nextEventTime()).as("the adder settled").isEmpty();
        assertThat(read(adder.id(), ADDER_CARRY_LED, "in")).isEqualTo("1");
        assertThat(set.netlistToken()).isEqualTo(settled.netlistToken());
    }

    @Test
    void aCircuitOutOfViewGoesOnForTheAiBeforeItsRequestIsServedAndTheReceiptSaysItWillStop() throws Exception {
        OpenDocument adder = example("adder-4-bits");
        waitUntil(() -> adder.latestSnapshot().running());
        BackgroundCircuits background = new BackgroundCircuits(() -> false, () -> List.copyOf(open), Runnable::run);
        background.refresh();
        AiCircuits aiCircuits = new AiCircuits(background, (milliseconds, task) -> () -> { });
        host.addPlaceListener((circuitId, circuit, place) -> aiCircuits.touched(circuitId, circuit));
        host.setRunsOnlyForTheAi(background::runsOnlyForTheAi);
        assertThat(background.stateOf(adder)).isEqualTo(CircuitState.HELD);

        SimulationReceipt resumed = api.resume(summary().id());

        assertThat(background.stateOf(adder)).isEqualTo(CircuitState.RUNNING);
        assertThat(resumed.background()).hasValueSatisfying(says -> assertThat(says).contains("60 seconds"));
        assertThat(api.pause(summary().id()).background()).as("a paused circuit does not stop later").isEmpty();

        background.addReason(adder, Reason.IN_VIEW);
        assertThat(api.resume(summary().id()).background()).as("the user looks at it").isEmpty();
    }

    /** Decided for the «Filas fáciles» fix round: the AI learns which part paused the simulation and why. */
    @Test
    void aStepPastAPuntoDeParadaSaysWhichPartPausedAndWhyInTheReceiptAndTheSignalsRead() throws Exception {
        example("punto-de-parada");
        DocumentSummary circuit = summary();
        api.pause(circuit.id());

        SimulationReceipt stepped = api.step(circuit.id(), StepKind.DURATION, 6_000, 100_000);

        assertThat(stepped.lastPause()).hasValueSatisfying(pause -> {
            assertThat(pause.component()).isEqualTo("c4");
            assertThat(Long.parseLong(pause.time())).isBetween(1L, 6_000L);
            assertThat(pause.reason()).isEqualTo("Punto de parada «igual a 9»: entrada = 1001");
        });
        assertThat(api.readSignals(circuit.id(), List.of(new PinReference("c3", "in", 0))).lastPause())
                .isEqualTo(stepped.lastPause());
    }

    /** An 8-bit Switch wired to an 8-bit LED; returns the ids (switch, LED) in an open document. */
    private List<String> eightBitSwitchToLed() throws Exception {
        OpenDocument document = new OpenDocument(new cl.almejo.vsim.core.document.CircuitDocument(), registry, null,
                false);
        open.add(document);
        Map<String, Object> eightBits = Map.of(StandardComponentTypes.WIDTH, 8);
        cl.almejo.vsim.core.document.Component input = place(document, StandardComponentTypes.SWITCH, 0, 0, eightBits);
        cl.almejo.vsim.core.document.Component output = place(document, StandardComponentTypes.LED, 20, 0, eightBits);
        cl.almejo.vsim.core.geometry.GridPoint from = registry.typeOf(input).pinLocation(input, 0);
        cl.almejo.vsim.core.geometry.GridPoint to = registry.typeOf(output).pinLocation(output, 0);
        addWire(document, from.x(), from.y(), to.x(), to.y());
        return List.of(input.id().value(), output.id().value());
    }

    @Test
    void anEightBitSwitchTakesHexBinaryAndDecimalAndRefusesWhatDoesNotFit() throws Exception {
        List<String> parts = eightBitSwitchToLed();
        DocumentSummary summary = summary();
        api.pause(summary.id());

        for (String written : List.of("0xA6", "0b1010_0110", "166")) {
            api.setInputs(summary.id(), summary.version(), null, List.of(new InputValue(parts.get(0), "0")));
            api.step(summary.id(), StepKind.NEXT_EVENT, 1_000, 0);
            api.setInputs(summary.id(), summary.version(), null, List.of(new InputValue(parts.get(0), written)));
            api.step(summary.id(), StepKind.NEXT_EVENT, 1_000, 0);
            SignalValue led = api.readSignals(summary.id(), List.of(new PinReference(parts.get(1), "in", 0)))
                    .signals().get(0);
            assertThat(led.bits()).as(written).isEqualTo("10100110");
            assertThat(led.hex()).as(written).containsIgnoringCase("A6");
            assertThat(led.width()).isEqualTo(8);
        }
        assertThatThrownBy(() -> api.setInputs(summary.id(), summary.version(), null,
                List.of(new InputValue(parts.get(0), "0x1FF"))))
                .isInstanceOfSatisfying(AutomationException.class, exception -> {
                    assertThat(exception.error()).isEqualTo(AutomationError.INPUT_REJECTED);
                    assertThat(exception.recovery().get("inputs").toString()).contains("does not fit in 8 bits");
                });
    }

    /**
     * The AI testing the circuit drives the switches in the simulation only (fix round of 2026-10-28): «Prueba el
     * circuito» promises the user's file stays as it was, so «Valor», the undo history and the modified flag stay.
     */
    @Test
    void aSwitchTheAiSetsChangesOnlyTheSimulation() throws Exception {
        List<String> parts = eightBitSwitchToLed();
        OpenDocument document = open.get(open.size() - 1);
        document.history().markSaved();
        DocumentSummary summary = summary();
        cl.almejo.vsim.core.document.ElementId switchId = new cl.almejo.vsim.core.document.ElementId(parts.get(0));
        Object storedBefore = document.document().component(switchId).orElseThrow().parameters()
                .get(StandardComponentTypes.VALUE);
        Optional<String> undoBefore = document.history().undoDescription();

        SimulationReceipt set = api.setInputs(summary.id(), summary.version(), null,
                List.of(new InputValue(parts.get(0), "0xA6")));

        assertThat(set.stale()).isFalse();
        assertThat(read(summary.id(), parts.get(1), "in")).isEqualTo("10100110");
        assertThat(document.document().component(switchId).orElseThrow().parameters()
                .get(StandardComponentTypes.VALUE)).isEqualTo(storedBefore);
        assertThat(document.history().undoDescription()).isEqualTo(undoBefore);
        assertThat(document.isModified()).isFalse();
        assertThat(summary().version()).isEqualTo(summary.version());
    }

    @Test
    void theAiSetsAPushButtonLikeASwitch() throws Exception {
        OpenDocument document = new OpenDocument(new cl.almejo.vsim.core.document.CircuitDocument(), registry, null,
                false);
        open.add(document);
        cl.almejo.vsim.core.document.Component button = place(document, StandardComponentTypes.PUSH_BUTTON, 0, 0,
                Map.of());
        cl.almejo.vsim.core.document.Component led = place(document, StandardComponentTypes.LED, 20, 0, Map.of());
        cl.almejo.vsim.core.geometry.GridPoint from = registry.typeOf(button).pinLocation(button, 0);
        cl.almejo.vsim.core.geometry.GridPoint to = registry.typeOf(led).pinLocation(led, 0);
        addWire(document, from.x(), from.y(), to.x(), from.y());
        addWire(document, to.x(), from.y(), to.x(), to.y());
        DocumentSummary summary = summary();

        api.setInputs(summary.id(), summary.version(), null, List.of(new InputValue(button.id().value(), "1")));

        assertThat(read(summary.id(), led.id().value(), "in")).isEqualTo("1");
    }

    @Test
    void theAiHoldsTheButtonsOfAGamePadWithAnEightBitValueInBothOutputs() throws Exception {
        OpenDocument document = new OpenDocument(new cl.almejo.vsim.core.document.CircuitDocument(), registry, null,
                false);
        open.add(document);
        cl.almejo.vsim.core.document.Component bus = place(document, StandardComponentTypes.GAME_PAD, 0, 0, Map.of());
        cl.almejo.vsim.core.document.Component pins = place(document, StandardComponentTypes.GAME_PAD, 0, 40,
                Map.of("output", "pins"));
        cl.almejo.vsim.core.document.Component busLed = place(document, StandardComponentTypes.LED, 40, 0,
                Map.of(StandardComponentTypes.WIDTH, 8));
        cl.almejo.vsim.core.document.Component pinLed = place(document, StandardComponentTypes.LED, 40, 40, Map.of());
        wire(document, bus, 0, busLed);
        wire(document, pins, 4, pinLed); // the pin of the A button
        DocumentSummary summary = summary();

        api.setInputs(summary.id(), summary.version(), null, List.of(new InputValue(bus.id().value(), "0b01010001"),
                new InputValue(pins.id().value(), "0b00010000")));

        assertThat(read(summary.id(), busLed.id().value(), "in")).isEqualTo("01010001");
        assertThat(read(summary.id(), pinLed.id().value(), "in")).isEqualTo("1");
    }

    private void wire(OpenDocument document, cl.almejo.vsim.core.document.Component from, int pinIndex,
                      cl.almejo.vsim.core.document.Component to) {
        cl.almejo.vsim.core.geometry.GridPoint start = registry.typeOf(from).pinLocation(from, pinIndex);
        cl.almejo.vsim.core.geometry.GridPoint end = registry.typeOf(to).pinLocation(to, 0);
        addWire(document, start.x(), start.y(), end.x(), start.y());
        addWire(document, end.x(), start.y(), end.x(), end.y());
    }

    @Test
    void anInputPreparedAgainstAnOlderVersionIsStaleAndSetsNothing() throws Exception {
        OpenDocument document = example("adder-4-bits");
        DocumentSummary adder = summary();
        api.pause(adder.id());
        SwingUtilities.invokeAndWait(() ->
                place(document, StandardComponentTypes.BUFFER, 60, 60, Map.of(StandardComponentTypes.NEGATE, true)));

        assertThatThrownBy(() -> api.setInputs(adder.id(), adder.version(), "op-1",
                List.of(new InputValue("c58", "1"), new InputValue("c59", "1"))))
                .isInstanceOfSatisfying(AutomationException.class, exception -> {
                    assertThat(exception.error()).isEqualTo(AutomationError.STALE_DOCUMENT);
                    assertThat(exception.recovery()).containsEntry("currentVersion", summary().version().value());
                });
        api.step(adder.id(), StepKind.NEXT_EVENT, 1_000, 0);
        assertThat(read(adder.id(), ADDER_CARRY_LED, "in")).isEqualTo("0");
    }

    @Test
    void aRejectedInputIsReportedAndNothingIsSet() throws Exception {
        example("adder-4-bits");
        DocumentSummary adder = summary();
        api.pause(adder.id());

        assertThatThrownBy(() -> api.setInputs(adder.id(), adder.version(), null, List.of(
                new InputValue("c6", "1"), new InputValue(ADDER_CARRY_LED, "1"), new InputValue("c4", "2"),
                new InputValue("ghost", "1"))))
                .isInstanceOfSatisfying(AutomationException.class, exception -> {
                    assertThat(exception.error()).isEqualTo(AutomationError.INPUT_REJECTED);
                    assertThat((List<?>) exception.recovery().get("inputs")).hasSize(3);
                    assertThat(exception.recovery().get("inputs").toString())
                            .contains("is not a switch, a push button, a game pad or an input pin",
                                    "does not fit in 1 bit", "no component ghost");
                });
        assertThat(read(adder.id(), "c6", "out")).as("the valid value was not set either").isEqualTo("0");
    }

    @Test
    void steppingWhileTheUserRunsTheSimulationIsBusy() throws Exception {
        example("counter-4-bits");
        DocumentSummary counter = summary();

        assertError(() -> api.step(counter.id(), StepKind.NEXT_CLOCK_EDGE, 1, 0), AutomationError.SIMULATION_BUSY);
        assertThat(api.readSignals(counter.id(), List.of(new PinReference("c1", "out", 0))).running())
                .as("VSim does not pause what the user started").isTrue();
    }

    /** The counter's value on its LEDs Q3..Q0. */
    private int counterValue(DocumentId counter) {
        List<PinReference> leds = new ArrayList<>();
        for (String led : COUNTER_LEDS_FROM_Q0.split(",")) {
            leds.add(new PinReference(led, "in", 0));
        }
        List<SignalValue> values = api.readSignals(counter, leds).signals();
        int value = 0;
        for (int bit = 0; bit < values.size(); bit++) {
            value |= (values.get(bit).bits().equals("1") ? 1 : 0) << bit;
        }
        return value;
    }

    @Test
    void eachClockCycleOfTheCounterCountsOne() throws Exception {
        example("counter-4-bits");
        DocumentId counter = summary().id();
        api.pause(counter);
        api.restart(counter);

        SimulationReceipt edge = api.step(counter, StepKind.NEXT_CLOCK_CYCLE, 1, 0);
        api.step(counter, StepKind.DURATION, 100, 0);
        int first = counterValue(counter);
        api.step(counter, StepKind.NEXT_CLOCK_CYCLE, 1, 0);
        api.step(counter, StepKind.DURATION, 100, 0);
        int second = counterValue(counter);
        SimulationReceipt twoEdges = api.step(counter, StepKind.NEXT_CLOCK_CYCLE, 2, 0);
        api.step(counter, StepKind.DURATION, 100, 0);

        assertThat(edge.outcome()).isEqualTo(SimulationReceipt.Outcome.COMPLETED);
        assertThat(edge.clockEdge()).contains(ClockEdge.FALLING);
        assertThat(edge.fromTime()).isEqualTo("0");
        assertThat(Long.parseLong(edge.time())).isPositive();
        assertThat(second).isEqualTo((first + 1) % 16);
        assertThat(counterValue(counter)).isEqualTo((second + 2) % 16);
        assertThat(Long.parseLong(twoEdges.time()) - Long.parseLong(twoEdges.fromTime())).as("two periods, nearly")
                .isGreaterThan(500);
    }

    @Test
    void theHistoryStatusSaysTheLimitsInForceAndTheAiSwitchesItOnWithTheCircuitsOwnSettings() throws Exception {
        OpenDocument document = example("counter-4-bits");
        DocumentId counter = summary().id();
        api.pause(counter);

        SimulationReceipt preferences = api.history(counter, Optional.of(true));
        document.setHistoryOverride(Optional.of(new HistoryOverride(128, 5_000)));
        SimulationReceipt own = api.history(counter, Optional.empty());

        assertThat(preferences.history()).hasValueSatisfying(history -> {
            assertThat(history.limitMegabytes()).isEqualTo(64);
            assertThat(history.eventsPerPhoto()).isEqualTo(100_000);
        });
        assertThat(own.history()).hasValueSatisfying(history -> {
            assertThat(history.limitMegabytes()).isEqualTo(128);
            assertThat(history.eventsPerPhoto()).isEqualTo(5_000);
        });
    }

    @Test
    void theAiSwitchesTheHistoryOnAndGoesBackThroughTheClockThenOffRefusesTheRewind() throws Exception {
        example("counter-4-bits");
        DocumentId counter = summary().id();
        api.pause(counter);
        api.restart(counter);

        SimulationReceipt on = api.history(counter, Optional.of(true));
        api.step(counter, StepKind.NEXT_CLOCK_CYCLE, 3, 0);
        api.step(counter, StepKind.DURATION, 100, 0);
        SimulationReceipt before = api.history(counter, Optional.empty());
        int valueBefore = counterValue(counter);
        SimulationReceipt back = api.step(counter, StepKind.PREVIOUS_CLOCK_CYCLE, 1, 0);
        api.step(counter, StepKind.DURATION, 1, 0);
        SimulationReceipt after = api.history(counter, Optional.empty());

        assertThat(on.history()).hasValueSatisfying(history -> assertThat(history.enabled()).isTrue());
        assertThat(before.history()).hasValueSatisfying(history -> {
            assertThat(history.steps()).isPositive();
            assertThat(history.oldestTime()).isPresent();
            assertThat(history.headTime()).contains(before.time());
        });
        assertThat(back.outcome()).isEqualTo(SimulationReceipt.Outcome.COMPLETED);
        assertThat(Long.parseLong(back.time())).isLessThan(Long.parseLong(before.time()));
        assertThat(back.history()).as("the history as the step left it").hasValueSatisfying(history ->
                assertThat(history.cursorTime()).contains(back.time()));
        assertThat(after.history()).hasValueSatisfying(history ->
                assertThat(Long.parseLong(history.cursorTime().orElseThrow()))
                        .isLessThanOrEqualTo(Long.parseLong(history.headTime().orElseThrow())));
        assertThat(valueBefore).isBetween(0, 15);

        SimulationReceipt off = api.history(counter, Optional.of(false));
        assertThat(off.history()).hasValueSatisfying(history -> assertThat(history.enabled()).isFalse());
        assertError(() -> api.step(counter, StepKind.PREVIOUS_EVENT, 1, 0), AutomationError.NOT_ALLOWED);
    }

    @Test
    void aRewindWithNothingEarlierIsRefusedClearly() throws Exception {
        example("counter-4-bits");
        DocumentId counter = summary().id();
        api.pause(counter);
        api.restart(counter);
        api.history(counter, Optional.of(true));

        assertThatThrownBy(() -> api.step(counter, StepKind.PREVIOUS_EVENT, 1, 0))
                .isInstanceOfSatisfying(AutomationException.class, exception -> {
                    assertThat(exception.error()).isEqualTo(AutomationError.NOT_ALLOWED);
                    assertThat(exception.getMessage()).contains("nothing earlier");
                });
    }

    @Test
    void aRewindAfterAnInputIsAnsweredWithNoNegativeEventCount() throws Exception {
        List<String> parts = eightBitSwitchToLed();
        DocumentSummary summary = summary();
        api.pause(summary.id());
        api.history(summary.id(), Optional.of(true));
        api.step(summary.id(), StepKind.DURATION, 50, 0);
        SimulationReceipt set = api.setInputs(summary.id(), summary().version(), null,
                List.of(new InputValue(parts.get(0), "0x5A")));

        SimulationReceipt back = api.step(summary.id(), StepKind.PREVIOUS_EVENT, 1, 0);

        assertThat(back.outcome()).isEqualTo(SimulationReceipt.Outcome.COMPLETED);
        assertThat(Long.parseLong(back.time())).isLessThanOrEqualTo(Long.parseLong(set.time()));
        assertThat(back.eventsProcessed()).isNotNegative();
        assertThat(back.history()).hasValueSatisfying(history -> assertThat(history.cursorTime())
                .isPresent());
    }

    @Test
    void aRewindWhileRunningIsBusyAndTheAiUsesTheUsersLimit() throws Exception {
        OpenDocument counter = example("counter-4-bits");
        DocumentId id = summary().id();

        api.history(id, Optional.of(true));

        assertThat(counter.requestHistorySummary().get(10, TimeUnit.SECONDS).limitBytes())
                .isEqualTo(AppPreferences.DEFAULT_HISTORY_LIMIT_BYTES);
        SwingUtilities.invokeAndWait(() -> { });
        assertThat(counter.keepsHistory()).as("the AI's switch is the circuit's, the check item's").isTrue();
        assertError(() -> api.step(id, StepKind.PREVIOUS_EVENT, 1, 0), AutomationError.SIMULATION_BUSY);
    }

    private static final PinReference FIRST_COUNTER_BIT = new PinReference("c12", "in", 0);
    private static final PinReference LAST_COUNTER_BIT = new PinReference("c58", "in", 0);

    private DocumentId pausedRestartedCounter(boolean history) throws Exception {
        example("counter-4-bits");
        DocumentId counter = summary().id();
        api.pause(counter);
        api.restart(counter);
        if (history) {
            api.history(counter, Optional.of(true));
        }
        return counter;
    }

    @Test
    void theAiStepsToTheNextChangeOfAWireAndReadsItBeforeAndAfter() throws Exception {
        DocumentId counter = pausedRestartedCounter(false);

        SimulationReceipt first = api.step(counter, StepKind.NEXT_WIRE_CHANGE, 1, 0, Optional.of(FIRST_COUNTER_BIT));
        SimulationReceipt three = api.step(counter, StepKind.NEXT_WIRE_CHANGE, 3, 0, Optional.of(FIRST_COUNTER_BIT));

        assertThat(first.outcome()).isEqualTo(SimulationReceipt.Outcome.COMPLETED);
        assertThat(first.wireChange()).hasValueSatisfying(change -> {
            assertThat(change.outcome()).isEqualTo(NetChangeReport.Outcome.FOUND);
            assertThat(change.found()).isEqualTo(1);
            assertThat(change.before().bits()).isEqualTo("0");
            assertThat(change.after().bits()).isEqualTo("1");
        });
        assertThat(three.wireChange()).hasValueSatisfying(change -> assertThat(change.found()).isEqualTo(3));
        assertThat(Long.parseLong(three.time())).isGreaterThan(Long.parseLong(first.time()));
        assertThat(read(counter, "c12", "in")).isEqualTo(three.wireChange().orElseThrow().after().bits());
    }

    @Test
    void theAiGoesBackToThePreviousChangeOfAWireAndReadsItForwardInTime() throws Exception {
        DocumentId counter = pausedRestartedCounter(true);
        SimulationReceipt forward = api.step(counter, StepKind.NEXT_WIRE_CHANGE, 2, 0,
                Optional.of(FIRST_COUNTER_BIT));

        SimulationReceipt back = api.step(counter, StepKind.PREVIOUS_WIRE_CHANGE, 1, 0,
                Optional.of(FIRST_COUNTER_BIT));

        assertThat(back.wireChange()).hasValueSatisfying(change -> {
            assertThat(change.outcome()).isEqualTo(NetChangeReport.Outcome.FOUND);
            assertThat(change.found()).isEqualTo(1);
            assertThat(change.before().bits()).isEqualTo("0");
            assertThat(change.after().bits()).isEqualTo("1");
        });
        assertThat(Long.parseLong(back.time())).isLessThan(Long.parseLong(forward.time()));
        assertThat(back.history()).hasValueSatisfying(history -> assertThat(history.enabled()).isTrue());
    }

    @Test
    void goingBackToAWireChangeWithTheHistoryOffOrNothingEarlierIsRefusedAndNothingMoves() throws Exception {
        DocumentId counter = pausedRestartedCounter(false);
        api.step(counter, StepKind.NEXT_WIRE_CHANGE, 1, 0, Optional.of(FIRST_COUNTER_BIT));
        String timeBefore = api.history(counter, Optional.empty()).time();

        assertThatThrownBy(() -> api.step(counter, StepKind.PREVIOUS_WIRE_CHANGE, 1, 0,
                Optional.of(FIRST_COUNTER_BIT))).isInstanceOfSatisfying(AutomationException.class, exception -> {
                    assertThat(exception.error()).isEqualTo(AutomationError.NOT_ALLOWED);
                    assertThat(exception.getMessage()).contains("history is off");
                });
        api.restart(counter);
        api.history(counter, Optional.of(true));
        assertThatThrownBy(() -> api.step(counter, StepKind.PREVIOUS_WIRE_CHANGE, 1, 0,
                Optional.of(FIRST_COUNTER_BIT))).isInstanceOfSatisfying(AutomationException.class, exception -> {
                    assertThat(exception.error()).isEqualTo(AutomationError.NOT_ALLOWED);
                    assertThat(exception.getMessage()).contains("nothing earlier");
                });
        assertThat(api.history(counter, Optional.empty()).time()).isEqualTo("0");
        assertThat(timeBefore).isNotEqualTo("0");
    }

    @Test
    void asManyChangesAsThereAreEarlierIsASuccessThatSaysHowManyWereFound() throws Exception {
        DocumentId counter = pausedRestartedCounter(true);
        api.step(counter, StepKind.NEXT_WIRE_CHANGE, 2, 0, Optional.of(FIRST_COUNTER_BIT));

        SimulationReceipt back = api.step(counter, StepKind.PREVIOUS_WIRE_CHANGE, 5, 0,
                Optional.of(FIRST_COUNTER_BIT));

        assertThat(back.wireChange()).hasValueSatisfying(change -> {
            assertThat(change.found()).as("the change behind the one it stands at").isEqualTo(1);
            assertThat(change.outcome()).isEqualTo(NetChangeReport.Outcome.NOTHING_EARLIER);
        });
    }

    @Test
    void aWireChangeSearchThatRunsOutOfBudgetIsBudgetExceededAndWhileRunningBusy() throws Exception {
        DocumentId counter = pausedRestartedCounter(false);

        SimulationReceipt exceeded = api.step(counter, StepKind.NEXT_WIRE_CHANGE, 1, 3,
                Optional.of(LAST_COUNTER_BIT));

        assertThat(exceeded.outcome()).isEqualTo(SimulationReceipt.Outcome.BUDGET_EXCEEDED);
        assertThat(exceeded.wireChange()).hasValueSatisfying(change ->
                assertThat(change.outcome()).isEqualTo(NetChangeReport.Outcome.STOPPED));
        api.resume(counter);
        assertError(() -> api.step(counter, StepKind.NEXT_WIRE_CHANGE, 1, 0, Optional.of(FIRST_COUNTER_BIT)),
                AutomationError.SIMULATION_BUSY);
    }

    @Test
    void aWireChangeOfAnUnknownPartAnUnknownPinOrAPinJoinedToNothingIsRefused() throws Exception {
        DocumentId counter = pausedRestartedCounter(false);
        AtomicReference<String> floating = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> floating.set(place(open.get(0), StandardComponentTypes.LED, 80, 80,
                Map.of()).id().value()));

        assertError(() -> api.step(counter, StepKind.NEXT_WIRE_CHANGE, 1, 0,
                Optional.of(new PinReference("c9999", "in", 0))), AutomationError.INVALID_REFERENCE);
        assertError(() -> api.step(counter, StepKind.NEXT_WIRE_CHANGE, 1, 0,
                Optional.of(new PinReference("c12", "nope", 0))), AutomationError.INVALID_PIN);
        assertThatThrownBy(() -> api.step(counter, StepKind.NEXT_WIRE_CHANGE, 1, 0,
                Optional.of(new PinReference(floating.get(), "in", 0)))).isInstanceOfSatisfying(
                AutomationException.class, exception -> {
                    assertThat(exception.error()).isEqualTo(AutomationError.NOT_ALLOWED);
                    assertThat(exception.getMessage()).contains("joined to no wire");
                });
    }

    @Test
    void aWireNothingDrivesIsRefusedInsteadOfRunningToTheLimit() throws Exception {
        OpenDocument document = new OpenDocument(new cl.almejo.vsim.core.document.CircuitDocument(), registry, null,
                false);
        open.add(document);
        cl.almejo.vsim.core.document.Component first = place(document, StandardComponentTypes.LED, 0, 0, Map.of());
        cl.almejo.vsim.core.document.Component second = place(document, StandardComponentTypes.LED, 20, 0, Map.of());
        cl.almejo.vsim.core.geometry.GridPoint from = registry.typeOf(first).pinLocation(first, 0);
        cl.almejo.vsim.core.geometry.GridPoint to = registry.typeOf(second).pinLocation(second, 0);
        addWire(document, from.x(), from.y(), to.x(), to.y());
        DocumentId id = summary().id();
        api.pause(id);

        assertThatThrownBy(() -> api.step(id, StepKind.NEXT_WIRE_CHANGE, 1, 0,
                Optional.of(new PinReference(first.id().value(), "in", 0)))).isInstanceOfSatisfying(
                AutomationException.class, exception -> {
                    assertThat(exception.error()).isEqualTo(AutomationError.NOT_ALLOWED);
                    assertThat(exception.getMessage()).contains("Nothing drives");
                });
    }

    @Test
    void aClockEdgeStepIsHalfACycleAndTheReceiptNamesTheEdge() throws Exception {
        example("counter-4-bits");
        DocumentId counter = summary().id();
        api.pause(counter);
        api.restart(counter);

        SimulationReceipt rising = api.step(counter, StepKind.NEXT_CLOCK_EDGE, 1, 0);
        SimulationReceipt falling = api.step(counter, StepKind.NEXT_CLOCK_EDGE, 1, 0);
        SimulationReceipt cycle = api.step(counter, StepKind.NEXT_CLOCK_CYCLE, 1, 0);
        SimulationReceipt notAnEdge = api.step(counter, StepKind.NEXT_EVENT, 1, 0);

        assertThat(rising.clockEdge()).contains(ClockEdge.RISING);
        assertThat(falling.clockEdge()).contains(ClockEdge.FALLING);
        assertThat(Long.parseLong(falling.time())).isGreaterThan(Long.parseLong(rising.time()));
        assertThat(cycle.clockEdge()).contains(ClockEdge.FALLING);
        assertThat(Long.parseLong(cycle.time()) - Long.parseLong(falling.time()))
                .as("a whole period, more than the time high")
                .isGreaterThan(Long.parseLong(falling.time()) - Long.parseLong(rising.time()));
        assertThat(notAnEdge.clockEdge()).isEmpty();
    }

    @Test
    void aFreeRunningClockStopsAtTheBudgetAndTheUserCanStillRunAndPause() throws Exception {
        example("counter-4-bits");
        DocumentId counter = summary().id();
        api.pause(counter);

        SimulationReceipt receipt = api.step(counter, StepKind.DURATION, 1_000_000_000L, 1_000);

        assertThat(receipt.budgetExceeded()).isTrue();
        assertThat(receipt.eventsProcessed()).isEqualTo(1_000);
        assertThat(Long.parseLong(receipt.time())).isLessThan(1_000_000_000L);
        assertThat(receipt.running()).isFalse();
        assertThat(api.resume(counter).running()).isTrue();
        assertThat(api.pause(counter).running()).isFalse();
    }

    @Test
    void aReceiptOfACircuitChangedMeanwhileSaysWhichVersionItDescribes() throws Exception {
        OpenDocument document = example("adder-4-bits");
        DocumentSummary adder = summary();
        AtomicReference<CompletableFuture<SimulationReceipt>> pending = new AtomicReference<>();

        SwingUtilities.invokeAndWait(() -> {
            pending.set(host.simulate(new SimulationRequest.Pause(adder.id())));
            // queued behind the request's own EDT step, so it lands before the receipt is written
            SwingUtilities.invokeLater(() ->
                    place(document, StandardComponentTypes.BUFFER, 60, 60,
                    Map.of(StandardComponentTypes.NEGATE, true)));
        });
        SimulationReceipt receipt = pending.get().get(10, TimeUnit.SECONDS);

        assertThat(receipt.version()).isEqualTo(adder.version());
        assertThat(receipt.currentVersion()).isEqualTo(summary().version());
        assertThat(receipt.stale()).isTrue();
    }

    @Test
    void theEditorThreadNeverWaitsForTheSimulationAndAClosedOneAnswersDocumentClosed() throws Exception {
        OpenDocument document = example("adder-4-bits");
        DocumentId adder = summary().id();
        document.close(); // its simulation thread will never run the request

        CompletableFuture<SimulationReceipt> receipt = host.simulate(new SimulationRequest.Pause(adder));
        long start = System.nanoTime();
        SwingUtilities.invokeAndWait(() -> { });

        assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)).isLessThan(2_000);
        assertThat(receipt).failsWithin(5, TimeUnit.SECONDS)
                .withThrowableOfType(java.util.concurrent.ExecutionException.class)
                .havingCause().isInstanceOfSatisfying(cl.almejo.vsim.automation.AutomationException.class,
                        refusal -> assertThat(refusal.error())
                                .isEqualTo(cl.almejo.vsim.automation.AutomationError.DOCUMENT_CLOSED));
    }

    @Test
    void theCarryOfTheFourBitAdderInEveryRowOfItsTable() throws Exception {
        example("adder-4-bits");
        DocumentSummary adder = summary();

        TruthTableView table = api.truthTable(adder.id(), Set.of(), 0, 1_000_000);

        assertThat(table.budgetExceeded()).isFalse();
        assertThat(table.totalRows()).isEqualTo(512);
        assertThat(table.rows()).hasSize(512);
        assertThat(table.version()).isEqualTo(adder.version());
        List<String> names = table.inputs().stream().map(TruthTableView.ColumnView::name).toList();
        for (TruthTableView.RowView row : table.rows()) {
            int first = 0;
            int second = 0;
            int carryIn = 0;
            for (int column = 0; column < names.size(); column++) {
                String name = names.get(column);
                int bit = row.inputs().get(column).equals("1") ? 1 : 0;
                if (name.equals("Cin")) {
                    carryIn = bit;
                } else if (name.startsWith("A")) {
                    first |= bit << Integer.parseInt(name.substring(1));
                } else {
                    second |= bit << Integer.parseInt(name.substring(1));
                }
            }
            assertThat(row.outputs()).as("%d + %d + %d", first, second, carryIn)
                    .containsExactly(first + second + carryIn >= 16 ? "1" : "0");
        }
    }

    @Test
    void aCounterHasNoTruthTable() throws Exception {
        example("counter-4-bits");

        assertError(() -> api.truthTable(summary().id(), Set.of(), 0, 0), AutomationError.NOT_ALLOWED);
    }

    @Test
    void unknownCircuitsElementsAndPinsAreRefused() throws Exception {
        example("adder-4-bits");
        DocumentId adder = summary().id();

        assertError(() -> api.pause(new DocumentId("circuit-99")), AutomationError.INVALID_REFERENCE);
        assertError(() -> api.readSignals(adder, List.of(new PinReference("ghost", "in", 0))),
                AutomationError.INVALID_REFERENCE);
        assertThatThrownBy(() -> api.readSignals(adder, List.of(new PinReference(ADDER_CARRY_LED, "out", 0))))
                .isInstanceOfSatisfying(AutomationException.class, exception -> {
                    assertThat(exception.error()).isEqualTo(AutomationError.INVALID_PIN);
                    assertThat(exception.recovery()).containsEntry("pins", List.of("in"));
                });
        assertError(() -> api.truthTable(adder, Set.of("ghost"), 0, 0), AutomationError.INVALID_REFERENCE);
    }

    @Test
    void aRestartGoesBackToTimeZero() throws Exception {
        example("counter-4-bits");
        DocumentId counter = summary().id();
        api.pause(counter);
        api.step(counter, StepKind.DURATION, 700, 0);

        SimulationReceipt receipt = api.restart(counter);

        assertThat(receipt.time()).isEqualTo("0");
        assertThat(receipt.running()).isFalse();
        assertThat(receipt.outcome()).isEqualTo(SimulationReceipt.Outcome.COMPLETED);
    }

    @Test
    void aPinJoinedToNothingIsReadOnItsOwnNet() throws Exception {
        OpenDocument document = example("adder-4-bits");
        DocumentSummary before = summary();
        AtomicReference<String> gate = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() ->
                gate.set(place(document, StandardComponentTypes.BUFFER, 80, 80,
                Map.of(StandardComponentTypes.NEGATE, true))
                .id().value()));
        api.pause(before.id());
        api.step(before.id(), StepKind.NEXT_EVENT, 100, 0);

        assertThat(read(before.id(), gate.get(), "out")).as("NOT of a floating input").isNotEmpty();
        assertThat(api.readSignals(before.id(), List.of(new PinReference(gate.get(), "in", 0))).signals().get(0)
                .highImpedanceMask()).isEqualTo("1");
        assertThat(new DocumentVersion(before.version().value() + 1)).isEqualTo(summary().version());
    }

    /** The counter played backwards slowly from t = 3000, the history's cursor already behind. */
    private OpenDocument counterPlayingBackward(DocumentId id, OpenDocument counter) throws Exception {
        api.history(id, Optional.of(true));
        api.pause(id);
        api.step(id, StepKind.DURATION, 3_000, 1_000_000);
        waitUntil(() -> counter.latestSnapshot()
                .time() >= 3_000); // the step is answered before its instant is published
        long start = counter.latestSnapshot().time();
        SwingUtilities.invokeAndWait(counter::playBackward);
        waitUntil(() -> counter.playingBackward() && counter.latestSnapshot().time() < start - 20);
        // An instant is published a moment before the document is told of it: once another one shows, it was told of
        // this one, and after the event thread it has followed it. A pause then stops at an instant, not where it
        // began.
        long shown = counter.latestSnapshot().time();
        waitUntil(() -> counter.latestSnapshot().time() < shown);
        SwingUtilities.invokeAndWait(() -> { });
        return counter;
    }

    @Test
    void readingWhileTheUserPlaysBackwardLeavesItPlayingAndAStepIsBusy() throws Exception {
        OpenDocument counter = example("counter-4-bits");
        DocumentId id = summary().id();
        counterPlayingBackward(id, counter);

        SimulationReceipt status = api.history(id, Optional.empty());
        read(id, "c1", "out");
        for (StepKind kind : StepKind.values()) {
            Optional<PinReference> pin = kind.watchesWire() ? Optional.of(FIRST_COUNTER_BIT) : Optional.empty();
            assertError(() -> api.step(id, kind, 1, 0, pin), AutomationError.SIMULATION_BUSY);
        }

        assertThat(counter.playingBackward()).isTrue();
        assertThat(status.running()).isTrue();
        assertThat(status.history()).hasValueSatisfying(history -> assertThat(
                Long.parseLong(history.cursorTime().orElseThrow())).isLessThan(
                Long.parseLong(history.headTime().orElseThrow())));
    }

    @Test
    void pausingWhileTheUserPlaysBackwardPausesAtTheInstantShown() throws Exception {
        OpenDocument counter = example("counter-4-bits");
        DocumentId id = summary().id();
        counterPlayingBackward(id, counter);
        long before = counter.latestSnapshot().time();

        SimulationReceipt paused = api.pause(id);

        assertThat(counter.playingBackward()).isFalse();
        assertThat(paused.running()).isFalse();
        assertThat(Long.parseLong(paused.time())).isLessThanOrEqualTo(before).isGreaterThan(before - 1_000);
        assertThat(paused.history().orElseThrow().cursorTime()).contains(paused.time());
        assertThat(api.step(id, StepKind.PREVIOUS_EVENT, 1, 0).outcome())
                .isEqualTo(SimulationReceipt.Outcome.COMPLETED);
    }
}
