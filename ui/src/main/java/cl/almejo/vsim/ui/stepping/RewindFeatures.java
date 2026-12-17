package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.HistoryNotice;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.actions.StepReasons;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.icons.Icons;
import cl.almejo.vsim.ui.whatsnew.NewsTargets;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.panes.EveryPane;

import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * «Volver atrás» in one editor view (spec 2026-12-14-volver-atras-design §1, §4.10): the check item «Guardar historia
 * para volver atrás» (the switch of this view's circuit: off when it opens, never saved, never shared with another
 * circuit; also a toggle button before the ◀ ones), the three rewinds as items right after the forward steps and as
 * ◀ buttons left of the ▶ ones (mirrored: the smallest steps meet in the middle), the history
 * meter in the status bar and the status-bar notices when the history is cleared or its future discarded. The memory
 * limit is the one of Preferencias ▸ Simulación. The rewinds work, like the ▶ steps, only while paused, and
 * follow the published history: disabled, never hidden, with the reason in their tooltip. Built after
 * {@link StepFeatures}, whose controls it places itself next to; {@link #dispose()} takes it all back. EDT only.
 */
public final class RewindFeatures {

    private final OpenDocument openDocument;
    private final AppPreferences preferences;
    private final StepFeatures steps;
    private final Consumer<String> notices;
    private final Action keepHistoryAction;
    private final StepControl rewind;
    private final StepControl rewindToClockEdge;
    private final StepControl rewindClockCycle;
    /** The switch in the toolbar, before the ◀ buttons: the check item's action, always enabled. */
    private final JToggleButton keepHistoryButton;
    private final JButton rewindButton;
    private final JButton rewindToClockEdgeButton;
    private final JButton rewindClockCycleButton;
    private JMenuItem rewindClockCycleItem;
    private final HistoryMeter historyMeter = new HistoryMeter();
    private final Teardown teardown = new Teardown();
    /** The last history notice said; a newer one goes to the status bar once. */
    private long shownNoticeSequence;
    /** The last stop of «Reproducir hacia atrás» at the oldest step said; a newer one goes to the status bar once. */
    private long shownOldestSequence;
    private boolean disposed;

    /**
     * @param notices where the clearing and discarding notices go (the view's status bar; tests collect them)
     */
    public RewindFeatures(EditorView view, StepFeatures steps, Consumer<String> notices) {
        this.openDocument = view.openDocument();
        this.preferences = view.services().preferences();
        this.steps = steps;
        this.notices = notices;
        this.keepHistoryAction = Actions.of(Messages.text("action.keepHistory"), this::switchTheHistory);
        Icons.install(keepHistoryAction, StepIcons.KEEP_HISTORY);
        this.rewind = new StepControl("action.rewind", StepIcons.REWIND, () -> openDocument.rewind(RewindKind.EVENT));
        this.rewindToClockEdge = new StepControl("action.rewindToClockEdge", StepIcons.REWIND_CLOCK_EDGE,
                () -> openDocument.rewind(RewindKind.CLOCK_EDGE));
        this.rewindClockCycle = new StepControl("action.rewindClockCycle", StepIcons.REWIND_CLOCK_CYCLE,
                () -> openDocument.rewind(RewindKind.CLOCK_CYCLE));
        this.keepHistoryButton = new JToggleButton(keepHistoryAction); // selected follows Action.SELECTED_KEY
        this.rewindButton = new JButton(rewindAction()); // text and tooltip come from the action (ActionIcons)
        this.rewindToClockEdgeButton = new JButton(rewindToClockEdgeAction());
        this.rewindClockCycleButton = new JButton(rewindClockCycleAction());
        NewsTargets.register(rewindButton, NewsTargets.TOOLBAR_REWIND, NewsTargets.Side.BELOW);
        addMenuItems(view);
        addToolbarButtons(view.toolBar());
        teardown.add(view.statusBar().addSimulationIndicator(historyMeter));
        teardown.add(view.registerShortcutAction("simulation.keepHistory", keepHistoryAction));
        teardown.add(view.registerShortcutAction("simulation.rewind", rewindAction()));
        teardown.add(view.registerShortcutAction("simulation.rewindToClockEdge", rewindToClockEdgeAction()));
        teardown.add(view.registerShortcutAction("simulation.rewindClockCycle", rewindClockCycleAction()));
        Runnable limitListener = this::limitChanged;
        preferences.addListener(limitListener);
        teardown.add(() -> preferences.removeListener(limitListener));
        Runnable refresh = this::refresh;
        openDocument.addHistorySwitchListener(refresh);
        teardown.add(() -> openDocument.removeHistorySwitchListener(refresh));
        teardown.add(EveryPane.addActivePaneSnapshotListener(view, this::snapshotPublished));
        // a notice given before this view existed is not this view's to say
        this.shownNoticeSequence = openDocument.latestHistoryNotice().map(HistoryNotice::sequence).orElse(0L);
        this.shownOldestSequence = openDocument.oldestReachedSequence();
        refresh();
    }

    /** The check item: this circuit's history on or off, with the limits of the preferences. */
    private void switchTheHistory() {
        openDocument.setHistory(!openDocument.keepsHistory(), preferences.historyLimits());
    }

    /** The check item and the three rewinds, right after «Avanzar un ciclo de reloj». */
    private void addMenuItems(EditorView view) {
        JMenu simulationMenu = view.menu(MenuId.SIMULATION);
        JCheckBoxMenuItem keepHistoryItem = new JCheckBoxMenuItem(keepHistoryAction);
        keepHistoryItem.putClientProperty(Actions.SEARCH_TERMS, Messages.text("action.keepHistory.searchTerms"));
        JMenuItem rewindItem = new JMenuItem(rewindAction());
        rewindItem.putClientProperty(Actions.SEARCH_TERMS, Messages.text("action.rewind.searchTerms"));
        rewindClockCycleItem = new JMenuItem(rewindClockCycleAction());
        List<JMenuItem> items = List.of(keepHistoryItem, rewindItem, new JMenuItem(rewindToClockEdgeAction()),
                rewindClockCycleItem);
        int index = Arrays.asList(simulationMenu.getMenuComponents()).indexOf(steps.clockCycleItem()) + 1;
        for (JMenuItem item : items) {
            simulationMenu.insert(item, index++);
            teardown.add(() -> simulationMenu.remove(item));
        }
    }

    /**
     * The history switch and the ◀ buttons right before the ▶ ones, mirrored around them: «Guardar historia», ◀ ciclo,
     * ◀ flanco, ◀ evento | ▶ evento…
     */
    private void addToolbarButtons(JToolBar toolBar) {
        teardown.add(toolBar::repaint); // undone last: after every button went
        teardown.add(toolBar::revalidate);
        int index = Arrays.asList(toolBar.getComponents()).indexOf(steps.advanceButton());
        for (AbstractButton button : List.of(keepHistoryButton, rewindClockCycleButton, rewindToClockEdgeButton,
                rewindButton)) {
            toolBar.add(button, index++);
            teardown.add(() -> toolBar.remove(button));
        }
    }

    /** The last item of the Simulación menu this adds: «Retroceder hasta que cambie» goes right after it. */
    JMenuItem rewindClockCycleItem() {
        return rewindClockCycleItem;
    }

    Action keepHistoryAction() {
        return keepHistoryAction;
    }

    Action rewindAction() {
        return rewind.action();
    }

    Action rewindToClockEdgeAction() {
        return rewindToClockEdge.action();
    }

    Action rewindClockCycleAction() {
        return rewindClockCycle.action();
    }

    JToggleButton keepHistoryButton() {
        return keepHistoryButton;
    }

    JButton rewindButton() {
        return rewindButton;
    }

    JButton rewindToClockEdgeButton() {
        return rewindToClockEdgeButton;
    }

    JButton rewindClockCycleButton() {
        return rewindClockCycleButton;
    }

    HistoryMeter historyMeter() {
        return historyMeter;
    }

    /** The limit or the photo interval changed (in Preferencias): a circuit keeping history follows them. */
    private void limitChanged() {
        if (!disposed) {
            openDocument.setHistoryLimits(preferences.historyLimits());
        }
    }

    /**
     * Called with every snapshot the canvas shows: a new history notice, or a playback backwards that stopped at the
     * oldest step, is said; then the controls follow.
     */
    void snapshotPublished(SimulationSnapshot snapshot) {
        if (disposed) {
            return;
        }
        Optional<HistoryNotice> notice = openDocument.latestHistoryNotice()
                .filter(latest -> latest.sequence() > shownNoticeSequence);
        if (notice.isPresent()) {
            shownNoticeSequence = notice.get().sequence();
            notices.accept(HistoryNoticeText.of(notice.get()));
        }
        long oldestReached = openDocument.oldestReachedSequence();
        if (oldestReached > shownOldestSequence) {
            shownOldestSequence = oldestReached;
            notices.accept(Messages.text("playBackward.oldestReached"));
        }
        refresh();
    }

    /**
     * The rewinds, like the ▶ steps, only while paused, following the published history (the clock
     * ones also need a clock); the check follows the circuit's switch and the meter its published history while the
     * switch is on (running or not).
     */
    private void refresh() {
        if (disposed) {
            return;
        }
        HistorySummary history = openDocument.latestHistory();
        boolean running = openDocument.latestSnapshot().running();
        Optional<String> clockReason = StepReasons.ofClockRewind(running, history, openDocument.hasClock());
        keepHistoryAction.putValue(Action.SELECTED_KEY, openDocument.keepsHistory());
        rewind.enableUnless(StepReasons.ofEventRewind(running, history));
        rewindToClockEdge.enableUnless(clockReason);
        rewindClockCycle.enableUnless(clockReason);
        historyMeter.show(openDocument.keepsHistory(), history);
    }

    /** Takes back every control, listener and shortcut this view's «volver atrás» added; twice is once. */
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        teardown.run();
    }
}
