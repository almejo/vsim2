package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.library.ComponentLibrary;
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
    private StepModeFeatures stepMode;
    private RewindFeatures features;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                preferences, new ComponentLibrary(), List.of());
        view = new EditorView(openDocument, services, NO_WINDOW);
        stepMode = new StepModeFeatures(view, () -> 0L);
        features = new RewindFeatures(view, stepMode, notices::add);
    }

    @AfterEach
    void close() {
        features.dispose();
        stepMode.dispose();
        view.dispose();
        openDocument.close();
    }

    private void showLatestSnapshot() {
        features.snapshotPublished(openDocument.latestSnapshot());
    }

    /** A clock, the history on, «Paso a paso» on and {@code edges} clock edges taken. */
    private Component clockWithHistoryAndEdges(int edges) {
        Component clock = place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of("time-up", 3, "time-down", 2));
        perform(features.keepHistoryAction());
        perform(stepMode.stepModeAction());
        awaitSimulation(openDocument);
        for (int edge = 0; edge < edges; edge++) {
            perform(stepMode.clockEdgeAction());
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
        assertThat(features.historyLabel().getText()).isEmpty();
    }

    @Test
    void theCheckItemIsRememberedAndSwitchesTheDocumentsHistory() {
        perform(features.keepHistoryAction());

        assertThat(preferences.keepHistory()).isTrue();
        assertThat(features.keepHistoryAction().getValue(Action.SELECTED_KEY)).isEqualTo(true);
        awaitSimulation(openDocument);
        assertThat(openDocument.latestHistory().enabled()).isTrue();
        assertThat(openDocument.latestHistory().limitBytes()).isEqualTo(64L * 1024 * 1024);

        perform(features.keepHistoryAction());

        assertThat(preferences.keepHistory()).isFalse();
        awaitSimulation(openDocument);
        assertThat(openDocument.latestHistory().enabled()).isFalse();
    }

    @Test
    void aNewViewFollowsTheRememberedSwitch() {
        preferences.setKeepHistory(true);
        OpenDocument other = OpenDocument.createEmpty(StandardComponentTypes.registry());
        EditorView otherView = new EditorView(other, new EditorServices(PainterRegistry.standard(),
                new Appearance(ColorScheme.LIGHT), preferences, new ComponentLibrary(), List.of()), NO_WINDOW);
        StepModeFeatures otherStepMode = new StepModeFeatures(otherView, () -> 0L);
        RewindFeatures otherFeatures = new RewindFeatures(otherView, otherStepMode, notices::add);
        try {
            awaitSimulation(other);
            assertThat(other.latestHistory().enabled()).isTrue();
        } finally {
            otherFeatures.dispose();
            otherStepMode.dispose();
            otherView.dispose();
            other.close();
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
        assertThat(features.historyLabel().getText()).isEqualTo("Historia: vacía");
    }

    @Test
    void afterSomeEdgesTheRewindGoesBackAndTheLabelCountsTheSteps() {
        clockWithHistoryAndEdges(3);
        assertThat(features.rewindToClockEdgeAction().isEnabled()).isTrue();
        assertThat(features.rewindToClockEdgeButton().isEnabled()).isTrue();
        assertThat(features.historyLabel().getText()).startsWith("Historia: ").contains("pasos").contains("de 64 MB");
        long before = openDocument.latestSnapshot().time();

        perform(features.rewindToClockEdgeAction());
        awaitSimulation(openDocument);

        StepResult step = openDocument.latestStep().orElseThrow().result();
        assertThat(step.fromTime()).isEqualTo(before);
        assertThat(step.time()).isLessThan(before);
        assertThat(openDocument.latestSnapshot().time()).isEqualTo(step.time());
    }

    @Test
    void aRewindWhileRunningPausesAndEntersTheStepMode() {
        place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of("time-up", 3, "time-down", 2));
        perform(features.keepHistoryAction());
        waitUntil(() -> openDocument.latestSnapshot().running() && openDocument.latestHistory().canRewind());
        showLatestSnapshot();
        assertThat(features.rewindAction().isEnabled()).as("enabled while running").isTrue();

        perform(features.rewindAction());

        assertThat(openDocument.stepMode()).isTrue();
        assertThat(awaitSimulation(openDocument).running()).isFalse();
        StepResult step = openDocument.latestStep().orElseThrow().result();
        assertThat(step.time()).isLessThan(step.fromTime());
    }

    @Test
    void aRewoundSwitchIsWrittenBackToTheDocumentWithoutAnUndoStep() throws Exception {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0,
                Map.of(StandardComponentTypes.VALUE, "0"));
        place(openDocument, StandardComponentTypes.CLOCK, 0, 6, Map.of("time-up", 3, "time-down", 2));
        perform(features.keepHistoryAction());
        perform(stepMode.stepModeAction());
        perform(stepMode.clockEdgeAction());
        awaitSimulation(openDocument);
        openDocument.interact(toggle.id());
        awaitSimulation(openDocument);
        perform(stepMode.clockEdgeAction());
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
    void theItemsFollowTheForwardStepsAndTheBackButtonsGoLeftOfTheForwardOnes() {
        List<String> menu = texts(view.menu(MenuId.SIMULATION));
        int cycle = menu.indexOf("Avanzar un ciclo de reloj");
        assertThat(menu.subList(cycle + 1, cycle + 5)).containsExactly("Guardar historia para volver atrás",
                "Retroceder al evento anterior", "Retroceder al flanco anterior", "Retroceder un ciclo de reloj");
        List<java.awt.Component> bar = Arrays.asList(view.toolBar().getComponents());
        int advance = bar.indexOf(stepMode.advanceButton());
        assertThat(bar.subList(advance - 3, advance)).containsExactly(features.rewindButton(),
                features.rewindToClockEdgeButton(), features.rewindClockCycleButton());
        assertThat(bar.get(bar.indexOf(stepMode.status()) + 1)).isSameAs(features.historyLabel());
        assertThat(view.shortcutActions()).containsKeys("simulation.rewind", "simulation.rewindToClockEdge",
                "simulation.rewindClockCycle", "simulation.keepHistory");
    }

    @Test
    void disposeTakesEverythingBack() {
        int toolBarItems = view.toolBar().getComponentCount();
        int menuItems = view.menu(MenuId.SIMULATION).getMenuComponentCount();
        int listeners = preferences.listenerCount();

        features.dispose();
        features.dispose();

        assertThat(view.toolBar().getComponentCount()).isEqualTo(toolBarItems - 4);
        assertThat(view.menu(MenuId.SIMULATION).getMenuComponentCount()).isEqualTo(menuItems - 4);
        assertThat(preferences.listenerCount()).isEqualTo(listeners - 1);
        assertThat(view.shortcutActions()).doesNotContainKeys("simulation.rewind", "simulation.rewindToClockEdge",
                "simulation.rewindClockCycle", "simulation.keepHistory");
    }
}
