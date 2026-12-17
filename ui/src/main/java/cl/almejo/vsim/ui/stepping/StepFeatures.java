package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.document.Probe;
import cl.almejo.vsim.core.simulation.ClockEdgeMode;
import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.simulation.StepReport;
import cl.almejo.vsim.core.simulation.StepResult;
import cl.almejo.vsim.ui.actions.StepReasons;
import cl.almejo.vsim.ui.app.Animations;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.waveform.WaveformFeatures;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.panes.EveryPane;

import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JToolBar;
import java.awt.Component;
import java.awt.Dimension;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.LongSupplier;

/**
 * The steps forward in one editor view (M6.1-B, spec §4): «Avanzar al próximo evento», «Avanzar al próximo flanco de
 * reloj» (half a cycle) and «Avanzar un ciclo de reloj» as Simulación items, toolbar buttons (right after «Avanzar
 * 10 t», spec §4.4) and keys, the step text and the glow and pending-outline overlays. There is no mode to switch on:
 * they work whenever the simulation is paused, whoever paused it. Everything follows the canvas's snapshots: a new
 * {@link StepReport} lights its wires and moves the waveform cursor; running again forgets it.
 * {@link #dispose()} takes it all back. EDT only.
 */
public final class StepFeatures {

    private static final long NO_STEP = -1;

    private final EditorView view;
    private final OpenDocument openDocument;
    private final LongSupplier nanoClock;
    private final StepControl advance;
    private final StepControl clockEdge;
    private final StepControl clockCycle;
    private final JMenu simulationMenu;
    private final JMenuItem advanceItem;
    private final JMenuItem clockEdgeItem;
    private final JMenuItem clockCycleItem;
    private final JToolBar.Separator separator = new JToolBar.Separator();
    private final JButton advanceButton;
    private final JButton clockEdgeButton;
    private final JButton clockCycleButton;
    /**
     * The step text, shown in the status bar ({@link StepExtension}) while it says something. It gives way when the
     * bar is short: the whole text is in its tooltip.
     */
    private final JLabel status = new JLabel("");
    private final StepHighlightOverlay overlay;
    private final PendingOutlineOverlay pendingOverlay;
    private final List<Runnable> shortcutRemovers;
    private final List<Runnable> removeOverlays;
    private final Runnable removeSnapshotListener;
    private long shownSequence;
    /** The last search report seen, and the step that came with it when it found a change ({@link #NO_STEP}: none). */
    private long seenChangeSequence;
    private long changeStepSequence = NO_STEP;
    /** The time of the last snapshot shown; a smaller one means «Reiniciar» (M6.1-B). */
    private long shownTime;
    private boolean disposed;

    public StepFeatures(EditorView view, LongSupplier nanoClock) {
        this.view = view;
        this.openDocument = view.openDocument();
        this.nanoClock = nanoClock;
        this.advance = new StepControl("action.advance", StepIcons.ADVANCE, openDocument::advanceToNextEvent);
        this.clockEdge = new StepControl("action.advanceToClockEdge", StepIcons.CLOCK_EDGE,
                () -> openDocument.advanceToNextClockEdge(ClockEdgeMode.ANY));
        this.clockCycle = new StepControl("action.advanceClockCycle", StepIcons.CLOCK_CYCLE,
                () -> openDocument.advanceToNextClockEdge(ClockEdgeMode.FALLING));
        this.simulationMenu = view.menu(MenuId.SIMULATION);
        this.advanceItem = new JMenuItem(advance.action());
        this.clockEdgeItem = new JMenuItem(clockEdge.action());
        this.clockCycleItem = new JMenuItem(clockCycle.action());
        addMenuItems();
        this.advanceButton = new JButton(advance.action());
        this.clockEdgeButton = new JButton(clockEdge.action());
        this.clockCycleButton = new JButton(clockCycle.action());
        addToolbarButtons();
        status.setMinimumSize(new Dimension(0, 0));
        status.setVisible(false);
        this.shortcutRemovers = List.of(view.registerShortcutAction("simulation.advance", advance.action()),
                view.registerShortcutAction("simulation.advanceToClockEdge", clockEdge.action()),
                view.registerShortcutAction("simulation.advanceClockCycle", clockCycle.action()));
        Runnable repaintPanes = EveryPane.repaint(view);
        this.overlay = new StepHighlightOverlay(() -> view.canvas().scheme(), repaintPanes, nanoClock,
                () -> Animations.enabled(view.services().preferences()));
        this.pendingOverlay = new PendingOutlineOverlay(() -> view.canvas().scheme(), openDocument.registry(),
                repaintPanes);
        this.removeOverlays = List.of(EveryPane.addOverlay(view, overlay), EveryPane.addOverlay(view, pendingOverlay));
        this.shownSequence = latestStepSequence();
        this.removeSnapshotListener = EveryPane.addActivePaneSnapshotListener(view, this::snapshotPublished);
        refresh();
    }

