package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.command.RemoveElementsCommand;
import cl.almejo.vsim.core.command.SetProbesCommand;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Probe;
import cl.almejo.vsim.core.document.ProbeTarget;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.waveform.ProbeNames;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.Action;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JToolTip;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.addWire;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.perform;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static cl.almejo.vsim.ui.UiTestSupport.waitUntil;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Avanzar / Retroceder hasta que cambie» in one editor view, on the real engine (spec
 * 2026-12-16-hasta-que-cambie-un-cable §3.1, §3.2, §3.5): the same action from the button, the menu and the key, the
 * reasons it cannot, the wire it watches and what it says when it found the change.
 */
class WireChangeFeaturesTest {

    private final List<String> notices = new ArrayList<>();
    private OpenDocument openDocument;
    private EditorView view;
    private StepFeatures steps;
    private RewindFeatures rewinds;
    private WireChangeFeatures features;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                AppPreferences.inMemory(), new ComponentLibrary(), List.of());
        view = new EditorView(openDocument, services, NO_WINDOW);
        steps = new StepFeatures(view, () -> 0L);
        rewinds = new RewindFeatures(view, steps, notices::add);
        features = new WireChangeFeatures(view, steps, rewinds, notices::add);
    }

    @AfterEach
    void close() {
        features.dispose();
        rewinds.dispose();
        steps.dispose();
        view.dispose();
        openDocument.close();
    }

    private void showLatestSnapshot() {
        SimulationSnapshot snapshot = openDocument.latestSnapshot();
        steps.snapshotPublished(snapshot);
        rewinds.snapshotPublished(snapshot);
        features.snapshotPublished(snapshot);
    }

    /** A clock whose output has a wire on it: its net changes every 3 or 2 t. Paused, history on when asked. */
    private Wire pausedClockWire(boolean history) {
        Component clock = place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of("time-up", 3, "time-down", 2));
        GridPoint pin = openDocument.registry().typeOf(clock).pinLocation(clock, 0);
        Wire wire = addWire(openDocument, pin.x(), pin.y(), pin.x() + 6, pin.y());
        perform(view.actions().pause());
        awaitSimulation(openDocument);
        if (history) {
            perform(rewinds.keepHistoryAction());
            awaitSimulation(openDocument);
        }
        showLatestSnapshot();
        return wire;
    }

    private String nameOf(Wire wire) {
        return ProbeNames.defaultName(new ProbeTarget.WireTarget(wire.id()), openDocument.document(),
                openDocument.netlist(), openDocument.registry());
    }

    private NetChangeReport awaitReport(long afterSequence) {
        waitUntil(() -> openDocument.latestNetChange().filter(report -> report.sequence() > afterSequence).isPresent());
        awaitSimulation(openDocument);
        showLatestSnapshot();
        return openDocument.latestNetChange().orElseThrow();
    }

    @Test
    void withNoWireBothAreOffSayingSoAndStayInTheToolbarAndTheMenu() {
        perform(view.actions().pause());
        awaitSimulation(openDocument);
        perform(rewinds.keepHistoryAction());
        awaitSimulation(openDocument);
        showLatestSnapshot();

        assertThat(features.advanceAction().isEnabled()).isFalse();
        assertThat(features.rewindAction().isEnabled()).isFalse();
        assertThat(features.advanceButton().isVisible()).isTrue();
        assertThat(features.advanceButton().getToolTipText()).contains("Elige un cable primero");
        // going back is told first by the history: this one has only its first instant
        assertThat(features.rewindButton().getToolTipText()).contains("Es el paso más antiguo guardado");
    }

    @Test
    void aSelectedWireEnablesBothAndTheirTooltipsNameItAndItsKey() {
        Wire wire = pausedClockWire(true);
        view.selection().select(wire.id());
        showLatestSnapshot();

        // going back needs a saved past: one instant, so it is at the oldest one
        assertThat(features.advanceAction().isEnabled()).isTrue();
        assertThat(features.advanceButton().getToolTipText())
                .contains("Avanzar hasta que cambie «" + nameOf(wire) + "»");
        assertThat(features.advanceAction().getValue(Action.NAME))
                .isEqualTo("Avanzar hasta que cambie «" + nameOf(wire) + "»");
        assertThat(features.rewindAction().isEnabled()).isFalse();
        assertThat(Actions.disabledReason(features.rewindAction())).hasValueSatisfying(
                reason -> assertThat(reason).contains("más antiguo"));
    }

    @Test
    void theKeyTheButtonAndTheMenuItemAreTheSameActionAndLeaveTheSameWireWatched() {
        Wire wire = pausedClockWire(true);
        view.selection().select(wire.id());
        showLatestSnapshot();

        assertThat(view.shortcutActions().get("simulation.advanceToWireChange")).isSameAs(features.advanceAction());
        assertThat(view.shortcutActions().get("simulation.rewindToWireChange")).isSameAs(features.rewindAction());
        assertThat(features.advanceButton().getAction()).isSameAs(features.advanceAction());
        assertThat(features.advanceItem().getAction()).isSameAs(features.advanceAction());
        assertThat(features.rewindButton().getAction()).isSameAs(features.rewindAction());
        assertThat(features.rewindItem().getAction()).isSameAs(features.rewindAction());
    }

    @Test
    void goingForwardStopsRightAfterTheChangeAndTheStatusTextSaysIt() {
        Wire wire = pausedClockWire(true);
        view.selection().select(wire.id());
        showLatestSnapshot();

        perform(features.advanceAction());
        NetChangeReport report = awaitReport(0);

        assertThat(report.outcome()).isEqualTo(Outcome.FOUND);
        assertThat(report.request().label()).isEqualTo(nameOf(wire));
        assertThat(steps.status().getText()).startsWith("«" + nameOf(wire) + "»: ").contains(" → ");
        assertThat(notices).as("a found change has no notice").isEmpty();
    }

    @Test
    void goingBackAfterTwoChangesLandsOnTheFirstAndANewSearchSaysTheSame() {
        Wire wire = pausedClockWire(true);
        view.selection().select(wire.id());
        showLatestSnapshot();
        perform(features.advanceAction());
        awaitReport(0);
        long first = openDocument.latestNetChange().orElseThrow().sequence();
        perform(features.advanceAction());
        awaitReport(first);
        long second = openDocument.latestNetChange().orElseThrow().sequence();

        perform(features.rewindAction());
        NetChangeReport back = awaitReport(second);

        assertThat(back.outcome()).isEqualTo(Outcome.FOUND);
        assertThat(back.request().backward()).isTrue();
    }

    @Test
    void goingBackWithNothingSavedBeforeSaysItOnceAndMovesNothing() {
        Wire wire = pausedClockWire(true);
        view.selection().select(wire.id());
        showLatestSnapshot();
        perform(features.advanceAction());
        awaitReport(0);
        long sequence = openDocument.latestNetChange().orElseThrow().sequence();
        long timeBefore = openDocument.latestSnapshot().time();

        perform(features.rewindAction());
        NetChangeReport report = awaitReport(sequence);

        assertThat(report.outcome()).isEqualTo(Outcome.NOTHING_EARLIER);
        assertThat(openDocument.latestSnapshot().time()).isEqualTo(timeBefore);
        assertThat(notices).singleElement().asString().contains("no cambia antes en la historia guardada");
    }

    @Test
    void aClickOnASwitchBetweenTwoSearchesKeepsTheLastSearchedWire() {
        Wire wire = pausedClockWire(false);
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 40, 40, Map.of());
        view.selection().select(wire.id());
        showLatestSnapshot();
        perform(features.advanceAction());
        awaitReport(0);

        view.selection().select(toggle.id());
        showLatestSnapshot();

        assertThat(features.advanceAction().isEnabled()).isTrue();
        assertThat(features.advanceButton().getToolTipText()).contains("«" + nameOf(wire) + "»");
    }

    @Test
    void theLastSearchedWireIsForgottenWhenItIsDeleted() {
        Wire wire = pausedClockWire(false);
        view.selection().select(wire.id());
        showLatestSnapshot();
        perform(features.advanceAction());
        awaitReport(0);
        view.selection().clear();
        openDocument.execute(new RemoveElementsCommand(List.of(wire.id()), openDocument.registry()));
        showLatestSnapshot();

        assertThat(features.advanceAction().isEnabled()).isFalse();
        assertThat(features.advanceButton().getToolTipText()).contains("Elige un cable primero");
    }

    @Test
    void aSavedFutureWithOnlyLoggedInputsStillLetsTheKeyGoToTheChange() {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of("value", "0"));
        GridPoint pin = openDocument.registry().typeOf(toggle).pinLocation(toggle, 0);
        Wire wire = addWire(openDocument, pin.x(), pin.y(), pin.x() + 6, pin.y());
        perform(view.actions().pause());
        awaitSimulation(openDocument);
        perform(rewinds.keepHistoryAction());
        awaitSimulation(openDocument);
        openDocument.setInputValue(toggle.id(), Value.ONE);
        openDocument.step(10);
        awaitSimulation(openDocument);
        openDocument.setInputValue(toggle.id(), Value.ZERO);
        openDocument.step(10);
        awaitSimulation(openDocument);
        openDocument.rewind(RewindKind.EVENT);
        awaitSimulation(openDocument);
        openDocument.rewind(RewindKind.EVENT);
        awaitSimulation(openDocument);
        view.selection().select(wire.id());
        showLatestSnapshot();

        assertThat(openDocument.latestHistory().hasFuture()).isTrue();
        assertThat(features.advanceAction().isEnabled()).as("the future holds the input").isTrue();
        perform(features.advanceAction());
        assertThat(awaitReport(0).outcome()).isEqualTo(Outcome.FOUND);
    }

    @Test
    void switchingTheHistoryOnWhilePausedRefreshesTheReasonsWithoutAnotherSnapshot() {
        Wire wire = pausedClockWire(false);
        view.selection().select(wire.id());
        showLatestSnapshot();
        assertThat(Actions.disabledReason(features.rewindAction())).hasValueSatisfying(
                reason -> assertThat(reason).doesNotContain("más antiguo"));

        perform(rewinds.keepHistoryAction());
        awaitSimulation(openDocument); // no snapshot is shown to the features after this

        waitUntil(() -> Actions.disabledReason(features.rewindAction()).filter(reason -> reason.contains("más antiguo"))
                .isPresent());
    }

    @Test
    void disposeTakesTheHistorySwitchListenerBack() {
        int before = openDocument.historySwitchListenerCount();

        features.dispose();

        assertThat(openDocument.historySwitchListenerCount()).isEqualTo(before - 1);
    }

    @Test
    void theButtonsSitAtTheOuterEndsOfTheStepsAndTheItemsRightAfterTheirCycles() {
        List<java.awt.Component> toolbar = Arrays.asList(view.toolBar().getComponents());
        assertThat(toolbar.indexOf(features.rewindButton()))
                .isEqualTo(toolbar.indexOf(rewinds.rewindClockCycleButton()) - 1);
        assertThat(toolbar.indexOf(features.advanceButton()))
                .isEqualTo(toolbar.indexOf(steps.clockCycleButton()) + 1);

        List<java.awt.Component> menu = Arrays.asList(view.menu(MenuId.SIMULATION).getMenuComponents());
        assertThat(menu.indexOf(features.advanceItem())).isEqualTo(menu.indexOf(steps.clockCycleItem()) + 1);
        assertThat(menu.get(menu.indexOf(features.rewindItem()) - 1)).isInstanceOf(JMenuItem.class);
        assertThat(((JMenuItem) menu.get(menu.indexOf(features.rewindItem()) - 1)).getAction())
                .isSameAs(rewinds.rewindClockCycleAction());
    }

    @Test
    void disposeTakesBackEveryButtonItemAndKey() {
        JMenu simulation = view.menu(MenuId.SIMULATION);
        int toolbarBefore = view.toolBar().getComponentCount();
        int itemsBefore = simulation.getMenuComponentCount();

        features.dispose();

        assertThat(view.toolBar().getComponentCount()).isEqualTo(toolbarBefore - 2);
        assertThat(simulation.getMenuComponentCount()).isEqualTo(itemsBefore - 2);
        assertThat(view.shortcutActions()).doesNotContainKeys("simulation.advanceToWireChange",
                "simulation.rewindToWireChange");
    }

    /** Renaming the signal in the waveforms reaches the menu at once; a long name is whole only in the tooltip. */
    @Test
    void aSignalRenamedInTheWaveformsRenamesBothAndALongNameIsWholeInTheTooltip() {
        Wire wire = pausedClockWire(false);
        view.selection().select(wire.id());
        showLatestSnapshot();

        rename(wire, "Lleno");
        assertThat(features.advanceAction().getValue(Action.NAME)).isEqualTo("Avanzar hasta que cambie «Lleno»");

        rename(wire, "Pulso" + "x".repeat(200) + "uno.q");
        String name = (String) features.advanceAction().getValue(Action.NAME);
        assertThat(name).startsWith("Avanzar hasta que cambie «Pulso").contains("…").endsWith("uno.q»");
        assertThat(features.advanceButton().getToolTipText()).contains("x".repeat(200));

        JToolTip shown = new JToolTip();
        shown.setTipText(features.advanceButton().getToolTipText(null));
        assertThat(shown.getPreferredSize().width).as("wrapped, even with no spaces").isLessThan(500);
        assertThat(shown.getPreferredSize().height).as("in several lines")
                .isGreaterThan(3 * shown.getFontMetrics(shown.getFont()).getHeight());
    }

    private void rename(Wire wire, String name) {
        openDocument.execute(new SetProbesCommand(openDocument.document().probes(),
                List.of(new Probe("p1", new ProbeTarget.WireTarget(wire.id()), name)), "rename"));
    }
}
