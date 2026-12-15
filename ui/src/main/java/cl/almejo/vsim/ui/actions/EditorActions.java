package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.core.command.Command;
import cl.almejo.vsim.core.command.History;
import cl.almejo.vsim.core.command.HistoryListener;
import cl.almejo.vsim.core.command.RemoveElementsCommand;
import cl.almejo.vsim.core.command.MirrorElementsCommand;
import cl.almejo.vsim.core.command.RotateElementsCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.ConstantFormatChange;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.simulation.SimulationSpeeds;
import cl.almejo.vsim.ui.about.AboutInformation;
import cl.almejo.vsim.ui.about.AboutPresenter;
import cl.almejo.vsim.ui.about.LinkOpener;
import cl.almejo.vsim.ui.about.ProblemReportLink;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitBounds;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.canvas.DrawnBounds;
import cl.almejo.vsim.ui.canvas.Selection;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.ConfigureDialog;
import cl.almejo.vsim.ui.panels.PinJoinRefusal;
import cl.almejo.vsim.ui.panels.TextRenderers;
import cl.almejo.vsim.ui.shortcuts.ShortcutCatalog;
import cl.almejo.vsim.ui.tools.PanTool;
import cl.almejo.vsim.ui.tools.SelectTool;
import cl.almejo.vsim.ui.tools.ZoomTool;
import cl.almejo.vsim.ui.tunnel.TunnelNames;
import cl.almejo.vsim.ui.waveform.ProbeNames;
import cl.almejo.vsim.ui.waveform.TimeAxis;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.Menus;
import cl.almejo.vsim.ui.window.WindowCommands;

import javax.swing.Action;
import javax.swing.JComboBox;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Every user command of an editor window, as Swing actions whose enabled state follows the editor. */
public final class EditorActions {

    /** The speed selector's choices in units per millisecond; the infinite one runs as fast as the engine can. */
    public static final List<Double> SPEEDS = SimulationSpeeds.AVAILABLE;

    /** The icon before the speed selector in the toolbar, by file name under {@code icons/} (M6.1-E). */
    public static final String SPEED_ICON = "speed";

    /** Longer names of what a view shows are cut with «…» in «Nueva vista de «X»». */
    private static final int NEW_VIEW_NAME_LIMIT = 32;

    private final OpenDocument openDocument;
    /** The active pane, resolved whenever an action runs (the window may be split). */
    private final Supplier<CircuitCanvas> activePane;
    private final Selection selection;
    private final int menuMask = ShortcutCatalog.menuMask();
    private final HistoryListener historyListener = history -> refresh();
    /** How far «Avanzar N t» goes (M6.1-B: the preference, followed by {@code FixedStepFeatures}). */
    private long stepUnits = AppPreferences.DEFAULT_STEP_UNITS;

    private final Action newDocument;
    private final Action open;
    private final Action save;
    private final Action saveAs;
    private final Action closeTab;
    private final Action closeWindow;
    private final Action exit;
    private final Action undo;
    private StepRunner steps;
    private final Action redo;
    private final Action delete;
    private final List<Consumer<Set<ElementId>>> deleteListeners = new CopyOnWriteArrayList<>();
    /** Grid units a Mayús+arrow moves the selection. */
    private static final int FAR_NUDGE = 5;

    private final Map<String, Action> moveActions = new LinkedHashMap<>();
    private final Action rotateClockwise;
    private final Action rotateCounterClockwise;
    private final Action mirrorHorizontal;
    private final Action mirrorVertical;
    private final Action configure;
    private final Action selectTool;
    private final Action panTool;
    private final Action zoomTool;
    private final Action zoomIn;
    private final Action zoomOut;
    private final Action zoomReset;
    private final Action zoomToFit;
    private final Action zoomToSelection;
    private final Action centerView;
    private final Action start;
    private final Action pause;
    private final Action restart;
    private final Action startOrPause;
    private final Action playBackward;
    /** Why «Reproducir hacia atrás» is off, as its tooltip says it now. */
    private Optional<String> whyNotPlayBackward = Optional.empty();
    private final Action step;
    private final Runnable refreshStepTooltip;
    private final Action newEmptyTab;
    private final Action newView;
    private final Action newWindowWithCircuit;
    private final Action moveGroup;
    private final WindowCommands window;
    private final Action foldGroup;
    private final Action nextTab;
    private final Action previousTab;
    private final Action closeComponents;
    private final Action reopenClosedTab;
    private final Action about;
    private final Action reportProblem;
    /** What the zoom actions act on instead of the active pane (a machine's diagram); empty for a circuit. */
    private Optional<ContentZoom> contentZoom = Optional.empty();
    /** What «Borrar» deletes instead of the circuit's selection (a machine's diagram); empty for a circuit. */
    private Optional<ContentDeletion> contentDeletion = Optional.empty();
    /** The history Deshacer and Rehacer follow instead of the circuit's (a test's draft); empty for the circuit's. */
    private Optional<StepSource> stepSource = Optional.empty();
    private Runnable stopFollowingStepSource = () -> { };
    /** Deshacer's and Rehacer's tooltips before a step source was installed, given back when it goes. */
    private Object usualUndoDescription;
    private Object usualRedoDescription;