    private void addMenuItems() {
        int index = indexAfterFixedStep(simulationMenu.getMenuComponents());
        simulationMenu.insert(advanceItem, index);
        simulationMenu.insert(clockEdgeItem, index + 1);
        simulationMenu.insert(clockCycleItem, index + 2);
    }

    /** {@code ActionIcons}, installed after this, hides the buttons' texts; their tooltips come from the actions. */
    private void addToolbarButtons() {
        JToolBar toolBar = view.toolBar();
        int index = indexAfterFixedStep(toolBar.getComponents());
        toolBar.add(separator, index);
        toolBar.add(advanceButton, index + 1);
        toolBar.add(clockEdgeButton, index + 2);
        toolBar.add(clockCycleButton, index + 3);
    }

    /** The last step made so far: one made before this view existed is not this view's to show. */
    private long latestStepSequence() {
        return openDocument.latestStep().map(StepReport::sequence).orElse(0L);
    }

    Action advanceAction() {
        return advance.action();
    }

    JButton advanceButton() {
        return advanceButton;
    }

    Action clockEdgeAction() {
        return clockEdge.action();
    }

    JButton clockEdgeButton() {
        return clockEdgeButton;
    }

    Action clockCycleAction() {
        return clockCycle.action();
    }

    JButton clockCycleButton() {
        return clockCycleButton;
    }

    /** The last forward item of the Simulación menu: «volver atrás» puts its items right after it. */
    JMenuItem clockCycleItem() {
        return clockCycleItem;
    }

    /**
     * Right after «Avanzar N t» and what {@link FixedStepFeatures} put next to it (spec §4.4: B's controls follow the
     * fixed step), in the menu and in the toolbar; at the end when it is not there.
     */
    private int indexAfterFixedStep(Component[] children) {
        for (int index = 0; index < children.length; index++) {
            if (children[index] instanceof AbstractButton button && button.getAction() == view.actions().step()) {
                int after = index + 1;
                while (after < children.length && children[after] instanceof JComponent companion
                        && companion.getClientProperty(FixedStepFeatures.COMPANION) != null) {
                    after++;
                }
                return after;
            }
        }
        return children.length;
    }

    /** The step text, for the status bar. */
    JLabel status() {
        return status;
    }

    StepHighlightOverlay overlay() {
        return overlay;
    }

    PendingOutlineOverlay pendingOverlay() {
        return pendingOverlay;
    }

    /**
     * Called with every snapshot the canvas shows: a step not shown yet lights its wires and, when it moved time,
     * moves the waveform cursor; then the actions and the label follow the snapshot.
     */
    void snapshotPublished(SimulationSnapshot snapshot) {
        if (disposed) {
            return;
        }
        // «Reiniciar» (time went back): what changed before is gone; running again: the values no longer match the glow
        if ((snapshot.time() < shownTime || snapshot.running()) && overlay.current().isPresent()) {
            overlay.clear();
        }
        shownTime = snapshot.time();
        Optional<StepReport> latest = openDocument.latestStep();
        // A step later than the snapshot was published after the canvas read it (the step is written before its
        // snapshot): it waits for its own snapshot, the next one. «Reiniciar» and running again forget it.
        if (latest.isPresent() && latest.get().sequence() > shownSequence
                && latest.get().result().time() <= snapshot.time()) {
            shownSequence = latest.get().sequence();
            showStep(latest.get().result(), snapshot);
        }
        showPending(snapshot);
        refresh(snapshot);
    }

