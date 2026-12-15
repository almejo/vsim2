package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.HistoryNotice;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.simulation.history.HistoryClearReason;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.icons.Icons;
import cl.almejo.vsim.ui.whatsnew.NewsTargets;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.panes.EveryPane;

import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JToolBar;
import java.awt.Dimension;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * «Volver atrás» in one editor view (spec 2026-12-14-volver-atras-design §1, §4.10): the check item «Guardar historia
 * para volver atrás» (a remembered preference every open circuit follows, with the memory limit of Preferencias ▸
 * Simulación), the three rewinds as items right after the forward steps and as ◀ buttons left of the ▶ ones, the
 * history label after the step label, and the status-bar notices when the history is cleared or its future discarded.
 * The rewinds follow the published history: disabled, never hidden, with the reason in their tooltip. Built after
 * {@link StepModeFeatures}, whose controls it places itself next to; {@link #dispose()} takes it all back. EDT only.
 */
public final class RewindFeatures {

    private final OpenDocument openDocument;
    private final AppPreferences preferences;
    private final StepModeFeatures stepMode;
    private final Consumer<String> notices;
    private final Action keepHistoryAction;
    private final Action rewindAction;
    private final Action rewindToClockEdgeAction;
    private final Action rewindClockCycleAction;
    private final JButton rewindButton;
    private final JButton rewindToClockEdgeButton;
    private final JButton rewindClockCycleButton;
    /** Takes no width while empty (history off, or outside the mode), like the step label it follows. */
    private final JLabel historyLabel = new JLabel() {
        @Override
        public Dimension getPreferredSize() {
            Dimension size = super.getPreferredSize();
            return getText() == null || getText().isEmpty() ? new Dimension(0, size.height) : size;
        }
    };
    private final Teardown teardown = new Teardown();
    private final Runnable preferenceListener = this::preferencesChanged;
    private final Runnable stepModeListener = this::refresh;
    /** What this view last handed the circuit's history, so other preferences changing hand it nothing. */
    private boolean appliedKeep;
    private long appliedLimit;
    /** The last history notice said; a newer one goes to the status bar once. */
    private long shownNoticeSequence;
    /** The reasons the tooltips say now, so a change while disabled rewrites them. */
    private List<String> shownReasons = List.of();
    private boolean disposed;

    /**
     * @param notices where the clearing and discarding notices go (the view's status bar; tests collect them)
     */
    public RewindFeatures(EditorView view, StepModeFeatures stepMode, Consumer<String> notices) {
        this.openDocument = view.openDocument();
        this.preferences = view.services().preferences();
        this.stepMode = stepMode;
        this.notices = notices;
        this.keepHistoryAction = Actions.of(Messages.text("action.keepHistory"),
                () -> preferences.setKeepHistory(!preferences.keepHistory()));
        this.rewindAction = rewindOf("action.rewind", StepIcons.REWIND, RewindKind.EVENT);
        this.rewindToClockEdgeAction = rewindOf("action.rewindToClockEdge", StepIcons.REWIND_CLOCK_EDGE,
                RewindKind.CLOCK_EDGE);
        this.rewindClockCycleAction = rewindOf("action.rewindClockCycle", StepIcons.REWIND_CLOCK_CYCLE,
                RewindKind.CLOCK_CYCLE);
        this.rewindButton = new JButton(rewindAction); // text and tooltip come from the action (ActionIcons)
        this.rewindToClockEdgeButton = new JButton(rewindToClockEdgeAction);
        this.rewindClockCycleButton = new JButton(rewindClockCycleAction);
        NewsTargets.register(rewindButton, NewsTargets.TOOLBAR_REWIND, NewsTargets.Side.BELOW);
        addMenuItems(view);
        addToolbarControls(view.toolBar());
        teardown.add(view.registerShortcutAction("simulation.keepHistory", keepHistoryAction));
        teardown.add(view.registerShortcutAction("simulation.rewind", rewindAction));
        teardown.add(view.registerShortcutAction("simulation.rewindToClockEdge", rewindToClockEdgeAction));
        teardown.add(view.registerShortcutAction("simulation.rewindClockCycle", rewindClockCycleAction));
        preferences.addListener(preferenceListener);
        teardown.add(() -> preferences.removeListener(preferenceListener));
        openDocument.addStepModeListener(stepModeListener);
        teardown.add(() -> openDocument.removeStepModeListener(stepModeListener));
        teardown.add(EveryPane.addActivePaneSnapshotListener(view, this::snapshotPublished));
        // a notice given before this view existed is not this view's to say
        this.shownNoticeSequence = openDocument.latestHistoryNotice().map(HistoryNotice::sequence).orElse(0L);
        startFollowingThePreferences();
        refresh();
    }

    private Action rewindOf(String nameKey, String icon, RewindKind kind) {
        String name = Messages.text(nameKey);
        Action action = Actions.of(name, () -> openDocument.rewind(kind));
        action.putValue(Action.SHORT_DESCRIPTION, name); // the tooltip the disabled reason is added to
        Icons.install(action, icon);
        return action;
    }

    /** The check item and the three rewinds, right after «Avanzar un ciclo de reloj». */
    private void addMenuItems(EditorView view) {
        JMenu simulationMenu = view.menu(MenuId.SIMULATION);
        JCheckBoxMenuItem keepHistoryItem = new JCheckBoxMenuItem(keepHistoryAction);
        keepHistoryItem.putClientProperty(Actions.SEARCH_TERMS, Messages.text("action.keepHistory.searchTerms"));
        JMenuItem rewindItem = new JMenuItem(rewindAction);
        rewindItem.putClientProperty(Actions.SEARCH_TERMS, Messages.text("action.rewind.searchTerms"));
        List<JMenuItem> items = List.of(keepHistoryItem, rewindItem, new JMenuItem(rewindToClockEdgeAction),
                new JMenuItem(rewindClockCycleAction));
        int index = Arrays.asList(simulationMenu.getMenuComponents()).indexOf(stepMode.clockCycleItem()) + 1;
        for (JMenuItem item : items) {
            simulationMenu.insert(item, index++);
            teardown.add(() -> simulationMenu.remove(item));
        }
    }

    /** The ◀ buttons right before the ▶ ones, and the history label right after the step label. */
    private void addToolbarControls(JToolBar toolBar) {
        teardown.add(toolBar::repaint); // undone last: after every control went
        teardown.add(toolBar::revalidate);
        int index = Arrays.asList(toolBar.getComponents()).indexOf(stepMode.advanceButton());
        for (JButton button : List.of(rewindButton, rewindToClockEdgeButton, rewindClockCycleButton)) {
            addToToolBar(toolBar, button, index++);
        }
        historyLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 4));
        addToToolBar(toolBar, historyLabel, Arrays.asList(toolBar.getComponents()).indexOf(stepMode.status()) + 1);
    }

    private void addToToolBar(JToolBar toolBar, JComponent component, int index) {
        toolBar.add(component, index);
        teardown.add(() -> toolBar.remove(component));
    }

    Action keepHistoryAction() {
        return keepHistoryAction;
    }

    Action rewindAction() {
        return rewindAction;
    }

    Action rewindToClockEdgeAction() {
        return rewindToClockEdgeAction;
    }

    Action rewindClockCycleAction() {
        return rewindClockCycleAction;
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

    JLabel historyLabel() {
        return historyLabel;
    }

    /** A circuit opened with the switch on starts keeping history; one opened with it off is left as it is. */
    private void startFollowingThePreferences() {
        appliedKeep = preferences.keepHistory();
        appliedLimit = preferences.historyLimitBytes();
        if (appliedKeep) {
            openDocument.setHistory(true, appliedLimit);
        }
    }

    /** The switch or the limit changed (here, in another window, in Preferencias): the circuit's history follows. */
    private void preferencesChanged() {
        if (disposed) {
            return;
        }
        boolean keep = preferences.keepHistory();
        long limit = preferences.historyLimitBytes();
        if (keep != appliedKeep || limit != appliedLimit) {
            appliedKeep = keep;
            appliedLimit = limit;
            openDocument.setHistory(keep, limit);
        }
        refresh();
    }

    /** Called with every snapshot the canvas shows: a new history notice is said, then the controls follow. */
    void snapshotPublished(SimulationSnapshot snapshot) {
        if (disposed) {
            return;
        }
        Optional<HistoryNotice> notice = openDocument.latestHistoryNotice()
                .filter(latest -> latest.sequence() > shownNoticeSequence);
        if (notice.isPresent()) {
            shownNoticeSequence = notice.get().sequence();
            notices.accept(noticeText(notice.get()));
        }
        refresh();
    }

    private static String noticeText(HistoryNotice notice) {
        return notice.clearReason().map(RewindFeatures::clearedText)
                .orElseGet(() -> Messages.text("history.futureDiscarded"));
    }

    private static String clearedText(HistoryClearReason reason) {
        return switch (reason) {
            case EDIT -> Messages.text("history.cleared.edit");
            case RESTART -> Messages.text("history.cleared.restart");
            case MEMORY_EDIT -> Messages.text("history.cleared.memoryEdit");
            case TURNED_OFF -> Messages.text("history.cleared.turnedOff");
        };
    }

    /**
     * The rewinds follow the published history (while running too: a rewind pauses first), the edge ones also need a
     * clock; the check follows the preference and the label speaks in «Paso a paso» with the history on.
     */
    private void refresh() {
        if (disposed) {
            return;
        }
        HistorySummary history = openDocument.latestHistory();
        boolean clockStepsPossible = openDocument.hasClock();
        keepHistoryAction.putValue(Action.SELECTED_KEY, preferences.keepHistory());
        rewindAction.setEnabled(history.canRewind());
        rewindToClockEdgeAction.setEnabled(history.canRewind() && clockStepsPossible);
        rewindClockCycleAction.setEnabled(history.canRewind() && clockStepsPossible);
        followReasons(history, clockStepsPossible);
        String text = openDocument.stepMode() ? HistoryStatusText.of(history) : "";
        if (!text.equals(historyLabel.getText())) {
            historyLabel.setText(text);
        }
    }

    /** Rewrites the disabled reasons when they change while the actions stay disabled. */
    private void followReasons(HistorySummary history, boolean clockStepsPossible) {
        String eventReason = reason(history, true);
        String edgeReason = reason(history, clockStepsPossible);
        List<String> reasons = List.of(eventReason, edgeReason);
        if (reasons.equals(shownReasons)) {
            return;
        }
        shownReasons = reasons;
        Actions.disabledBecause(rewindAction, () -> eventReason);
        Actions.disabledBecause(rewindToClockEdgeAction, () -> edgeReason);
        Actions.disabledBecause(rewindClockCycleAction, () -> edgeReason);
    }

    /** Why a rewind cannot go back now: the history is off, it is at its oldest step, or there is no clock. */
    private static String reason(HistorySummary history, boolean clockStepsPossible) {
        if (!history.enabled()) {
            return Messages.text("history.reason.off");
        }
        if (!history.canRewind()) {
            return Messages.text("history.reason.oldest");
        }
        return clockStepsPossible ? "" : Messages.text("history.reason.noClock");
    }

    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        teardown.run();
    }
}
