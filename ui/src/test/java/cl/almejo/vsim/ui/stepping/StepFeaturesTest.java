package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.command.AddElementsCommand;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.BreakpointTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.simulation.ClockEdge;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.simulation.StepResult;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.actions.TextPrompt;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.icons.Icons;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.waveform.WaveformPanel;
import cl.almejo.vsim.ui.waveform.WaveformsExtension;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.perform;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static cl.almejo.vsim.ui.UiTestSupport.waitUntil;
import static org.assertj.core.api.Assertions.assertThat;

class StepFeaturesTest {

    private static final TextPrompt NO_ANSWER = (parent, title, message, initialText) -> Optional.empty();

    private final AtomicLong clock = new AtomicLong();
    private OpenDocument openDocument;
    private EditorView view;
    private StepFeatures features;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                AppPreferences.inMemory(), new ComponentLibrary(),
                List.of(new WaveformsExtension(NO_ANSWER, (parent, message) -> { })));
        view = new EditorView(openDocument, services, NO_WINDOW);
        features = new StepFeatures(view, clock::get);
    }

    @AfterEach
    void close() {
        features.dispose();
        view.dispose();
        openDocument.close();
    }

    private Wire addWire(int x1, int y1, int x2, int y2) {
        Wire wire = new Wire(openDocument.document().newWireId(), new GridPoint(x1, y1), new GridPoint(x2, y2));
        openDocument.execute(new AddElementsCommand(List.of(wire)));
        return wire;
    }

    /** What the canvas frame timer does on screen: hand the latest snapshot to the listeners. */
    private void showLatestSnapshot() {
        features.snapshotPublished(openDocument.latestSnapshot());
    }

    /** Waits until every request so far is published, then checks that it made step {@code sequence}. */
    private void awaitStep(long sequence) {
        awaitSimulation(openDocument);
        assertThat(openDocument.latestStep()).hasValueSatisfying(
                report -> assertThat(report.sequence()).isEqualTo(sequence));
    }

    /** Lets the running simulation settle (pausing at once would leave events pending), then pauses. */
    private void settleThenPause() {
        waitUntil(() -> openDocument.latestSnapshot().token() == openDocument.netlistToken()
                && openDocument.latestSnapshot().running() && openDocument.latestNextEventTime().isEmpty());
        perform(view.actions().pause());
        assertThat(awaitSimulation(openDocument).running()).isFalse();
        showLatestSnapshot();
    }

    /** Every step button, as its action says: enabled or not, always there, with the reason in its tooltip. */
    private void assertStepButtons(boolean enabled, String reason) {
        for (JButton button : List.of(features.advanceButton(), features.clockEdgeButton(),
                features.clockCycleButton())) {
            assertThat(button.isVisible()).as("always there (I2)").isTrue();
            assertThat(button.isEnabled()).isEqualTo(enabled);
            assertThat(button.getAction().isEnabled()).as("menu items and keys too").isEqualTo(enabled);
            assertThat(Actions.disabledReason(button.getAction()).orElse("")).isEqualTo(reason);
            assertThat(button.getToolTipText()).endsWith(reason);
        }
    }

    @Test
    void pausingTurnsTheStepsOnAndPlayTurnsThemOffSayingToPauseFirst() {
        place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of("time-up", 3, "time-down", 2));
        awaitSimulation(openDocument);
        showLatestSnapshot();
        assertStepButtons(false, "Pausa la simulación primero");

        perform(view.actions().pause());
        awaitSimulation(openDocument);
        showLatestSnapshot();

        assertStepButtons(true, "");
        assertThat(features.advanceButton().getIcon()).isSameAs(Icons.get(StepIcons.ADVANCE, Icons.TOOLBAR_SIZE));
        assertThat(features.status().getText()).as("a plain pause says nothing new").isEmpty();

        perform(view.actions().start());
        awaitSimulation(openDocument);
        showLatestSnapshot();

        assertStepButtons(false, "Pausa la simulación primero");
    }

    @Test
    void theStepTextShowsAfterAStepAndGoesOnPlayAndAPauseAfterItShowsNone() {
        place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of("time-up", 3, "time-down", 2));
        perform(view.actions().pause());
        awaitSimulation(openDocument);
        showLatestSnapshot();
        perform(features.clockEdgeAction());
        awaitStep(1);
        showLatestSnapshot();
        assertThat(features.status().getText()).startsWith("t = ").contains("(+").contains("flanco de")
                .contains("próximo evento");

        perform(view.actions().start());
        awaitSimulation(openDocument);
        showLatestSnapshot();
        assertThat(features.status().getText()).as("running").isEmpty();

        perform(view.actions().pause());
        awaitSimulation(openDocument);
        showLatestSnapshot();
        assertThat(features.status().getText()).as("paused with no step since").isEmpty();
    }

    @Test
    void aPauseTheSimulationMakesByItselfAlsoTurnsTheStepsOn() {
        openDocument.setPauseOnShortCircuit(true);
        place(openDocument, StandardComponentTypes.CLOCK, 0, 12, Map.of());
        place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of(StandardComponentTypes.VALUE, "1")); // (4,1)
        place(openDocument, StandardComponentTypes.SWITCH, 0, 6, Map.of(StandardComponentTypes.VALUE, "0")); // (4,7)
        awaitSimulation(openDocument);
        assertThat(openDocument.latestSnapshot().running()).isTrue();

        addWire(4, 1, 4, 7); // two drivers that disagree
        waitUntil(() -> !openDocument.latestSnapshot().running());
        showLatestSnapshot();

        assertStepButtons(true, "");
        assertThat(features.status().getText()).as("nobody stepped").isEmpty();
    }

    @Test
    void aPuntoDeParadaAlsoTurnsTheStepsOn() {
        place(openDocument, StandardComponentTypes.CLOCK, 0, 12, Map.of());
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0,
                Map.of(StandardComponentTypes.VALUE, "0")); // out (4,1)
        place(openDocument, BreakpointTypes.BREAKPOINT, 4, 0,
                Map.of(StandardComponentTypes.WIDTH, 1, StandardComponentTypes.VALUE, "1")); // in (4,1)
        awaitSimulation(openDocument);
        assertThat(openDocument.latestSnapshot().running()).isTrue();

        openDocument.interact(toggle.id());
        waitUntil(() -> !openDocument.latestSnapshot().running());
        showLatestSnapshot();

        assertThat(openDocument.latestPauseNotice()).isPresent();
        assertStepButtons(true, "");
    }

    @Test
    void theStatusLabelTakesNoWidthUntilAStepAndSitsAtTheEndOfTheSimulationGroup() {
        assertThat(features.status().getPreferredSize().width).as("empty: no room reserved").isZero();
        java.util.List<java.awt.Component> bar = java.util.List.of(view.toolBar().getComponents());
        int separator = 0;
        while (!"toolbarEndGroupSeparator".equals(bar.get(separator).getName())) {
            separator++;
        }
        assertThat(bar.get(separator - 1)).as("after the speed and the rest, before the last group")
                .isSameAs(features.status());

        place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of());
        perform(view.actions().pause());
        perform(features.clockEdgeAction());
        awaitStep(1);
        showLatestSnapshot();

        assertThat(features.status().getText()).isNotEmpty();
        assertThat(features.status().getPreferredSize().width).as("room for the usual text").isGreaterThan(100);
    }

    @Test
    void withNoStepTheSpeedSitsRightAfterTheLastStepButtonAndNothingGoesToTheOverflowButton() {
        javax.swing.JToolBar toolBar = view.toolBar();
        int width = toolBar.getPreferredSize().width + 40; // everything fits, with room to spare
        toolBar.setSize(width, toolBar.getPreferredSize().height);
        toolBar.doLayout();
        java.awt.Component speed = java.util.Arrays.stream(toolBar.getComponents())
                .filter(javax.swing.JComboBox.class::isInstance).findFirst().orElseThrow();
        assertThat(speed.getWidth()).as("the speed is on the bar").isPositive();
        assertThat(java.util.Arrays.stream(toolBar.getComponents())
                .filter(child -> "toolbarOverflow".equals(child.getName())).noneMatch(java.awt.Component::isVisible))
                .isTrue();
        // the gap between the last step button and the speed is the speed's own label icon, not a reserved status
        int lastStepEnd = features.clockCycleButton().getX() + features.clockCycleButton().getWidth();
        assertThat(speed.getX() - lastStepEnd).as("normal space between them").isLessThan(40);
    }

    @Test
    void avanzarIsEnabledOnlyWhilePausedWithAnEventPending() {
        place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of());
        waitUntil(() -> openDocument.latestNextEventTime().isPresent());

        features.snapshotPublished(SimulationSnapshot.EMPTY.withRunning(true));
        assertThat(features.advanceAction().isEnabled()).as("running").isFalse();
        features.snapshotPublished(SimulationSnapshot.EMPTY);
        assertThat(features.advanceAction().isEnabled()).as("paused with a clock").isTrue();
        assertThat(features.advanceButton().isEnabled()).as("the toolbar button too").isTrue();
    }

    @Test
    void aStableCircuitDisablesAvanzarAndSaysSo() {
        settleThenPause();

        assertThat(features.advanceAction().isEnabled()).isFalse();
        assertThat(Actions.disabledReason(features.advanceAction()))
                .contains("Sin eventos pendientes: el circuito está estable");
    }

    @Test
    void aClickAndEachAdvanceLightTheirWiresAndTheAdvanceMovesTheWaveformCursor() {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of());  // out (4,1)
        Wire input = addWire(4, 1, 8, 1);
        place(openDocument, StandardComponentTypes.BUFFER, 8, -1, Map.of(StandardComponentTypes.NEGATE, true));                       // (8,1) → (12,1)
        Wire output = addWire(12, 1, 16, 1);
        view.bottomDock().showDock();
        WaveformPanel panel = (WaveformPanel) view.bottomDock().content().orElseThrow();
        settleThenPause();
        long before = openDocument.latestSnapshot().time();

        openDocument.interact(toggle.id());
        awaitStep(1);
        clock.set(1_000);
        showLatestSnapshot();
        assertThat(features.overlay().current()).hasValueSatisfying(highlight -> {
            assertThat(highlight.wires()).isEqualTo(Set.of(input.id()));
            assertThat(highlight.startNanos()).isEqualTo(1_000);
        });
        assertThat(features.advanceAction().isEnabled()).isTrue();
        assertThat(features.status().getText()).as("a paused click is a step: what comes next")
                .contains("próximo evento");
        assertThat(panel.cursorTime()).as("time did not move").isEmpty();

        perform(features.advanceAction());
        awaitStep(2);
        assertThat(openDocument.latestSnapshot().time()).isEqualTo(before + 1);
        showLatestSnapshot();
        assertThat(features.overlay().current().orElseThrow().wires()).isEqualTo(Set.of(output.id()));
        assertThat(features.status().getText()).isEqualTo("Sin eventos pendientes: el circuito está estable");
        assertThat(panel.cursorTime()).hasValue(before + 1);

        long glowStart = features.overlay().current().orElseThrow().startNanos();
        showLatestSnapshot();
        assertThat(features.overlay().current().orElseThrow().startNanos()).as("the same step glows once")
                .isEqualTo(glowStart);
    }

    @Test
    void aClickWhilePausedGlowsButLeavesTheWaveformCursor() {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of());  // out (4,1)
        Wire input = addWire(4, 1, 8, 1);
        view.bottomDock().showDock();
        WaveformPanel panel = (WaveformPanel) view.bottomDock().content().orElseThrow();
        waitUntil(() -> openDocument.latestSnapshot().token() == openDocument.netlistToken()
                && openDocument.latestSnapshot().running() && openDocument.latestNextEventTime().isEmpty());
        openDocument.pause();
        assertThat(awaitSimulation(openDocument).running()).isFalse();
        showLatestSnapshot();
        long reading = openDocument.latestSnapshot().time() + 1_000; // the user reads another part of the trace
        panel.placeCursorAtTime(reading);

        openDocument.interact(toggle.id());
        awaitStep(1);
        clock.set(1_000);
        showLatestSnapshot();

        assertThat(features.overlay().current()).as("the click still glows")
                .hasValueSatisfying(highlight -> assertThat(highlight.wires()).isEqualTo(Set.of(input.id())));
        assertThat(panel.cursorTime()).as("time did not move: the cursor stays")
                .hasValue(reading);
    }

    @Test
    void disposeTakesEverythingBack() {
        int toolBarItems = view.toolBar().getComponentCount();
        int menuItems = view.menu(MenuId.SIMULATION).getMenuComponentCount();

        features.dispose();
        features.dispose();

        assertThat(view.toolBar().getComponentCount()).isEqualTo(toolBarItems - 5);
        assertThat(view.menu(MenuId.SIMULATION).getMenuComponentCount())
                .isEqualTo(menuItems - 3);
        assertThat(view.shortcutActions()).doesNotContainKeys("simulation.advance",
                "simulation.advanceToClockEdge", "simulation.advanceClockCycle");
        assertThat(features.overlay().isTimerRunning()).isFalse();
    }

    @Test
    void theComponentsAboutToChangeAreOutlinedWhilePaused() {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of());  // out (4,1)
        Component first = place(openDocument, StandardComponentTypes.BUFFER, 4, -1, Map.of(StandardComponentTypes.NEGATE, true));     // (4,1) → (8,1)
        Component second = place(openDocument, StandardComponentTypes.BUFFER, 8, -1, Map.of(StandardComponentTypes.NEGATE, true));    // (8,1) → (12,1)
        settleThenPause();
        assertThat(features.pendingOverlay().current().components()).isEmpty();

        openDocument.interact(toggle.id());
        awaitStep(1);
        showLatestSnapshot();
        assertThat(features.pendingOverlay().current().components()).containsExactly(first.id());
        assertThat(features.pendingOverlay().current().matches(openDocument.netlistToken())).isTrue();

        perform(features.advanceAction());
        awaitStep(2);
        showLatestSnapshot();
        assertThat(features.pendingOverlay().current().components()).containsExactly(second.id());

        perform(features.advanceAction());
        awaitStep(3);
        showLatestSnapshot();
        assertThat(features.pendingOverlay().current().components()).as("stable").isEmpty();

        features.snapshotPublished(SimulationSnapshot.EMPTY.withRunning(true));
        assertThat(features.pendingOverlay().current()).isEqualTo(PendingOutline.NONE);
        features.dispose();
        assertThat(features.pendingOverlay().current()).isEqualTo(PendingOutline.NONE);
    }

    @Test
    void theNextClockEdgeNeedsAClockAndAPausedSimulation() {
        features.snapshotPublished(SimulationSnapshot.EMPTY);
        assertThat(features.clockEdgeAction().isEnabled()).as("no clock").isFalse();
        assertThat(features.clockEdgeButton().isEnabled()).isFalse();
        assertThat(features.clockCycleAction().isEnabled()).as("no clock").isFalse();
        assertThat(features.clockCycleButton().isEnabled()).isFalse();

        Component clock = place(openDocument, StandardComponentTypes.CLOCK, 0, 0,
                Map.of("time-up", 3, "time-down", 2));
        features.snapshotPublished(SimulationSnapshot.EMPTY.withRunning(true));
        assertThat(features.clockEdgeAction().isEnabled()).as("running").isFalse();
        assertThat(features.clockCycleAction().isEnabled()).as("running").isFalse();
        perform(view.actions().pause());
        assertThat(awaitSimulation(openDocument).running()).isFalse();
        showLatestSnapshot();
        assertThat(features.clockEdgeAction().isEnabled()).isTrue();
        assertThat(features.clockEdgeButton().isEnabled()).isTrue();
        assertThat(features.clockCycleAction().isEnabled()).isTrue();
        assertThat(features.clockCycleButton().isEnabled()).isTrue();

        perform(features.clockEdgeAction());
        awaitStep(1);
        StepResult edge = openDocument.latestStep().orElseThrow().result();
        assertThat(openDocument.latestSnapshot().time()).isEqualTo(edge.time());
        assertThat(edge.time()).isGreaterThan(edge.fromTime());
        ClockEdge expected = openDocument.latestSnapshot().componentState(clock.id().value())
                .equals(new VisibleState.ClockState(Value.ONE)) ? ClockEdge.RISING : ClockEdge.FALLING;
        assertThat(edge.edge()).as("the edge it stopped right after").contains(expected);
        String clockNet = openDocument.netlist().netForPin(new PinRef(clock.id(), 0)).orElseThrow().id().value();
        assertThat(edge.changedNets()).contains(clockNet);
    }

    @Test
    void aClockCycleStopsRightAfterTheClockFell() {
        Component clock = place(openDocument, StandardComponentTypes.CLOCK, 0, 0,
                Map.of("time-up", 3, "time-down", 2));
        perform(view.actions().pause());
        assertThat(awaitSimulation(openDocument).running()).isFalse();
        showLatestSnapshot();

        perform(features.clockCycleAction());
        awaitStep(1);
        perform(features.clockCycleAction());
        awaitStep(2);

        StepResult cycle = openDocument.latestStep().orElseThrow().result();
        assertThat(cycle.edge()).contains(ClockEdge.FALLING);
        assertThat(cycle.time() - cycle.fromTime()).as("one full period").isEqualTo(5);
        assertThat(openDocument.latestSnapshot().componentState(clock.id().value()))
                .as("stopped right after the clock fell").isEqualTo(new VisibleState.ClockState(Value.ZERO));
    }

    @Test
    void reiniciarClearsTheGlowAndTheOutlineFollowsTheNewTime() {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of());  // out (4,1)
        addWire(4, 1, 8, 1);
        place(openDocument, StandardComponentTypes.BUFFER, 8, -1, Map.of(StandardComponentTypes.NEGATE, true));                       // (8,1) → (12,1)
        settleThenPause();
        assertThat(openDocument.latestSnapshot().time()).as("the NOT gate settled after t = 0").isPositive();
        openDocument.interact(toggle.id());
        awaitStep(1);
        showLatestSnapshot();
        assertThat(features.overlay().current()).isPresent();

        perform(view.actions().restart());
        assertThat(awaitSimulation(openDocument).time()).isZero();
        showLatestSnapshot();

        assertThat(features.overlay().current()).as("time went back: the old glow is gone").isEmpty();
        assertThat(features.pendingOverlay().current().matches(openDocument.netlistToken())).isTrue();
    }

    /** With «Animaciones: No» a step lit with no fade: a switch, its wire and a NOT gate, paused, one click. */
    private void stepWithAnimationsOff() {
        view.services().preferences().setAnimations(false);
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of());  // out (4,1)
        addWire(4, 1, 8, 1);
        place(openDocument, StandardComponentTypes.BUFFER, 8, -1, Map.of(StandardComponentTypes.NEGATE, true));
        settleThenPause();
        openDocument.interact(toggle.id());
        awaitStep(1);
        clock.set(1_000);
        showLatestSnapshot();
        clock.set(60_000_000_000L);
        showLatestSnapshot();
        assertThat(features.overlay().current()).as("with «No» the outline stays while paused").isPresent();
    }

    @Test
    void withAnimationsOffPlayClearsTheStepOutline() {
        stepWithAnimationsOff();

        perform(view.actions().start());
        assertThat(awaitSimulation(openDocument).running()).isTrue();
        showLatestSnapshot();

        assertThat(features.overlay().current()).as("running again: the wires' values no longer match the outline")
                .isEmpty();
    }

    @Test
    void playClearsAGlowStillFading() {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of());  // out (4,1)
        addWire(4, 1, 8, 1);
        settleThenPause();
        openDocument.interact(toggle.id());
        awaitStep(1);
        showLatestSnapshot();
        assertThat(features.overlay().current()).isPresent();

        perform(view.actions().start());
        assertThat(awaitSimulation(openDocument).running()).isTrue();
        showLatestSnapshot();

        assertThat(features.overlay().current()).isEmpty();
    }

    @Test
    void aFixedStepLightsWhatChangedInTheJumpAndMovesTheWaveformCursor() {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of());  // out (4,1)
        addWire(4, 1, 8, 1);
        place(openDocument, StandardComponentTypes.BUFFER, 8, -1, Map.of(StandardComponentTypes.NEGATE, true));                       // (8,1) → (12,1)
        Wire output = addWire(12, 1, 16, 1);
        view.bottomDock().showDock();
        WaveformPanel panel = (WaveformPanel) view.bottomDock().content().orElseThrow();
        waitUntil(() -> openDocument.latestSnapshot().token() == openDocument.netlistToken()
                && openDocument.latestSnapshot().running() && openDocument.latestNextEventTime().isEmpty());
        openDocument.pause();
        assertThat(awaitSimulation(openDocument).running()).isFalse();
        long before = openDocument.latestSnapshot().time();
        openDocument.interact(toggle.id());
        awaitStep(1);

        perform(view.actions().step());
        awaitStep(2);
        assertThat(openDocument.latestSnapshot().time()).isEqualTo(before + 10);
        clock.set(5_000);
        showLatestSnapshot();

        assertThat(features.overlay().current()).hasValueSatisfying(highlight -> {
            assertThat(highlight.wires()).isEqualTo(Set.of(output.id()));
            assertThat(highlight.startNanos()).isEqualTo(5_000);
        });
        assertThat(panel.cursorTime()).as("time moved: the cursor follows")
                .hasValue(before + 10);
    }

    @Test
    void theGlowBelongsToTheNetlistOfTheSnapshotThatCarriedTheStep() {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of());  // out (4,1)
        addWire(4, 1, 8, 1);
        place(openDocument, StandardComponentTypes.BUFFER, 8, -1, Map.of(StandardComponentTypes.NEGATE, true));                       // (8,1) → (12,1)
        settleThenPause();
        openDocument.interact(toggle.id());
        awaitStep(1);
        SimulationSnapshot carrier = openDocument.latestSnapshot();
        addWire(12, 1, 16, 1); // the circuit changes before the canvas shows the carrier

        features.snapshotPublished(carrier);

        assertThat(features.overlay().current()).hasValueSatisfying(highlight -> {
            assertThat(highlight.netlistToken()).isEqualTo(carrier.token());
            assertThat(highlight.matches(openDocument.netlistToken())).isFalse();
        });
    }

    @Test
    void aStepPublishedAfterTheShownSnapshotWasReadGlowsWithItsOwnSnapshot() {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of());  // out (4,1)
        addWire(4, 1, 8, 1);
        place(openDocument, StandardComponentTypes.BUFFER, 8, -1, Map.of(StandardComponentTypes.NEGATE, true));                       // (8,1) → (12,1)
        Wire output = addWire(12, 1, 16, 1);
        settleThenPause();
        SimulationSnapshot older = openDocument.latestSnapshot();
        openDocument.interact(toggle.id());
        perform(features.advanceAction());
        awaitStep(2);
        assertThat(openDocument.latestSnapshot().time()).isEqualTo(older.time() + 1);

        // the canvas frame read its snapshot just before the simulation thread published the step
        features.snapshotPublished(older);
        assertThat(features.overlay().current()).as("not with a snapshot older than the step").isEmpty();

        showLatestSnapshot();
        assertThat(features.overlay().current()).as("the step's own snapshot shows it")
                .hasValueSatisfying(highlight -> assertThat(highlight.wires()).isEqualTo(Set.of(output.id())));
    }

    @Test
    void aStepNotShownBeforeReiniciarIsNeverShown() {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of());  // out (4,1)
        addWire(4, 1, 8, 1);
        place(openDocument, StandardComponentTypes.BUFFER, 8, -1, Map.of(StandardComponentTypes.NEGATE, true));                       // (8,1) → (12,1)
        settleThenPause();
        SimulationSnapshot older = openDocument.latestSnapshot();
        openDocument.interact(toggle.id());
        perform(features.advanceAction());
        awaitStep(2);
        assertThat(openDocument.latestSnapshot().time()).isEqualTo(older.time() + 1);
        features.snapshotPublished(older);

        perform(view.actions().restart());
        assertThat(awaitSimulation(openDocument).time()).isZero();
        showLatestSnapshot();

        assertThat(features.overlay().current()).as("the old timeline's step is gone").isEmpty();
    }
}
