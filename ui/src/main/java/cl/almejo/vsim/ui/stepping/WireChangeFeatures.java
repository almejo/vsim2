package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.simulation.NetChangeRequest;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.actions.StepReasons;
import cl.almejo.vsim.ui.actions.StepReasons.WireChoice;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.canvas.FrameTicker;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.theme.WrappedToolTip;
import cl.almejo.vsim.ui.whatsnew.NewsTargets;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.panes.EveryPane;

import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.event.MouseEvent;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * «Avanzar hasta que cambie» and «Retroceder hasta que cambie» in one editor view (spec
 * 2026-12-16-hasta-que-cambie-un-cable §3): the simulation goes right after the next, or the previous, change of the
 * watched wire. Each is one action for its toolbar button (at the outer ends of the steps: ◀ left of «◀ ciclo», ▶
 * right of «ciclo ▶»), its Simulación item (after the cycle ones), its key (F9, Mayús+F9) and the right click on a
 * wire; off with its reason in the tooltip, never hidden. The wire is the selected one, else the last one searched
 * ({@link WatchedWire}); the tooltips name it. A search that lasts shows its strip and stops with Esc, the strip's
 * button or «Pausar» ({@link WireSearchSession}). Built after {@link RewindFeatures}; {@link #dispose()} takes it all
 * back, stopping a search that goes on. EDT only.
 */
public final class WireChangeFeatures {

    private static final int FRAME_MILLISECONDS = 50;

    private final EditorView view;
    private final OpenDocument openDocument;
    private final StepControl advance;
    private final StepControl rewind;
    private final JMenuItem advanceItem;
    private final JMenuItem rewindItem;
    private final JButton advanceButton;
    private final JButton rewindButton;
    private final WireSearchSession session;
    private final Teardown teardown = new Teardown();
    /** The last wire searched: what is watched while no wire is selected (a click on a switch must not lose it). */
    private Optional<ElementId> lastSearched = Optional.empty();
    private boolean disposed;

    /** @param notices where the final notices go (the view's banner and status bar; tests collect them) */
    public WireChangeFeatures(EditorView view, StepFeatures steps, RewindFeatures rewinds, Consumer<String> notices) {
        this(view, steps, rewinds, notices, WireSearchSession.Engine.of(view.openDocument()),
                FrameTicker.swing(FRAME_MILLISECONDS), System::currentTimeMillis);
    }

    WireChangeFeatures(EditorView view, StepFeatures steps, RewindFeatures rewinds, Consumer<String> notices,
                       WireSearchSession.Engine engine, FrameTicker ticker, LongSupplier clock) {
        this.view = view;
        this.openDocument = view.openDocument();
        this.session = new WireSearchSession(engine, new ViewStrip(view), notices, ticker, clock);
        this.advance = new StepControl("action.advanceToWireChange", StepIcons.WIRE_CHANGE, () -> ask(false));
        this.rewind = new StepControl("action.rewindToWireChange", StepIcons.REWIND_WIRE_CHANGE, () -> ask(true));
        this.advanceItem = new WireChangeItem(advance.action());
        this.rewindItem = new WireChangeItem(rewind.action());
        this.advanceButton = new WireChangeButton(advance.action());
        this.rewindButton = new WireChangeButton(rewind.action());
        teardown.add(session::dispose);
        addMenuItems(steps, rewinds);
        addToolbarButtons(steps, rewinds);
        NewsTargets.register(advanceButton, NewsTargets.TOOLBAR_WIRE_CHANGE, NewsTargets.Side.BELOW);
        hookUp(view);
        refresh(openDocument.latestSnapshot());
    }

    /** The keys, the right click, Esc and everything that makes the controls follow the circuit. */
    private void hookUp(EditorView view) {
        teardown.add(view.registerShortcutAction("simulation.advanceToWireChange", advance.action()));
        teardown.add(view.registerShortcutAction("simulation.rewindToWireChange", rewind.action()));
        teardown.add(view.addContextMenuContributor(new WireChangeMenuContributor(advance.action(),
                rewind.action())));
        teardown.add(view.forEachPane(pane -> pane.addEscapeClaim(session::going, session::stopByUser)));
        Runnable follow = () -> refresh(openDocument.latestSnapshot());
        view.selection().addListener(follow);
        teardown.add(() -> view.selection().removeListener(follow));
        openDocument.addChangeListener(follow);
        teardown.add(() -> openDocument.removeChangeListener(follow));
        Runnable historySwitched = () -> {
            follow.run();
            // the published history changes once the simulation thread took the switch: look again then
            openDocument.requestHistorySummary().thenRun(() -> SwingUtilities.invokeLater(follow));
        };
        openDocument.addHistorySwitchListener(historySwitched);
        teardown.add(() -> openDocument.removeHistorySwitchListener(historySwitched));
        teardown.add(EveryPane.addActivePaneSnapshotListener(view, this::snapshotPublished));
    }

    private void addMenuItems(StepFeatures steps, RewindFeatures rewinds) {
        JMenu simulationMenu = view.menu(MenuId.SIMULATION);
        advanceItem.putClientProperty(Actions.SEARCH_TERMS, Messages.text("action.advanceToWireChange.searchTerms"));
        rewindItem.putClientProperty(Actions.SEARCH_TERMS, Messages.text("action.rewindToWireChange.searchTerms"));
        // the later item first: the earlier one's index does not move
        simulationMenu.insert(rewindItem, indexOf(simulationMenu.getMenuComponents(),
                rewinds.rewindClockCycleItem()) + 1);
        simulationMenu.insert(advanceItem, indexOf(simulationMenu.getMenuComponents(), steps.clockCycleItem()) + 1);
        teardown.add(() -> simulationMenu.remove(advanceItem));
        teardown.add(() -> simulationMenu.remove(rewindItem));
    }

    private void addToolbarButtons(StepFeatures steps, RewindFeatures rewinds) {
        JToolBar toolBar = view.toolBar();
        teardown.add(toolBar::repaint); // undone last: after both buttons went
        teardown.add(toolBar::revalidate);
        toolBar.add(advanceButton, indexOf(toolBar.getComponents(), steps.clockCycleButton()) + 1);
        toolBar.add(rewindButton, indexOf(toolBar.getComponents(), rewinds.rewindClockCycleButton()));
        teardown.add(() -> toolBar.remove(advanceButton));
        teardown.add(() -> toolBar.remove(rewindButton));
    }

    private static int indexOf(Component[] children, Component child) {
        return Arrays.asList(children).indexOf(child);
    }

    /** The one action of the button, the item, the key and the right click: look for the change of the watched wire. */
    private void ask(boolean backward) {
        if (watched() instanceof WatchedWire.Chosen chosen) {
            lastSearched = Optional.of(chosen.wire());
            session.start(new NetChangeRequest(chosen.netId(), chosen.name(), backward));
        }
    }

    private WatchedWire watched() {
        return WatchedWire.of(view.selection(), lastSearched, openDocument, () -> view.canvas().highlights()
                .topLevelNets(openDocument.document(), openDocument.netlist()));
    }

    /** Called with every snapshot the canvas shows: the search is looked at and the controls follow. */
    void snapshotPublished(SimulationSnapshot snapshot) {
        if (disposed) {
            return;
        }
        session.poll();
        refresh(snapshot);
    }

    /**
     * Like the other steps they work only while paused (a search counts as running); then the wire says: none, several
     * nets, nothing driving it, and forward whether events are left, backward whether the history reaches back.
     */
    private void refresh(SimulationSnapshot snapshot) {
        if (disposed) {
            return;
        }
        if (snapshot.running()) { // no need to look for the wire while it cannot be asked
            advance.enableUnless(StepReasons.ofWireStepWhileRunning());
            rewind.enableUnless(StepReasons.ofWireStepWhileRunning());
            return;
        }
        Look look = Look.of(watched());
        HistorySummary history = openDocument.latestHistory();
        Optional<String> shortName = look.name().map(NetChangeText::shortName);
        advance.rename(NetChangeText.actionName(false, shortName), NetChangeText.actionName(false, look.name()));
        rewind.rename(NetChangeText.actionName(true, shortName), NetChangeText.actionName(true, look.name()));
        // what a saved future holds (even only logged inputs) is something pending too: the engine finds its change
        boolean somethingPending = openDocument.latestNextEventTime().isPresent() || history.hasFuture();
        advance.enableUnless(StepReasons.ofWireAdvance(false, look.choice(), look.driven(), somethingPending));
        rewind.enableUnless(StepReasons.ofWireRewind(false, history, look.choice()));
    }

    /** What the controls need of the watched wire: its name for the texts, why there is none, whether it is driven. */
    private record Look(Optional<String> name, WireChoice choice, boolean driven) {

        static Look of(WatchedWire watched) {
            return switch (watched) {
                case WatchedWire.Chosen chosen -> new Look(Optional.of(chosen.name()), WireChoice.CHOSEN,
                        chosen.driven());
                case WatchedWire.Missing missing -> new Look(Optional.empty(), missing.choice(), true);
            };
        }
    }

    Action advanceAction() {
        return advance.action();
    }

    Action rewindAction() {
        return rewind.action();
    }

    JButton advanceButton() {
        return advanceButton;
    }

    JButton rewindButton() {
        return rewindButton;
    }

    JMenuItem advanceItem() {
        return advanceItem;
    }

    JMenuItem rewindItem() {
        return rewindItem;
    }

    /** Takes back every control, listener, key and the strip, stopping a search that goes on; twice is once. */
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        teardown.run();
    }

    /** A toolbar button whose tooltip, with the whole name of the wire, wraps when it is long. */
    private static final class WireChangeButton extends JButton {

        WireChangeButton(Action action) {
            super(action);
        }

        @Override
        public String getToolTipText(MouseEvent event) {
            return WrappedToolTip.ofLong(getToolTipText());
        }
    }

    /** The strip over the circuit the view shows now (a machine's diagram takes its place too). */
    private static final class ViewStrip implements WireSearchSession.Strip {

        private final EditorView view;
        private Optional<SearchStrip> shown = Optional.empty();

        ViewStrip(EditorView view) {
            this.view = view;
        }

        @Override
        public void show(String text, Runnable onStop) {
            if (shown.isEmpty()) {
                shown = Optional.of(new SearchStrip(view.shownCanvas()));
            }
            shown.get().show(text, onStop);
        }

        @Override
        public void hide() {
            shown.ifPresent(SearchStrip::hide);
            shown = Optional.empty();
        }
    }
}