    /** Outlines what has an event at the next event time while paused (spec §4.4). */
    private void showPending(SimulationSnapshot snapshot) {
        pendingOverlay.show(snapshot.running() ? PendingOutline.NONE
                : PendingOutline.of(openDocument.latestPendingComponents(), openDocument.document(), snapshot.token()));
    }

    private void showStep(StepResult result, SimulationSnapshot snapshot) {
        // the token of the snapshot that carried the step: if the circuit changed since, paint skips the glow
        overlay.show(StepHighlight.of(result.changedNets(), openDocument.netlist(), snapshot.token(),
                nanoClock.getAsLong()));
        // a paused click (time unchanged) must not move a cursor the user placed (contract note 10)
        if (result.time() != result.fromTime()) {
            WaveformFeatures.followStep(view, result.time());
        }
    }

    private void refresh() {
        refresh(openDocument.latestSnapshot());
    }

    private void refresh(SimulationSnapshot snapshot) {
        if (disposed) {
            return;
        }
        OptionalLong next = openDocument.latestNextEventTime();
        // they never come and go (I2): while they cannot run they are off and the tooltip says why
        advance.enableUnless(StepReasons.ofEventStep(snapshot.running(), next.isPresent()));
        Optional<String> clockReason = StepReasons.ofClockStep(snapshot.running(), openDocument.hasClock());
        clockEdge.enableUnless(clockReason);
        clockCycle.enableUnless(clockReason);
        showStepText(snapshot, next);
    }

    /** Where a step or a rewind left the simulation and what comes next; nothing after a pause with no step since. */
    private void showStepText(SimulationSnapshot snapshot, OptionalLong next) {
        Optional<StepResult> step = openDocument.latestStep().map(StepReport::result)
                .filter(result -> !snapshot.running());
        Optional<NetChangeReport> change = foundChange(snapshot);
        String text = step.map(result -> textOf(change, snapshot, result, next, false)).orElse("");
        if (!text.equals(status.getText())) {
            status.setText(text);
            status.setToolTipText(step.map(result -> textOf(change, snapshot, result, next, true)).orElse(null));
            status.setVisible(!text.isEmpty());
        }
    }

    private static String textOf(Optional<NetChangeReport> change, SimulationSnapshot snapshot, StepResult step,
                                 OptionalLong next, boolean inFull) {
        if (change.isPresent()) {
            return StepStatusText.ofChange(change.get(), Probe.FORMAT_HEX, step, next);
        }
        return inFull ? StepStatusText.inFull(snapshot.time(), step, next)
                : StepStatusText.of(snapshot.time(), step, next);
    }

    /**
     * The change a search found, while the step it ended with is still the latest one (whoever asked for the search,
     * the AI too): a later step, a click or a rewind goes back to the plain text. A report is tied to the step that
     * came with it the first time it is seen in a paused snapshot (the search writes its report and its step before the
     * snapshot that ends it, and says running until then).
     */
    private Optional<NetChangeReport> foundChange(SimulationSnapshot snapshot) {
        Optional<NetChangeReport> report = openDocument.latestNetChange();
        Optional<StepReport> step = openDocument.latestStep();
        if (report.isPresent() && !snapshot.running() && report.get().sequence() > seenChangeSequence) {
            seenChangeSequence = report.get().sequence();
            boolean found = report.get().outcome() == NetChangeReport.Outcome.FOUND;
            changeStepSequence = found && step.isPresent() && step.get().result().time() == report.get().time()
                    ? step.get().sequence() : NO_STEP;
        }
        return report.filter(each -> each.sequence() == seenChangeSequence && step.isPresent()
                && step.get().sequence() == changeStepSequence);
    }

    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        shortcutRemovers.forEach(Runnable::run);
        removeSnapshotListener.run();
        removeOverlays.forEach(Runnable::run);
        overlay.dispose();
        pendingOverlay.dispose();
        simulationMenu.remove(clockCycleItem);
        simulationMenu.remove(clockEdgeItem);
        simulationMenu.remove(advanceItem);
        JToolBar toolBar = view.toolBar();
        toolBar.remove(clockCycleButton);
        toolBar.remove(clockEdgeButton);
        toolBar.remove(advanceButton);
        toolBar.remove(separator);
        toolBar.revalidate();
        toolBar.repaint();
    }
}
