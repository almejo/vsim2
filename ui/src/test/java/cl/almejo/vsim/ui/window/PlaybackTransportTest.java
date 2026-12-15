package cl.almejo.vsim.ui.window;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.simulation.SimulationSpeeds;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.actions.EditorActions;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.Action;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JToggleButton;
import java.awt.Component;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.perform;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static cl.almejo.vsim.ui.UiTestSupport.waitUntil;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The transport of the toolbar, ◀ ⏸ ▶ («Reproducir hacia atrás», «Pausar», «Iniciar»): a selector with exactly one
 * marked, ◀ enabled only when the circuit's history keeps something earlier, disabled (never hidden) with the reason.
 */
class PlaybackTransportTest {

    /** The slowest speed: 3 000 units of the past take half a minute to play backwards. */
    private static final double SLOW = SimulationSpeeds.AVAILABLE.getFirst();

    private final AppPreferences preferences = AppPreferences.inMemory();
    private OpenDocument openDocument;
    private EditorView view;
    private EditorActions actions;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                preferences, new ComponentLibrary(), List.of());
        view = new EditorView(openDocument, services, NO_WINDOW);
        actions = view.actions();
    }

    @AfterEach
    void close() {
        view.dispose();
        openDocument.close();
    }

    private void refresh() {
        actions.refreshSimulationButtons(openDocument.latestSnapshot().running());
    }

    private List<JToggleButton> transportButtons() {
        List<JToggleButton> buttons = new ArrayList<>();
        for (Component child : view.toolBar().getComponents()) {
            if (child instanceof JToggleButton toggle && List.of(actions.playBackward(), actions.pause(),
                    actions.start()).contains(toggle.getAction())) {
                buttons.add(toggle);
            }
        }
        return buttons;
    }

    private List<Action> marked() {
        return transportButtons().stream().filter(JToggleButton::isSelected).map(JToggleButton::getAction).toList();
    }

    /**
     * A clock with the history on, run at «Máxima» until the history keeps a long past, then slowed down so a playback
     * backwards takes long enough to be seen.
     */
    private void clockRunningWithHistory() {
        place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of("time-up", 3, "time-down", 2));
        openDocument.setHistory(true, preferences.historyLimits());
        openDocument.setSpeed(Double.POSITIVE_INFINITY);
        openDocument.resume();
        waitUntil(() -> openDocument.latestHistory().cursor().map(cursor -> cursor.time() > 3000).orElse(false));
        openDocument.setSpeed(SLOW);
        refresh();
    }

    @Test
    void theToolbarHasTheThreeButtonsInOrderAndExactlyOneIsMarked() {
        awaitSimulation(openDocument);
        refresh();

        assertThat(transportButtons()).extracting(JToggleButton::getAction)
                .containsExactly(actions.playBackward(), actions.pause(), actions.start());
        assertThat(marked()).containsExactly(actions.start());

        perform(actions.pause());
        awaitSimulation(openDocument);
        refresh();

        assertThat(marked()).containsExactly(actions.pause());
    }

    @Test
    void clickingTheMarkedButtonKeepsItMarked() {
        perform(actions.pause());
        awaitSimulation(openDocument);
        refresh();
        JToggleButton pause = transportButtons().get(1);

        pause.doClick();

        assertThat(marked()).containsExactly(actions.pause());
    }

    @Test
    void withTheHistoryOffPlayingBackwardIsDisabledButStaysAndSaysWhy() {
        awaitSimulation(openDocument);
        refresh();

        JToggleButton backward = transportButtons().getFirst();
        assertThat(backward.isVisible()).isTrue();
        assertThat(actions.playBackward().isEnabled()).isFalse();
        assertThat(Actions.disabledReason(actions.playBackward())).hasValueSatisfying(
                reason -> assertThat(reason).contains("Guardar historia para volver atrás"));
    }

    @Test
    void playingBackwardMarksTheReverseButtonAndPauseStopsItWithPauseMarked() {
        clockRunningWithHistory();
        assertThat(actions.playBackward().isEnabled()).isTrue();

        perform(actions.playBackward());
        waitUntil(openDocument::playingBackward);
        refresh();

        assertThat(marked()).containsExactly(actions.playBackward());
        long newest = openDocument.latestHistory().head().orElseThrow().time();
        waitUntil(() -> openDocument.latestSnapshot().time() < newest); // paused before it moved, nothing changes

        perform(actions.pause());
        waitUntil(() -> !openDocument.playingBackward() && !openDocument.latestSnapshot().running());
        refresh();

        assertThat(marked()).containsExactly(actions.pause());
        assertThat(openDocument.latestHistory().hasFuture()).isTrue();
    }

    @Test
    void fiveWhilePlayingBackwardPauses() {
        clockRunningWithHistory();
        perform(actions.playBackward());
        waitUntil(openDocument::playingBackward);
        refresh();

        perform(actions.startOrPause());

        waitUntil(() -> !openDocument.playingBackward() && !openDocument.latestSnapshot().running());
    }

    @Test
    void theSimulationMenuListsPlayBackwardRightAfterStartOrPause() {
        JMenu simulation = view.menu(MenuId.SIMULATION);
        List<Action> order = Arrays.stream(simulation.getMenuComponents())
                .filter(JMenuItem.class::isInstance)
                .map(item -> ((JMenuItem) item).getAction())
                .toList();

        assertThat(order.indexOf(actions.playBackward())).isEqualTo(order.indexOf(actions.startOrPause()) + 1);
        assertThat(actions.playBackward().getValue(Action.NAME)).isEqualTo(Messages.text("action.playBackward"));
    }

    @Test
    void theFixedStepSaysToPauseFirstWhileItRunsAndFollowsItsSize() {
        awaitSimulation(openDocument);
        refresh();
        assertThat(actions.step().isEnabled()).isFalse();
        assertThat(Actions.disabledReason(actions.step())).contains("Pausa la simulación primero");
        assertThat(actions.step().getValue(Action.SHORT_DESCRIPTION))
                .isEqualTo("Avanza la simulación 10 unidades de tiempo — Pausa la simulación primero");

        actions.setStepUnits(1_000);
        assertThat(actions.step().getValue(Action.SHORT_DESCRIPTION))
                .isEqualTo("Avanza la simulación 1 000 unidades de tiempo — Pausa la simulación primero");

        perform(actions.pause());
        awaitSimulation(openDocument);
        refresh();
        assertThat(actions.step().isEnabled()).isTrue();
        assertThat(actions.step().getValue(Action.SHORT_DESCRIPTION))
                .isEqualTo("Avanza la simulación 1 000 unidades de tiempo");
    }

    @Test
    void theReasonPlayingBackwardIsOffFollowsTheHistorySwitchedOnWithNothingEarlier() {
        perform(actions.pause());
        awaitSimulation(openDocument);
        refresh();
        assertThat(actions.playBackward().getValue(Action.SHORT_DESCRIPTION).toString())
                .endsWith("Activa Simulación ▸ Guardar historia para volver atrás");

        openDocument.setHistory(true, preferences.historyLimits());
        awaitSimulation(openDocument);
        refresh();

        assertThat(actions.playBackward().isEnabled()).isFalse();
        assertThat(actions.playBackward().getValue(Action.SHORT_DESCRIPTION).toString())
                .endsWith("Es el paso más antiguo guardado");
    }
}