    /**
     * The actions of one window: {@code activePane} (its active pane) is resolved each time an action runs (zoom, centre,
     * the Configure dialog's owner, the nudges' tool check), {@code selection} is the window's one selection and the
     * tool actions go through {@code toolChoice} to every pane. The window feeds {@link #refreshSimulationButtons}.
     */
    public EditorActions(OpenDocument openDocument, Supplier<CircuitCanvas> activePane, Selection selection,
                         ToolChoice toolChoice, WindowCommands window, AboutPresenter aboutPresenter) {
        this(openDocument, activePane, selection, toolChoice, window, aboutPresenter, LinkOpener.desktop(),
                AboutInformation::current);
    }

    /** As above, with the browser and the installation data «Reportar un problema…» uses injected (tests). */
    public EditorActions(OpenDocument openDocument, Supplier<CircuitCanvas> activePane, Selection selection,
                         ToolChoice toolChoice, WindowCommands window, AboutPresenter aboutPresenter,
                         LinkOpener links, Supplier<AboutInformation> information) {
        this.openDocument = openDocument;
        this.steps = new StepRunner() {
            @Override
            public void undo() {
                openDocument.history().undo();
            }

            @Override
            public void redo() {
                openDocument.history().redo();
            }
        };
        this.activePane = activePane;
        this.selection = selection;
        newDocument = Actions.of(Messages.text("action.new"), shortcut(KeyEvent.VK_N, 0), window::newDocument);
        open = Actions.of(Messages.text("action.open"), shortcut(KeyEvent.VK_O, 0), window::open);
        save = Actions.of(Messages.text("action.save"), shortcut(KeyEvent.VK_S, 0), window::save);
        saveAs = Actions.of(Messages.text("action.saveAs"), shortcut(KeyEvent.VK_S, InputEvent.SHIFT_DOWN_MASK),
                window::saveAs);
        closeTab = Actions.of(Messages.text("action.closeTab"), shortcut(KeyEvent.VK_W, 0), window::closeTab);
        closeWindow = Actions.of(Messages.text("action.closeWindow"),
                shortcut(KeyEvent.VK_W, InputEvent.SHIFT_DOWN_MASK), window::closeWindow);
        exit = Actions.of(Messages.text("action.exit"), shortcut(KeyEvent.VK_Q, 0), window::exit);
        undo = Actions.of(Messages.text("action.undo"), shortcut(KeyEvent.VK_Z, 0), this::undoStep);
        redo = Actions.of(Messages.text("action.redo"), shortcut(KeyEvent.VK_Z, InputEvent.SHIFT_DOWN_MASK),
                this::redoStep);
        delete = Actions.of(Messages.text("action.delete"), null, this::deleteSelection);
        rotateClockwise = Actions.of(Messages.text("action.rotateClockwise"), null, () -> rotateSelection(true));
        rotateCounterClockwise = Actions.of(Messages.text("action.rotateCounterClockwise"), null,
                () -> rotateSelection(false));
        mirrorHorizontal = Actions.of(Messages.text("action.mirrorHorizontal"), null,
                () -> mirrorSelection(MirrorElementsCommand.Direction.HORIZONTAL));
        mirrorVertical = Actions.of(Messages.text("action.mirrorVertical"), null,
                () -> mirrorSelection(MirrorElementsCommand.Direction.VERTICAL));
        explainSelectionAction(delete, "tooltip.delete");
        explainSelectionAction(rotateClockwise, "tooltip.rotateClockwise");
        explainSelectionAction(rotateCounterClockwise, "tooltip.rotateCounterClockwise");
        explainMirrorAction(mirrorHorizontal, "tooltip.mirrorHorizontal");
        explainMirrorAction(mirrorVertical, "tooltip.mirrorVertical");
        addMoveActions("edit.moveLeft", "action.moveLeft", -1, 0);
        addMoveActions("edit.moveRight", "action.moveRight", 1, 0);
        addMoveActions("edit.moveUp", "action.moveUp", 0, -1);
        addMoveActions("edit.moveDown", "action.moveDown", 0, 1);
        addFarMoveActions();
        configure = Actions.of(Messages.text("action.configure"), null,
                () -> singleConfigurable().ifPresent(this::configure));
        Actions.disabledBecause(configure, () -> Messages.text(selection.isEmpty() ? "reason.needsSelection"
                : "reason.configureOne"));
        selectTool = Actions.of(Messages.text("action.toolSelect"), null, toolChoice::useDefault);
        panTool = Actions.of(Messages.text("action.toolPan"), null, () -> toolChoice.choose(PanTool::new));
        zoomTool = Actions.of(Messages.text("action.toolZoom"), null, () -> toolChoice.choose(ZoomTool::new));
        zoomTool.putValue(Action.SHORT_DESCRIPTION, Messages.text("tooltip.toolZoom"));
        zoomIn = Actions.of(Messages.text("action.zoomIn"), shortcut(KeyEvent.VK_EQUALS, 0),
                () -> zoom(ContentZoom::zoomIn, CircuitCanvas::zoomIn));
        zoomOut = Actions.of(Messages.text("action.zoomOut"), shortcut(KeyEvent.VK_MINUS, 0),
                () -> zoom(ContentZoom::zoomOut, CircuitCanvas::zoomOut));
        zoomReset = Actions.of(Messages.text("action.zoomReset"), shortcut(KeyEvent.VK_0, 0),
                () -> zoom(ContentZoom::resetZoom, CircuitCanvas::resetZoom));
        zoomToFit = Actions.of(Messages.text("action.zoomToFit"), null,
                () -> zoom(ContentZoom::zoomToFit, pane -> zoomToCircuit()));
        AcceleratorTooltip.install(zoomToFit, () -> Messages.text("tooltip.zoomToFit"));
        zoomToSelection = Actions.of(Messages.text("action.zoomToSelection"), null, this::zoomToSelected);
        AcceleratorTooltip.install(zoomToSelection, () -> Messages.text("tooltip.zoomToSelection"));
        Actions.disabledBecause(zoomToSelection, () -> Messages.text("reason.needsSelection"));
        centerView = Actions.of(Messages.text("action.centerView"), null,
                () -> zoom(ContentZoom::center, CircuitCanvas::centerCircuit));
        start = Actions.of(Messages.text("action.start"), null, this::startSimulation);
        pause = Actions.of(Messages.text("action.pause"), null, this::pauseSimulation);
        startOrPause = Actions.of(Messages.text("action.startOrPause"), KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0),
                this::startOrPauseSimulation);
        playBackward = Actions.of(Messages.text("action.playBackward"),
                KeyStroke.getKeyStroke(KeyEvent.VK_F5, InputEvent.SHIFT_DOWN_MASK), this::playSimulationBackward);
        playBackward.putValue(Action.SHORT_DESCRIPTION, Messages.text("action.playBackward"));
        restart = Actions.of(Messages.text("action.restart"), shortcut(KeyEvent.VK_F5, 0), openDocument::restart);
        step = Actions.of(Messages.text("action.step"), KeyStroke.getKeyStroke(KeyEvent.VK_F6, 0),
                () -> openDocument.step(stepUnits));
        refreshStepTooltip = AcceleratorTooltip.installWithoutKey(step,
                () -> Messages.format("tooltip.step", TimeAxis.format(stepUnits)));
        Actions.disabledBecause(step, () -> StepReasons.ofFixedStep(true).orElseThrow()); // only a run turns it off
        setStepUnits(stepUnits);
        newEmptyTab = Actions.of(Messages.text("action.newEmptyTab"), shortcut(KeyEvent.VK_T, 0),
                window::newEmptyTab);
        newView = Actions.of(Messages.text("action.newWindow"), null, window::newView);
        newWindowWithCircuit = Actions.of(Messages.text("action.newWindowWithCircuit"),
                shortcut(KeyEvent.VK_N, InputEvent.SHIFT_DOWN_MASK), window::newWindowWithCircuit);
        moveGroup = Actions.of(Messages.text("action.moveGroup"), null, window::moveGroupToNewWindow);
        Actions.disabledBecause(moveGroup, () -> Messages.text("reason.oneGroup"));
        this.window = window;
        foldGroup = Actions.of(Messages.text("action.foldGroup"), null, window::toggleFold);
        // Ctrl on every platform: ⌘+Tab is the system's application switcher on macOS
        nextTab = Actions.of(Messages.text("action.nextTab"),
                KeyStroke.getKeyStroke(KeyEvent.VK_TAB, InputEvent.CTRL_DOWN_MASK), window::nextTab);
        previousTab = Actions.of(Messages.text("action.previousTab"),
                KeyStroke.getKeyStroke(KeyEvent.VK_TAB, InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK),
                window::previousTab);
        closeComponents = Actions.of(Messages.text("action.closeComponents"), null, window::closeComponents);
        reopenClosedTab = Actions.of(Messages.text("action.reopenClosedTab"),
                shortcut(KeyEvent.VK_T, InputEvent.SHIFT_DOWN_MASK), window::reopenClosedTab);
        Actions.disabledBecause(reopenClosedTab, () -> Messages.text("reason.noClosedTabs"));
        reopenClosedTab.setEnabled(window.hasClosedTabs());
        about = Actions.of(Messages.text("action.about"), null, () -> aboutPresenter.show(activePane.get()));
        reportProblem = Actions.of(Messages.text("action.reportProblem"), null,
                () -> links.open(ProblemReportLink.url(information.get(), Messages.locale())));

