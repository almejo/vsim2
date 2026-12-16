package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.simulation.SimulationSpeeds;
import cl.almejo.vsim.core.simulation.StepResult;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.perform;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static cl.almejo.vsim.ui.UiTestSupport.texts;
import static cl.almejo.vsim.ui.UiTestSupport.waitUntil;
import static org.assertj.core.api.Assertions.assertThat;

/** «Volver atrás» in one editor view (spec 2026-12-14-volver-atras-design §1, §4.10). */
class RewindFeaturesTest {

    private final List<String> notices = new ArrayList<>();
    private final AppPreferences preferences = AppPreferences.inMemory();
    private OpenDocument openDocument;
    private EditorView view;
    private StepFeatures steps;
    private RewindFeatures features;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                preferences, new ComponentLibrary(), List.of());
        view = new EditorView(openDocument, services, NO_WINDOW);
        steps = new StepFeatures(view, () -> 0L);
        features = new RewindFeatures(view, steps, notices::add);
    }

    @AfterEach
    void close() {
        features.dispose();
        steps.dispose();
        view.dispose();
        openDocument.close();
    }

    private void showLatestSnapshot() {
        features.snapshotPublished(openDocument.latestSnapshot());
    }

    /** A clock, the history on, paused and {@code edges} clock edges taken. */
    private Component clockWithHistoryAndEdges(int edges) {
        Component clock = place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of("time-up", 3, "time-down", 2));
        perform(view.actions().pause()); // paused first: a running clock would leave steps before the oldest
        awaitSimulation(openDocument);
        perform(features.keepHistoryAction());
        awaitSimulation(openDocument);
        for (int edge = 0; edge < edges; edge++) {
            perform(steps.clockEdgeAction());
        }
        awaitSimulation(openDocument);
        showLatestSnapshot();
        return clock;
    }

    private List<Action> rewindActions() {
        return List.of(features.rewindAction(), features.rewindToClockEdgeAction(), features.rewindClockCycleAction());
    }

    private List<JButton> rewindButtons() {
        return List.of(features.rewindButton(), features.rewindToClockEdgeButton(), features.rewindClockCycleButton());
    }

    @Test
    void withTheHistoryOffTheRewindsAreDisabledButStayAndSayHowToTurnItOn() {
        perform(view.actions().pause());
        awaitSimulation(openDocument);
        showLatestSnapshot();

        assertThat(features.keepHistoryAction().getValue(Action.SELECTED_KEY)).isEqualTo(false);
        for (Action action : rewindActions()) {
            assertThat(action.isEnabled()).isFalse();
            assertThat(Actions.disabledReason(action)).hasValueSatisfying(
                    reason -> assertThat(reason).contains("Guardar historia para volver atrás"));
        }
        for (JButton button : rewindButtons()) {
            assertThat(button.isVisible()).isTrue();
            assertThat(button.isEnabled()).isFalse();
            assertThat(button.getToolTipText()).contains("Guardar historia para volver atrás");
        }
        assertThat(features.historyMeter().isVisible()).as("the meter is only there with the history on").isFalse();
    }

    @Test
    void theCheckItemSwitchesTheDocumentsHistoryWithTheLimitOfThePreferences() {
        perform(features.keepHistoryAction());

        assertThat(openDocument.keepsHistory()).isTrue();
        assertThat(features.keepHistoryAction().getValue(Action.SELECTED_KEY)).isEqualTo(true);
        awaitSimulation(openDocument);
        assertThat(openDocument.latestHistory().enabled()).isTrue();
        assertThat(openDocument.latestHistory().limitBytes()).isEqualTo(64L * 1024 * 1024);

        perform(features.keepHistoryAction());

        assertThat(openDocument.keepsHistory()).isFalse();
        awaitSimulation(openDocument);
        assertThat(openDocument.latestHistory().enabled()).isFalse();
    }

    /** Another circuit (another tab, with its own view and menu bar). */
    private record OtherTab(OpenDocument document, EditorView view, StepFeatures steps,
                            RewindFeatures features) implements AutoCloseable {
        @Override
        public void close() {
            features.dispose();
            steps.dispose();
            view.dispose();
            document.close();
        }
    }

    private OtherTab otherTab(OpenDocument document) {
        EditorView otherView = new EditorView(document, new EditorServices(PainterRegistry.standard(),
                new Appearance(ColorScheme.LIGHT), preferences, new ComponentLibrary(), List.of()), NO_WINDOW);
        StepFeatures otherSteps = new StepFeatures(otherView, () -> 0L);
        return new OtherTab(document, otherView, otherSteps,
                new RewindFeatures(otherView, otherSteps, notices::add));
    }

    @Test
    void theHistoryIsPerCircuitAndANewCircuitStartsWithItOff() {
        try (OtherTab other = otherTab(OpenDocument.createEmpty(StandardComponentTypes.registry()))) {
            perform(features.keepHistoryAction());

            assertThat(other.document().keepsHistory()).isFalse();
            assertThat(other.features().keepHistoryAction().getValue(Action.SELECTED_KEY)).isEqualTo(false);
            awaitSimulation(other.document());
            assertThat(other.document().latestHistory().enabled()).isFalse();
        }
        try (OtherTab opened = otherTab(OpenDocument.createEmpty(StandardComponentTypes.registry()))) {
            awaitSimulation(opened.document());
            assertThat(opened.document().keepsHistory()).isFalse();
            assertThat(opened.features().keepHistoryAction().getValue(Action.SELECTED_KEY)).isEqualTo(false);
            assertThat(opened.document().latestHistory().enabled()).isFalse();
        }
        assertThat(features.keepHistoryAction().getValue(Action.SELECTED_KEY)).isEqualTo(true);
    }

    @Test
    void theCheckItemFollowsTheDocumentWhoeverSwitchesIt() {
        OtherTab secondView = otherTab(openDocument);
        try {
            openDocument.setHistory(true, preferences.historyLimits()); // as the AI does, on the EDT

            assertThat(features.keepHistoryAction().getValue(Action.SELECTED_KEY)).isEqualTo(true);
            assertThat(secondView.features().keepHistoryAction().getValue(Action.SELECTED_KEY)).isEqualTo(true);

            perform(secondView.features().keepHistoryAction());

            assertThat(features.keepHistoryAction().getValue(Action.SELECTED_KEY)).isEqualTo(false);
        } finally {
            secondView.features().dispose();
            secondView.steps().dispose();
            secondView.view().dispose();
        }
    }

    @Test
    void theToolbarToggleIsTheCheckItemsActionAlwaysEnabledAndFollowsTheCircuitsSwitch() {
        JToggleButton toggle = features.keepHistoryButton();
        assertThat(toggle.getAction()).as("one action for the menu and the button")
                .isSameAs(features.keepHistoryAction());
        assertThat(toggle.getIcon()).as("its own icon").isNotNull();
        assertThat(toggle.isEnabled()).as("enabled with the history off and running").isTrue();
        assertThat(toggle.isSelected()).isFalse();

        toggle.doClick();
        awaitSimulation(openDocument);

        assertThat(openDocument.keepsHistory()).isTrue();
        assertThat(toggle.isSelected()).isTrue();
        openDocument.setHistory(false, preferences.historyLimits()); // as the AI does, on the EDT
        assertThat(toggle.isSelected()).as("it follows whoever switches it").isFalse();
        assertThat(toggle.isEnabled()).isTrue();
    }

    @Test
    void theMeterShowsTheActiveCircuitsHistoryWhileItIsOnRunningOrNot() {
        try (OtherTab other = otherTab(OpenDocument.createEmpty(StandardComponentTypes.registry()))) {
            perform(features.keepHistoryAction());
            awaitSimulation(openDocument);
            showLatestSnapshot();

            assertThat(openDocument.latestSnapshot().running()).isTrue();
            assertThat(features.historyMeter().isVisible()).isTrue();
            assertThat(features.historyMeter().amount().getText()).endsWith(" / 64 MB");
            assertThat(features.historyMeter().bar().getValue())
                    .isBetween(0, features.historyMeter().bar().getMaximum());
            other.features().snapshotPublished(other.document().latestSnapshot());
            assertThat(other.features().historyMeter().isVisible()).as("the other tab's circuit keeps none").isFalse();

            perform(features.keepHistoryAction());
            assertThat(features.historyMeter().isVisible()).isFalse();
        }
    }

    @Test
    void theMeterFollowsAnotherLimit() {
        perform(features.keepHistoryAction());
        preferences.setHistoryMegabytes(8);
        awaitSimulation(openDocument);
        showLatestSnapshot();

        assertThat(features.historyMeter().amount().getText()).endsWith(" / 8 MB");
    }

    @Test
    void anotherPhotoIntervalInThePreferencesReachesTheCircuitKeepingHistory() {
        perform(features.keepHistoryAction());

        preferences.setEventsPerPhoto(2_000);

        assertThat(openDocument.historyLimits().eventsPerPhoto()).isEqualTo(2_000);
        assertThat(openDocument.historyLimits().bytes()).isEqualTo(64L * 1024 * 1024);
        assertThat(openDocument.keepsHistory()).as("nothing switched off").isTrue();
    }

    @Test
    void aCircuitWithSettingsOfItsOwnShowsItsLimitAndKeepsItWhenThePreferencesChange() {
        openDocument.setHistoryOverride(
                java.util.Optional.of(new cl.almejo.vsim.core.simulation.history.HistoryOverride(
                256, 5_000)));
        perform(features.keepHistoryAction());
        awaitSimulation(openDocument);
        showLatestSnapshot();
        assertThat(features.historyMeter().amount().getText()).endsWith(" / 256 MB");

        preferences.setHistoryMegabytes(8);
        preferences.setEventsPerPhoto(2_000);
        awaitSimulation(openDocument);
        showLatestSnapshot();

        assertThat(features.historyMeter().amount().getText()).endsWith(" / 256 MB");
        assertThat(openDocument.historyLimits().eventsPerPhoto()).isEqualTo(5_000);
    }

    @Test
    void theLimitOfThePreferencesReachesOnlyTheCircuitsKeepingHistory() {
        try (OtherTab other = otherTab(OpenDocument.createEmpty(StandardComponentTypes.registry()))) {
            preferences.setHistoryMegabytes(8);
            awaitSimulation(other.document());

            assertThat(other.document().keepsHistory()).isFalse();
            assertThat(other.document().latestHistory().enabled()).isFalse();
        }
    }

    @Test
    void atTheOldestStepTheRewindsSaySo() {
        clockWithHistoryAndEdges(0);

        for (Action action : rewindActions()) {
            assertThat(action.isEnabled()).isFalse();
            assertThat(Actions.disabledReason(action)).hasValueSatisfying(
                    reason -> assertThat(reason).contains("paso más antiguo"));
        }
        assertThat(features.historyMeter().isVisible()).isTrue();
    }

    @Test
    void afterSomeEdgesTheRewindGoesBackAndTheLabelCountsTheSteps() {
        clockWithHistoryAndEdges(3);
        assertThat(features.rewindToClockEdgeAction().isEnabled()).isTrue();
        assertThat(features.rewindToClockEdgeButton().isEnabled()).isTrue();
        assertThat(features.historyMeter().amount().getText()).endsWith(" / 64 MB");
        assertThat(features.historyMeter().getToolTipText()).contains("pasos guardados");
        long before = openDocument.latestSnapshot().time();

        perform(features.rewindToClockEdgeAction());
        awaitSimulation(openDocument);

        StepResult step = openDocument.latestStep().orElseThrow().result();
        assertThat(step.fromTime()).isEqualTo(before);
        assertThat(step.time()).isLessThan(before);
        assertThat(openDocument.latestSnapshot().time()).isEqualTo(step.time());
    }

    @Test
    void whileRunningTheRewindsAreOffLikeTheForwardStepsAndSaySo() {
        place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of("time-up", 3, "time-down", 2));
        perform(features.keepHistoryAction());
        waitUntil(() -> openDocument.latestSnapshot().running() && openDocument.latestHistory().canRewind());
        showLatestSnapshot();

        for (Action action : rewindActions()) {
            assertThat(action.isEnabled()).as("menu items and keys too").isFalse();
            assertThat(Actions.disabledReason(action)).contains("Pausa la simulación primero");
        }
        for (JButton button : rewindButtons()) {
            assertThat(button.isEnabled()).isFalse();
            assertThat(button.getToolTipText()).contains("Pausa la simulación primero");
        }
        assertThat(features.historyMeter().isVisible()).as("the meter shows the history while running").isTrue();

        perform(view.actions().pause());
        awaitSimulation(openDocument);
        showLatestSnapshot();

        assertThat(openDocument.latestHistory().canRewind()).isTrue();
        assertThat(features.rewindAction().isEnabled()).isTrue();
        assertThat(features.rewindButton().isEnabled()).isTrue();
    }

    @Test
    void aPlaybackStoppedByAnInputOrAtTheOldestStepLeavesTheStepsOn() {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 6, Map.of());
        clockWithHistoryAndEdges(1);
        openDocument.step(3_000); // half a minute at the slowest speed: it plays until it is stopped
        awaitSimulation(openDocument);
        openDocument.setSpeed(SimulationSpeeds.AVAILABLE.getFirst());
        openDocument.playBackward();
        waitUntil(() -> openDocument.playingBackward() && openDocument.latestSnapshot().running());
        showStepsToo();
        assertThat(steps.advanceAction().isEnabled()).isFalse();
        assertThat(features.rewindAction().isEnabled()).isFalse();
        assertThat(Actions.disabledReason(features.rewindAction())).contains("Pausa la simulación primero");

        openDocument.interact(toggle.id());
        awaitSimulation(openDocument);
        showStepsToo();

        assertThat(openDocument.playingBackward()).isFalse();
        assertThat(steps.advanceAction().isEnabled()).isTrue();
        assertThat(features.rewindAction().isEnabled()).isTrue();

        openDocument.setSpeed(Double.POSITIVE_INFINITY);
        long before = openDocument.oldestReachedSequence();
        openDocument.playBackward();
        waitUntil(() -> openDocument.oldestReachedSequence() > before && !openDocument.latestSnapshot().running());
        showStepsToo();

        assertThat(steps.advanceAction().isEnabled()).isTrue();
        assertThat(Actions.disabledReason(features.rewindAction())).contains("Es el paso más antiguo guardado");
    }

    private void showStepsToo() {
        showLatestSnapshot();
        steps.snapshotPublished(openDocument.latestSnapshot());
    }

    @Test
    void aRewoundSwitchIsWrittenBackToTheDocumentWithoutAnUndoStep() throws Exception {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0,
                Map.of(StandardComponentTypes.VALUE, "0"));
        place(openDocument, StandardComponentTypes.CLOCK, 0, 6, Map.of("time-up", 3, "time-down", 2));
        perform(features.keepHistoryAction());
        perform(view.actions().pause());
        perform(steps.clockEdgeAction());
        awaitSimulation(openDocument);
        openDocument.interact(toggle.id());
        awaitSimulation(openDocument);
        perform(steps.clockEdgeAction());
        awaitSimulation(openDocument);
        assertThat(switchValue(toggle)).isEqualTo("1");
        Object undo = openDocument.history().undoDescription();

        perform(features.rewindToClockEdgeAction());
        perform(features.rewindAction());
        awaitSimulation(openDocument);
        SwingUtilities.invokeAndWait(() -> { });

        assertThat(switchValue(toggle)).as("back before the click").isEqualTo("0");
        assertThat(openDocument.history().undoDescription()).as("no new undo step").isEqualTo(undo);
        awaitSimulation(openDocument);
        assertThat(openDocument.latestHistory().hasFuture()).as("the document agreeing discards nothing").isTrue();
    }

    private String switchValue(Component toggle) {
        return String.valueOf(openDocument.document().component(toggle.id()).orElseThrow().parameters()
                .get(StandardComponentTypes.VALUE));
    }

    @Test
    void anEditThatClearsTheHistoryIsSaidInTheStatusBarOnce() {
        clockWithHistoryAndEdges(2);

        place(openDocument, StandardComponentTypes.LED, 10, 0, Map.of());
        awaitSimulation(openDocument);
        showLatestSnapshot();
        showLatestSnapshot();

        assertThat(notices).containsExactly("Editaste el circuito: se borró la historia para volver atrás");
    }

    @Test
    void anInputAfterARewindSaysTheFutureWasDiscarded() {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of());
        clockWithHistoryAndEdges(3);
        perform(features.rewindToClockEdgeAction());
        awaitSimulation(openDocument);

        openDocument.interact(toggle.id());
        awaitSimulation(openDocument);
        showLatestSnapshot();

        assertThat(notices).containsExactly("Cambiaste una entrada: se descartó la historia posterior");
    }

    @Test
    void aSmallerLimitInThePreferencesReachesTheHistory() {
        clockWithHistoryAndEdges(1);

        preferences.setHistoryMegabytes(8);
        awaitSimulation(openDocument);

        assertThat(openDocument.latestHistory().limitBytes()).isEqualTo(8L * 1024 * 1024);
    }

    @Test
    void theItemsFollowTheForwardStepsAndTheBackButtonsMirrorTheForwardOnes() {
        List<String> menu = texts(view.menu(MenuId.SIMULATION));
        int cycle = menu.indexOf("Avanzar un ciclo de reloj");
        assertThat(menu.subList(cycle + 1, cycle + 5)).containsExactly("Guardar historia para volver atrás",
                "Retroceder al evento anterior", "Retroceder al flanco anterior", "Retroceder un ciclo de reloj");
        List<java.awt.Component> bar = Arrays.asList(view.toolBar().getComponents());
        int advance = bar.indexOf(steps.advanceButton());
        assertThat(bar.subList(advance - 4, advance)).containsExactly(features.keepHistoryButton(),
                features.rewindClockCycleButton(), features.rewindToClockEdgeButton(), features.rewindButton());
        java.awt.Component group = features.historyMeter();
        while (group.getParent() != view.statusBar()) {
            group = group.getParent();
        }
        assertThat(view.statusBar().getComponentZOrder(group)).as("with the simulation's time: after the state, the"
                + " time and the speed").isEqualTo(3);
        assertThat(view.shortcutActions()).containsKeys("simulation.rewind", "simulation.rewindToClockEdge",
                "simulation.rewindClockCycle", "simulation.keepHistory");
    }

    @Test
    void disposeTakesEverythingBack() {
        int toolBarItems = view.toolBar().getComponentCount();
        int menuItems = view.menu(MenuId.SIMULATION).getMenuComponentCount();
        int listeners = preferences.listenerCount();
        int switchListeners = openDocument.historySwitchListenerCount();

        features.dispose();
        features.dispose();

        assertThat(view.toolBar().getComponentCount()).isEqualTo(toolBarItems - 4);
        assertThat(SwingUtilities.isDescendingFrom(features.historyMeter(), view.statusBar())).isFalse();
        assertThat(view.menu(MenuId.SIMULATION).getMenuComponentCount()).isEqualTo(menuItems - 4);
        assertThat(preferences.listenerCount()).isEqualTo(listeners - 1);
        assertThat(openDocument.historySwitchListenerCount()).isEqualTo(switchListeners - 1);
        assertThat(view.shortcutActions()).doesNotContainKeys("simulation.rewind", "simulation.rewindToClockEdge",
                "simulation.rewindClockCycle", "simulation.keepHistory");
    }

    @Test
    void aPlaybackBackwardsThatReachesTheOldestStepSaysSoOnce() {
        clockWithHistoryAndEdges(3);
        long before = openDocument.oldestReachedSequence();
        openDocument.setSpeed(Double.POSITIVE_INFINITY);

        openDocument.playBackward();
        waitUntil(() -> openDocument.oldestReachedSequence() > before && !openDocument.playingBackward());
        showLatestSnapshot();
        showLatestSnapshot();

        assertThat(notices)
                .containsExactly("Llegó al paso más antiguo guardado: la reproducción hacia atrás se detuvo");
    }
}