        openDocument.history().addListener(historyListener);
        selection.addListener(this::refresh);
        refresh();
        refreshSimulationButtons(true);
    }

    public Action newDocument() { return newDocument; }
    public Action open() { return open; }
    public Action save() { return save; }
    public Action saveAs() { return saveAs; }
    public Action closeWindow() { return closeWindow; }
    public Action exit() { return exit; }
    /** «Nueva ventana con este circuito» (Ctrl+Mayús+N). */
    public Action newWindowWithCircuit() { return newWindowWithCircuit; }
    /** «Mover el grupo a una ventana nueva». */
    public Action moveGroup() { return moveGroup; }
    /**
     * «Mover el grupo a una ventana nueva» is on only while the window holds another group (I14): asked when Ventana
     * opens and by the window when its groups change.
     */
    public void refreshWindowActions() {
        moveGroup.setEnabled(window.holdsOtherGroups());
        reopenClosedTab.setEnabled(window.hasClosedTabs());
    }

    /** «Plegar / desplegar el grupo». */
    public Action foldGroup() { return foldGroup; }
    /** «Pestaña siguiente» (Ctrl+Tab). */
    public Action nextTab() { return nextTab; }
    /** «Pestaña anterior» (Ctrl+Mayús+Tab). */
    public Action previousTab() { return previousTab; }
    /** «Cerrar pestaña» (Ctrl+W), in Archivo and in Ventana. */
    public Action closeTab() { return closeTab; }
    /** «Cerrar los componentes de este circuito». */
    public Action closeComponents() { return closeComponents; }
    /** «Reabrir pestaña cerrada» (Ctrl+Mayús+T), right after «Cerrar los componentes de este circuito». */
    public Action reopenClosedTab() { return reopenClosedTab; }
    /**
     * What Deshacer / Rehacer run: by default the history's step, here; the view gives one that shows the place of a
     * step made in another tab first ({@code UndoInItsPlace}).
     */
    public interface StepRunner {
        void undo();

        void redo();
    }

    /** Deshacer and Rehacer run their step through {@code runner} from now on. */
    public void runStepsWith(StepRunner runner) {
        steps = Objects.requireNonNull(runner, "runner");
    }

    /**
     * Another history Deshacer and Rehacer follow while it is installed with {@link #stepsInstead} (plan 2026-11-14,
     * hito 4 task 3: the test mode's draft, whose steps never reach the circuit's history). EDT only.
     */
    public interface StepSource {

        /** Whether there is a step to undo: Deshacer is enabled. */
        boolean canUndo();

        /** Whether there is a step to redo: Rehacer is enabled. */
        boolean canRedo();

        /**
         * Deshacer's whole text while there is a step to undo, already translated («Deshacer (prueba): mover
         * estado»); empty for the plain «Deshacer».
         */
        Optional<String> undoName();

        /** Rehacer's whole text while there is a step to redo, already translated; empty for the plain «Rehacer». */
        Optional<String> redoName();

        /** Why Deshacer is disabled, as its tooltip, while {@link #canUndo()} is false; empty for none. */
        default Optional<String> cannotUndoReason() {
            return Optional.empty();
        }

        /** Why Rehacer is disabled, as its tooltip, while {@link #canRedo()} is false; empty for none. */
        default Optional<String> cannotRedoReason() {
            return Optional.empty();
        }

        /** Undoes the last step (Deshacer, Ctrl+Z, the toolbar button). */
        void undo();

        /** Redoes the last undone step (Rehacer, Ctrl+Mayús+Z). */
        void redo();

        /**
         * Runs {@code listener} after every change of the answers above (a step made, undone or redone); returns its
         * removal.
         */
        Runnable addListener(Runnable listener);
    }

    /**
     * Deshacer and Rehacer follow {@code source} instead of the circuit's history until the returned runnable runs:
     * their names, whether they are enabled, their tooltips while disabled ({@link StepSource#cannotUndoReason()})
     * and what they run. The circuit's history keeps changing meanwhile (the simulation, another tab) without
     * changing them. Installing another source replaces this one; then this one's runnable does nothing. Running the
     * runnable gives them back to the circuit's history (through the view's {@link StepRunner}, as before) and their
     * usual tooltips; running it twice does nothing more. A tool drawing between clicks (a continuous wire) still
     * drops its last corner first, as with the circuit's history.
     */
    public Runnable stepsInstead(StepSource source) {
        Objects.requireNonNull(source, "source");
        stopFollowingStepSource.run();
        if (stepSource.isEmpty()) {
            usualUndoDescription = undo.getValue(Action.SHORT_DESCRIPTION);
            usualRedoDescription = redo.getValue(Action.SHORT_DESCRIPTION);
        }
        stepSource = Optional.of(source);
        stopFollowingStepSource = source.addListener(this::refresh);
        refresh();
        return () -> stopSteppingInstead(source);
    }

    private void stopSteppingInstead(StepSource source) {
        if (stepSource.filter(installed -> installed == source).isPresent()) {
            stopFollowingStepSource.run();
            stopFollowingStepSource = () -> { };
            stepSource = Optional.empty();
            undo.putValue(Action.SHORT_DESCRIPTION, usualUndoDescription);
            redo.putValue(Action.SHORT_DESCRIPTION, usualRedoDescription);
            refresh();
        }
    }

    /** F5: a simulation that moves by itself (forward or backward) pauses; a paused one runs forward. */
    private void startOrPauseSimulation() {
        if (openDocument.latestSnapshot().running()) {
            pauseSimulation();
        } else {
            startSimulation();
        }
    }

    private void startSimulation() {
        openDocument.resume();
        markTransport(start);
    }

    private void pauseSimulation() {
        openDocument.pause();
        markTransport(pause);
    }

    private void playSimulationBackward() {
        openDocument.playBackward();
        markTransport(playBackward);
    }

    /**
     * Marks {@code chosen} among the toolbar's ◀ ⏸ ▶ at once (a click on the marked one would otherwise unmark it);
     * the next snapshot confirms it ({@link #refreshSimulationButtons}).
     */
    private void markTransport(Action chosen) {
        for (Action transport : List.of(playBackward, pause, start)) {
            transport.putValue(Action.SELECTED_KEY, transport == chosen);
        }
    }

    /** «Reproducir hacia atrás» is on while it plays or can; off, its tooltip says why, and follows the reason. */
    private void refreshPlayBackward(boolean playingBackward) {
        Optional<String> reason = playingBackward ? Optional.empty()
                : StepReasons.ofPlayBackward(openDocument.latestHistory());
        playBackward.setEnabled(reason.isEmpty());
        if (!reason.equals(whyNotPlayBackward)) {
            whyNotPlayBackward = reason;
            Actions.disabledBecause(playBackward, () -> reason.orElse(""));
        }
    }

    public Action undo() { return undo; }
    public Action redo() { return redo; }
    public Action delete() { return delete; }

    /**
     * Adds a listener told the ids «Borrar» is about to remove, while they are still in the document (M6.3: the
     * deleted-block notice). The returned runnable removes it.
     */
    public Runnable addDeleteListener(Consumer<Set<ElementId>> listener) {
        deleteListeners.add(listener);
        return () -> deleteListeners.remove(listener);
    }
    /** The arrow-key moves of the selection by their catalog id ({@code edit.moveLeft}, {@code edit.moveLeftFar}, …). */
    public Map<String, Action> moveActions() { return moveActions; }
    public Action rotateClockwise() { return rotateClockwise; }
    public Action rotateCounterClockwise() { return rotateCounterClockwise; }
    public Action mirrorHorizontal() { return mirrorHorizontal; }
    public Action mirrorVertical() { return mirrorVertical; }
    public Action configure() { return configure; }
    public Action selectTool() { return selectTool; }
    public Action panTool() { return panTool; }
    /** «Zoom»: the zoom tool on every pane (a rectangle fills the pane, a click steps in, Alt/Mayús+click out). */
    public Action zoomTool() { return zoomTool; }
    public Action zoomIn() { return zoomIn; }
    public Action zoomOut() { return zoomOut; }
    public Action zoomReset() { return zoomReset; }
    /** «Ver todo el circuito»: the active pane zooms until the whole circuit fills it; an empty circuit stays put. */
    public Action zoomToFit() { return zoomToFit; }
    /** «Zoom a la selección»: the active pane zooms until the selection fills it; enabled while something is selected. */
    public Action zoomToSelection() { return zoomToSelection; }
    public Action centerView() { return centerView; }
    public Action start() { return start; }
    public Action pause() { return pause; }
    /** «Reiniciar» (M6.1-B): always enabled. */
    public Action restart() { return restart; }
    /** F5 (M6.1-B): pauses a running simulation and starts a paused one, like play/pause on a player. */
    public Action startOrPause() { return startOrPause; }
    /** «Reproducir hacia atrás»: enabled while the circuit's history keeps something earlier, or while it plays. */
    public Action playBackward() { return playBackward; }
    public Action step() { return step; }
    public Action newView() { return newView; }
    /** «Nueva pestaña vacía» (Ctrl+T), first in Ventana. */
    public Action newEmptyTab() { return newEmptyTab; }
    public Action about() { return about; }

    public Action reportProblem() { return reportProblem; }

    /**
     * The size of the fixed step (M6.1-B, spec §4.4): «Avanzar 100 t» and «Avanza la simulación 100 unidades de
     * tiempo», the number grouped like times («1 000»).
     */
    public void setStepUnits(long units) {
        if (units < 1) {
            throw new IllegalArgumentException("the step must be at least 1 time unit: " + units);
        }
        stepUnits = units;
        step.putValue(Action.NAME, Messages.format("action.stepBy", TimeAxis.format(units)));
        refreshStepTooltip.run();
    }

    public long stepUnits() {
        return stepUnits;
    }

    /**
     * Opens the Configure dialog for {@code component}; an accepted change becomes one undo step, with the tunnel
     * rename rules when a tunnel's name changes and a Constante's bits kept when only its format changes (the same
     * change as the inspector's).
     */
    public void configure(Component component) {
        ComponentType type = openDocument.registry().typeOf(component);
        if (type.parameters().isEmpty()) {
            return;
        }
        ConfigureDialog.show(activePane.get(), type, component, activePane.get()::scheme,
                        values -> PinJoinRefusal.of(openDocument, component.id(), values))
                .ifPresent(values -> TunnelNames.applyParameters(openDocument, component.id(), type,
                        ConstantFormatChange.keepingTheBits(type.id(), type.resolveParameters(component.parameters()),
                                type.resolveParameters(values))));
    }

    /** Stops following the shared document: the window showing these actions closed, the document may live on. */
    public void dispose() {
        openDocument.history().removeListener(historyListener);
    }

    public JMenuBar createMenuBar() {
        JMenuBar menuBar = new JMenuBar();
        JMenu file = tagged(new JMenu(Messages.text("menu.file")), MenuId.FILE);
        file.add(newDocument);
        file.add(open);
        file.add(save);
        file.add(saveAs);
        file.addSeparator();
        file.add(closeTab);
        file.add(closeWindow);
        file.add(exit);
        JMenu edit = tagged(new JMenu(Messages.text("menu.edit")), MenuId.EDIT);
        edit.add(undo);
        edit.add(redo);
        edit.addSeparator();
        // the order of the context menu (I13): «Etiqueta…» comes right after «Configurar…» (LabelFeatures); the canvas
        // keys (Supr, R, Mayús+R) shown, never bound: the canvas binding is the one that fires (I1)
        edit.add(configure);
        edit.add(TransformMenu.create(this));
        edit.add(new ShownAcceleratorItem(delete));
        // Ver, Herramientas and Lógica are laid out by their slots (MenuSlot): EditorView and the extensions fill them
        JMenu view = tagged(new JMenu(Messages.text("menu.view")), MenuId.VIEW);
        JMenu tools = tagged(new JMenu(Messages.text("menu.tools")), MenuId.TOOLS);
        JMenu simulation = tagged(new JMenu(Messages.text("menu.simulation")), MenuId.SIMULATION);
        simulation.add(start);
        simulation.add(pause);
        simulation.add(startOrPause);
        simulation.add(playBackward).putClientProperty(Actions.SEARCH_TERMS,
                Messages.text("action.playBackward.searchTerms"));
        simulation.add(restart);
        simulation.add(step);
        JMenu logic = tagged(new JMenu(Messages.text("menu.logic")), MenuId.LOGIC);
        JMenu windowMenu = tagged(new JMenu(Messages.text("menu.window")), MenuId.WINDOW);
        windowMenu.add(newEmptyTab);
        // people look for them as a new tab, a new window or a duplicate: the name now says «vista»
        JMenuItem newViewItem = windowMenu.add(newView);
        newViewItem.putClientProperty(Actions.SEARCH_TERMS, Messages.text("action.newWindow.searchTerms"));
        JMenuItem newWindowItem = windowMenu.add(newWindowWithCircuit);
        newWindowItem.putClientProperty(Actions.SEARCH_TERMS, Messages.text("action.newWindowWithCircuit.searchTerms"));
        windowMenu.add(moveGroup);
        windowMenu.add(foldGroup);
        windowMenu.addSeparator();
        windowMenu.add(nextTab);
        windowMenu.add(previousTab);
        windowMenu.add(closeTab);
        windowMenu.add(closeComponents);
        windowMenu.add(reopenClosedTab).putClientProperty(Actions.SEARCH_TERMS, Messages.text("reopen.searchTerms"));
        windowMenu.addSeparator();
        // «Dividir ▸» and «Siguiente panel» follow (SplitViewsFeatures)
        Menus.onOpen(windowMenu, this::refreshWindowActions);
        JMenu help = tagged(new JMenu(Messages.text("menu.help")), MenuId.HELP);
        help.add(about);
        help.add(reportProblem);
        menuBar.add(file);
        menuBar.add(edit);
        menuBar.add(view);
        menuBar.add(tools);
        menuBar.add(simulation);
        menuBar.add(logic);
        menuBar.add(windowMenu);
        menuBar.add(help);
        return menuBar;
    }

    /** Marks {@code menu} with its {@link MenuId} so {@code EditorView.menu(id)} can find it. */
    private static JMenu tagged(JMenu menu, MenuId id) {
        menu.putClientProperty(MenuId.class, id);
        return menu;
    }

    public JComboBox<Double> createSpeedSelector() {
        Runnable[] follow = new Runnable[1];
        JComboBox<Double> selector = new JComboBox<>(SPEEDS.toArray(Double[]::new)) {
            @Override
            public void addNotify() {
                super.addNotify();
                openDocument.removeSpeedListener(follow[0]);
                openDocument.addSpeedListener(follow[0]);
            }

            @Override
            public void removeNotify() {
                openDocument.removeSpeedListener(follow[0]);
                super.removeNotify();
            }

            @Override
            public java.awt.Dimension getMaximumSize() {
                return getPreferredSize(); // a toolbar would otherwise stretch it over all the free width
            }
        };
        selector.setSelectedItem(openDocument.simulationSpeed());
        selector.setToolTipText(Messages.text("toolbar.speedTip"));
        selector.setRenderer(TextRenderers.of(
                (value, index) -> value instanceof Double speed ? speedLabel(speed, index < 0) : ""));
        selector.addActionListener(event -> openDocument.setSpeed((Double) selector.getSelectedItem()));
        // An undo or a redo changes the speed: the selector shows it (the action listener finds it already set).
        follow[0] = () -> selector.setSelectedItem(openDocument.simulationSpeed());
        openDocument.addSpeedListener(follow[0]); // from now on, not only once shown (removeNotify lets go of it)
        return selector;
    }

    /** «×10» in the open list and «Velocidad ×10» when closed; the infinite speed reads «Máxima». */
    private static String speedLabel(Double speed, boolean closed) {
        if (speed.isInfinite()) {
            return Messages.text(closed ? "speed.maximumClosed" : "speed.maximum");
        }
        return Messages.format(closed ? "speed.closed" : "speed.label", speed);
    }

    /**
     * «Deshacer agregar», or «Deshacer agregar (en Ram)» for a step made inside a component (spec §10.4), whichever tab
     * shows the item: the text says where the step goes back before the view goes there.
     */
    private static String stepName(Command command, String namedKey, String insideKey) {
        String name = Messages.commandName(command.description());
        return OpenDocument.insideEditOf(command)
                .map(inside -> Messages.format(insideKey, name, inside.placeName()))
                .orElseGet(() -> Messages.format(namedKey, name));
    }

    /**
     * Deshacer (Ctrl+Z, the button, the menu): while a tool of the window draws between clicks it drops that tool's last
     * step (a continuous wire's last corner) and never undoes an earlier change; otherwise the history's step.
     */
    private void undoStep() {
        CircuitCanvas pane = activePane.get();
        if (pane != null && pane.dropLastToolStep()) {
            return;
        }
        stepSource.ifPresentOrElse(StepSource::undo, steps::undo);
    }

    /** Rehacer: the installed step source's step, or the history's. */
    private void redoStep() {
        stepSource.ifPresentOrElse(StepSource::redo, steps::redo);
    }

    /** True while a tool of the active pane's window draws between clicks (a continuous wire's path). */
    private boolean drawsBetweenClicks() {
        CircuitCanvas pane = activePane.get();
        return pane != null && pane.drawsBetweenClicks();
    }

    /**
     * «Nueva vista de «X»» and its other-window twin: X is what this view shows, the machine's or component's name
     * inside one, the circuit's otherwise, cut with «…» when long.
     */
    private void refreshNewViewNames() {
        String shown = openDocument.isBody() ? openDocument.definitionName() : openDocument.circuitName();
        String cut = shown.length() <= NEW_VIEW_NAME_LIMIT ? shown
                : shown.substring(0, NEW_VIEW_NAME_LIMIT - 1).stripTrailing() + "…";
        newView.putValue(Action.NAME, Messages.format("action.newWindow", cut));
        newWindowWithCircuit.putValue(Action.NAME, Messages.format("action.newWindowWithCircuit", cut));
    }

    public void refresh() {
        refreshNewViewNames();
        save.setEnabled(openDocument.canSave());
        boolean dropsACorner = drawsBetweenClicks();
        stepSource.ifPresentOrElse(source -> refreshSteps(source, dropsACorner),
                () -> refreshHistorySteps(dropsACorner));
        Set<ElementId> selected = selection.ids();
        // while a path is drawn the keys that act on the selection do nothing
        boolean actsOnSelection = !selected.isEmpty() && !dropsACorner;
        delete.setEnabled(contentDeletion.map(ContentDeletion::canDelete).orElse(actsOnSelection));
        rotateClockwise.setEnabled(actsOnSelection);
        rotateCounterClockwise.setEnabled(actsOnSelection);
        boolean mirrors = actsOnSelection && mirrorRefusal().isEmpty();
        mirrorHorizontal.setEnabled(mirrors);
        mirrorVertical.setEnabled(mirrors);
        moveActions.values().forEach(move -> move.setEnabled(actsOnSelection));
        zoomToSelection.setEnabled(contentZoom.map(ContentZoom::hasSelection).orElse(!selected.isEmpty()));
        configure.setEnabled(singleConfigurable().isPresent());
    }

    /** Deshacer and Rehacer as the circuit's history says, naming the step and where it was made. */
    private void refreshHistorySteps(boolean dropsACorner) {
        History history = openDocument.history();
        undo.setEnabled(dropsACorner || history.canUndo());
        // while a wire is drawn Deshacer drops its last corner, not the history's step its name would announce
        undo.putValue(Action.NAME, dropsACorner ? Messages.text("action.undo") : history.undoCommand()
                .map(command -> stepName(command, "action.undoNamed", "action.undoInside"))
                .orElse(Messages.text("action.undo")));
        // an older step must not come back under the path being drawn, as Deshacer never undoes one then
        redo.setEnabled(!dropsACorner && history.canRedo());
        redo.putValue(Action.NAME, history.redoCommand()
                .map(command -> stepName(command, "action.redoNamed", "action.redoInside"))
                .orElse(Messages.text("action.redo")));
    }

    /** Deshacer and Rehacer as {@code source} says: its names, and its reasons as tooltips while disabled. */
    private void refreshSteps(StepSource source, boolean dropsACorner) {
        boolean canUndo = source.canUndo();
        undo.setEnabled(dropsACorner || canUndo);
        undo.putValue(Action.NAME, dropsACorner ? Messages.text("action.undo")
                : source.undoName().orElse(Messages.text("action.undo")));
        undo.putValue(Action.SHORT_DESCRIPTION, dropsACorner || canUndo ? usualUndoDescription
                : descriptionOr(source.cannotUndoReason(), usualUndoDescription));
        boolean canRedo = !dropsACorner && source.canRedo();
        redo.setEnabled(canRedo);
        redo.putValue(Action.NAME, source.redoName().orElse(Messages.text("action.redo")));
        redo.putValue(Action.SHORT_DESCRIPTION, canRedo ? usualRedoDescription
                : descriptionOr(source.cannotRedoReason(), usualRedoDescription));
    }

    private static Object descriptionOr(Optional<String> reason, Object usual) {
        return reason.isPresent() ? reason.get() : usual;
    }

    /**
     * The zoom actions («Acercar», «Alejar», «Zoom 100 %», «Ver todo el circuito», «Zoom a la selección», «Centrar
     * circuito») act on {@code content} instead of the active pane until the returned runnable runs: the view shows
     * it in place of its circuit panes (a machine's diagram).
     */
    public Runnable zoomContentInstead(ContentZoom content) {
        Optional<ContentZoom> zoomed = Optional.of(Objects.requireNonNull(content, "content"));
        contentZoom = zoomed;
        refresh();
        return () -> stopZoomingContentInstead(zoomed);
    }

    private void stopZoomingContentInstead(Optional<ContentZoom> zoomed) {
        if (contentZoom.equals(zoomed)) {
            contentZoom = Optional.empty();
            refresh();
        }
    }

    /**
     * «Borrar» deletes from {@code content} instead of the circuit's selection, and is enabled as {@code content}
     * says at each {@link #refresh()}, until the returned runnable runs (a machine's diagram).
     */
    public Runnable deleteContentInstead(ContentDeletion content) {
        Optional<ContentDeletion> deleting = Optional.of(Objects.requireNonNull(content, "content"));
        contentDeletion = deleting;
        refresh();
        return () -> stopDeletingContentInstead(deleting);
    }

    private void stopDeletingContentInstead(Optional<ContentDeletion> deleting) {
        if (contentDeletion.equals(deleting)) {
            contentDeletion = Optional.empty();
            refresh();
        }
    }

    /** The content the zoom actions act on now, when the view shows one instead of its panes. */
    public Optional<ContentZoom> contentZoom() {
        return contentZoom;
    }

    private void zoom(Consumer<ContentZoom> onContent, Consumer<CircuitCanvas> onPane) {
        contentZoom.ifPresentOrElse(onContent, () -> onPane.accept(activePane.get()));
    }

    /**
     * Follows the simulation: the toolbar's ◀ ⏸ ▶ mark the one that applies (a selector: always one, and each stays
     * enabled, a click on the marked one changes nothing), «Reproducir hacia atrás» is enabled while the history keeps
     * something earlier or while it plays, and «Avanzar N t» only while paused.
     */
    public void refreshSimulationButtons(boolean running) {
        boolean playingBackward = openDocument.playingBackward();
        step.setEnabled(!running);
        refreshPlayBackward(playingBackward);
        if (playingBackward) {
            markTransport(playBackward);
        } else {
            markTransport(running ? start : pause);
        }
    }

    /**
     * The tooltip of an action on the selection: its text with its canvas key, and while disabled why (nothing is
     * selected, or a wire is being drawn, when the keys on the selection do nothing).
     */
    private void explainSelectionAction(Action action, String tooltipKey) {
        AcceleratorTooltip.install(action, () -> Messages.text(tooltipKey));
        Actions.disabledBecause(action, () -> Messages.text(drawsBetweenClicks() ? "reason.finishTheWire"
                : "reason.needsSelection"));
    }

    /** {@link #explainSelectionAction} whose reason, with a selection, is the part that cannot be mirrored. */
    private void explainMirrorAction(Action action, String tooltipKey) {
        AcceleratorTooltip.install(action, () -> Messages.text(tooltipKey));
        Actions.disabledBecause(action, this::whyNotMirror);
    }

    private String whyNotMirror() {
        if (drawsBetweenClicks()) {
            return Messages.text("reason.finishTheWire");
        }
        return selection.ids().isEmpty() ? Messages.text("reason.needsSelection") : mirrorRefusal().orElse("");
    }

    private void deleteSelection() {
        if (contentDeletion.isPresent()) {
            contentDeletion.get().delete();
            return;
        }
        Set<ElementId> selected = selection.effectiveIds();
        if (!selected.isEmpty()) {
            deleteListeners.forEach(listener -> listener.accept(selected));
            openDocument.execute(new RemoveElementsCommand(selected, openDocument.registry(),
                    ProbeNames::defaultName));
        }
    }

    private void addMoveActions(String id, String nameKey, int unitX, int unitY) {
        moveActions.put(id, Actions.of(Messages.text(nameKey), null, () -> nudgeSelection(unitX, unitY)));
    }

    private void addFarMoveActions() {
        addMoveActions("edit.moveLeftFar", "action.moveLeftFar", -FAR_NUDGE, 0);
        addMoveActions("edit.moveRightFar", "action.moveRightFar", FAR_NUDGE, 0);
        addMoveActions("edit.moveUpFar", "action.moveUpFar", 0, -FAR_NUDGE);
        addMoveActions("edit.moveDownFar", "action.moveDownFar", 0, FAR_NUDGE);
    }

    /**
     * Moves the selection as a drag of the select tool would (same expanded ids; the wires follow by the follow mode,
     * M6.7), except that a run of these moves is one undo step. Nothing happens while the select tool is not the active tool or is in the middle
     * of a gesture (a drag, a wire, a rubber band).
     */
    private void nudgeSelection(int deltaX, int deltaY) {
        CircuitCanvas pane = activePane.get();
        if (selection.isEmpty() || !(pane.tool() instanceof SelectTool select) || !select.isIdle()) {
            return;
        }
        pane.selectionMoves().nudge(openDocument, selection, selection.effectiveIds(), deltaX, deltaY);
    }

    private void zoomToCircuit() {
        CircuitCanvas pane = activePane.get();
        CircuitBounds.of(openDocument.document(), openDocument.registry()).ifPresent(pane::zoomToFit);
    }

    private void zoomToSelected() {
        if (contentZoom.isPresent()) {
            contentZoom.get().zoomToSelection();
            return;
        }
        CircuitCanvas pane = activePane.get();
        List<DocumentElement> selected = selection.ids().stream()
                .map(id -> openDocument.document().element(id))
                .flatMap(Optional::stream)
                .toList();
        DrawnBounds.of(selected, openDocument.registry()).ifPresent(pane::zoomToFit);
    }

    private void rotateSelection(boolean clockwise) {
        Set<ElementId> selected = selection.effectiveIds();
        RotateElementsCommand rotate = new RotateElementsCommand(selected, clockwise, openDocument.registry());
        if (rotate.changes(openDocument.document())) {
            openDocument.execute(rotate);
        }
    }

    private void mirrorSelection(MirrorElementsCommand.Direction direction) {
        if (mirrorRefusal().isPresent()) {
            return;
        }
        MirrorElementsCommand mirror = new MirrorElementsCommand(selection.effectiveIds(), direction,
                openDocument.registry());
        if (mirror.changes(openDocument.document())) {
            openDocument.execute(mirror);
        }
    }

    /** Why the selection cannot be mirrored (it holds a screen, a table…): the part named, empty when it can. */
    private Optional<String> mirrorRefusal() {
        return MirrorRules.reason(selection.effectiveIds().stream()
                .map(id -> openDocument.document().component(id))
                .flatMap(Optional::stream)
                .toList());
    }

    private List<Component> selectedComponents() {
        return selection.ids().stream()
                .map(id -> openDocument.document().component(id))
                .flatMap(Optional::stream)
                .toList();
    }

    private Optional<Component> singleConfigurable() {
        List<Component> components = selectedComponents();
        if (components.size() != 1 || selection.ids().size() != 1) {
            return Optional.empty();
        }
        Component component = components.get(0);
        return openDocument.registry().typeOf(component).parameters().isEmpty()
                ? Optional.empty() : Optional.of(component);
    }

    private KeyStroke shortcut(int keyCode, int extraModifiers) {
        return KeyStroke.getKeyStroke(keyCode, menuMask | extraModifiers);
    }
}
