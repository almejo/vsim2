package cl.almejo.vsim.ui.problems;

import cl.almejo.vsim.core.command.HistoryListener;
import cl.almejo.vsim.core.command.SetInstanceMemoryContentsCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.MultiBitLayout;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.DocumentListener;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.library.PieceMemories;
import cl.almejo.vsim.core.netlist.Net;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.simulation.ConnectivityProblem;
import cl.almejo.vsim.core.simulation.InstancePath;
import cl.almejo.vsim.core.simulation.LinkedFileProblem;
import cl.almejo.vsim.core.simulation.ListedProblems;
import cl.almejo.vsim.core.simulation.MachineProblem;
import cl.almejo.vsim.core.simulation.Problem;
import cl.almejo.vsim.core.simulation.ShortCircuit;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.simulation.TunnelProblem;
import cl.almejo.vsim.core.simulation.WidthMismatch;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.actions.AcceleratorTooltip;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.actions.ShownAcceleratorItem;
import cl.almejo.vsim.ui.app.Animations;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.BusValueText;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.canvas.ConnectionPoints;
import cl.almejo.vsim.ui.canvas.MultiBitCells;
import cl.almejo.vsim.ui.canvas.MultiBitReadout;
import cl.almejo.vsim.ui.canvas.PartFormats;
import cl.almejo.vsim.ui.canvas.TopLevelNets;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.StatusBar;
import cl.almejo.vsim.ui.shortcuts.ShortcutCatalog;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.InspectorPanel;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.Menus;
import cl.almejo.vsim.ui.window.SeePiece;
import cl.almejo.vsim.ui.window.panes.EveryPane;

import javax.swing.AbstractAction;
import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.KeyStroke;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import java.awt.event.ActionEvent;
import java.awt.geom.Point2D;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Short-circuit navigation of one editor window (spec §6.12): F8 / Shift+F8, the status bar warning and its click,
 * the Problems tab, the driver tooltip, the pulse of shorted wires and the "pause on short circuit" option.
 * <p>
 * Only snapshots of the current netlist ({@code token == openDocument.netlistToken()}) are shown; a stale snapshot
 * is ignored. {@link SimulationSnapshot#EMPTY} always applies: it is the reset.
 */
public final class ProblemsController {

    private static final KeyStroke NEXT_KEY = ShortcutCatalog.defaultStroke("view.nextProblem");
    private static final KeyStroke PREVIOUS_KEY = ShortcutCatalog.defaultStroke("view.previousProblem");

    private final OpenDocument openDocument;
    /**
     * The circuit whose problems are listed: the view's own document, or the circuit of a component tab (every tab of
     * a circuit lists the same problems, spec §6.7).
     */
    private final OpenDocument circuit;
    private final EditorView view;
    private final StatusBar statusBar;
    private static final String FIND_PREVIOUS_ID = "edit.findPrevious";
    private final JMenu editMenu;
    /** The separators before and after the two problem items of Editar. */
    private final JPopupMenu.Separator separatorBefore = new JPopupMenu.Separator();
    private final JPopupMenu.Separator separatorAfter = new JPopupMenu.Separator();
    private final JMenu simulationMenu;
    private final NetBlink blink;
    private final ShortCircuitPulse pulse;
    private final ConnectivityOverlay connectivityOverlay;
    private final ProblemNavigator navigator;
    private final ProblemsPanel panel;
    private final Action nextProblem;
    private final Action previousProblem;
    private final Action pauseOnShortCircuit;
    private final JMenuItem nextItem;
    private final JMenuItem previousItem;
    private final JCheckBoxMenuItem pauseItem;
    private final MenuListener pauseListener;
    private final Consumer<SimulationSnapshot> snapshotListener = this::showSnapshot;
    private final DocumentListener structureListener = (document, change) -> refreshStructure();
    private final HistoryListener historyListener = history -> refreshStructure();
    /** Stops following «Animaciones» (when it changes the pulse starts or stops at once, with the shorts shown). */
    private final Runnable stopFollowingAnimations;
    private final Runnable removeFromPanes;
    private SimulationSnapshot snapshot = SimulationSnapshot.EMPTY;
    private int libraryProblemCount;
    private boolean disposed;
    private final ConnectionPoints connectionPoints;
    /** While any of these holds, a wire has no balloon: the signal card replaces it («Resaltar la red al pasar»). */
    private final List<Predicate<CircuitCanvas>> wireBalloonVetoes = new CopyOnWriteArrayList<>();
    /** Asked first to show a problem in a place of its own (a state machine's tab); true when one showed it. */
    private final List<Predicate<Problem>> problemShowers = new CopyOnWriteArrayList<>();
    /** The problems F8 / Mayús+F8 walk in this view: every one, or a machine's in its tab. */
    private Predicate<Problem> walked = problem -> true;

    public ProblemsController(EditorView view) {
        this.openDocument = view.openDocument();
        this.circuit = openDocument.circuit();
        this.view = view;
        this.connectionPoints = new ConnectionPoints(openDocument.registry());
        this.statusBar = view.statusBar();
        Runnable repaintPanes = EveryPane.repaint(view);
        this.blink = new NetBlink(() -> view.canvas().scheme(), repaintPanes,
                () -> Animations.enabled(view.services().preferences()));
        this.pulse = new ShortCircuitPulse(() -> view.canvas().highlights(), repaintPanes, System::nanoTime,
                () -> Animations.enabled(view.services().preferences()));
        this.connectivityOverlay = new ConnectivityOverlay(openDocument, () -> view.canvas().scheme(),
                this::linkedFileProblems);
        this.navigator = new ProblemNavigator(view::canvas, blink, this::showElsewhere);
        this.panel = new ProblemsPanel(this::describe, navigator::navigateTo, this::quickActionsOf);

        nextProblem = problemStepAction("action.nextProblem", "tooltip.nextProblem", navigator::next);
        previousProblem = problemStepAction("action.previousProblem", "tooltip.previousProblem",
                navigator::previous);
        pauseOnShortCircuit = pauseOnShortCircuitAction();

        removeFromPanes = view.forEachPane(this::installOn);
        statusBar.onShortCircuitsClicked(() -> {
            if (!disposed) {
                navigator.next();
            }
        }, () -> AcceleratorTooltip.keyName(nextProblem));
        view.inspector().addTab(InspectorPanel.PROBLEMS, Messages.text("problems.tab"), InspectorPanel.PROBLEMS_ICON,
                panel);
        view.inspector().showShortcut(InspectorPanel.PROBLEMS, view.inspectorToggleAction(InspectorPanel.PROBLEMS));

        editMenu = view.menu(MenuId.EDIT);
        nextItem = new ShownAcceleratorItem(nextProblem); // F8 shown, the canvas binding fires it
        previousItem = new ShownAcceleratorItem(previousProblem);
        placeMenuItems();
        simulationMenu = view.menu(MenuId.SIMULATION);
        simulationMenu.addSeparator();
        pauseItem = new JCheckBoxMenuItem(pauseOnShortCircuit);
        simulationMenu.add(pauseItem);
        pauseListener = pauseMenuListener();
        simulationMenu.addMenuListener(pauseListener);
        this.stopFollowingAnimations = Animations.onChange(view.services().preferences(), this::refreshPulse);
        openDocument.document().addListener(structureListener);
        if (circuit != openDocument) {
            circuit.document().addListener(structureListener);
        }
        // pieces that took a new pin elsewhere are known once the inside edit is applied, after its document change
        circuit.history().addListener(historyListener);
        showSnapshot(SimulationSnapshot.EMPTY);
    }

    /** «Siguiente problema» or «Anterior problema»: off while there is none, with its key in the tooltip. */
    private Action problemStepAction(String nameKey, String tooltipKey, Runnable step) {
        Action action = Actions.of(Messages.text(nameKey), step);
        AcceleratorTooltip.install(action, () -> Messages.text(tooltipKey));
        Actions.disabledBecause(action, () -> Messages.text("reason.noProblems"));
        return action;
    }

    private Action pauseOnShortCircuitAction() {
        Action action = new AbstractAction(Messages.text("action.pauseOnShortCircuit")) {
            @Override
            public void actionPerformed(ActionEvent event) {
                boolean enabled = event.getSource() instanceof AbstractButton button ? button.isSelected()
                        : !openDocument.pauseOnShortCircuit();
                openDocument.setPauseOnShortCircuit(enabled);
                putValue(Action.SELECTED_KEY, enabled);
            }
        };
        action.putValue(Action.SELECTED_KEY, openDocument.pauseOnShortCircuit());
        return action;
    }

    private MenuListener pauseMenuListener() {
        return new MenuListener() {
                @Override
                public void menuSelected(MenuEvent event) {
                    // Another window of the same document may have changed the option.
                    pauseOnShortCircuit.putValue(Action.SELECTED_KEY, openDocument.pauseOnShortCircuit());
                }

                @Override
                public void menuDeselected(MenuEvent event) {
                }

                @Override
                public void menuCanceled(MenuEvent event) {
                }
        };
    }

    /**
     * A problem in words: the view's own memory and library warnings with its own document, the circuit's problems
     * with the circuit (a component tab names them by their route from the circuit).
     */
    private String describe(Problem problem) {
        OpenDocument named = isOwn(problem) ? openDocument : circuit;
        return ProblemText.describe(problem, named.document(), named.registry());
    }

    /** The problems this view finds itself (linked memory files, outdated pieces), about its own document. */
    private boolean isOwn(Problem problem) {
        return openDocument.outdatedPieces().contains(problem) || openDocument.linkedFileProblems().contains(problem);
    }

    /**
     * Shows {@code problem} in the tab where its part is, when that is not this canvas (spec §6.7): from the circuit's
     * tab a problem inside a component enters that component with the instance of its route and selects the part;
     * from a component tab every problem of the circuit goes to its place. False when this canvas shows it (also
     * outside a real window, where there are no other tabs: the circuit's canvas then selects the piece on it).
     */
    private boolean showElsewhere(Problem problem) {
        if (isOwn(problem)) {
            return false;
        }
        if (problemShowers.stream().anyMatch(shower -> shower.test(problem))) {
            return true;
        }
        Optional<String> focus = ProblemPlaces.focusOf(problem, circuit.document());
        boolean inside = focus.filter(InstancePath::isNested).isPresent();
        if (!openDocument.isBody() && !inside) {
            return false;
        }
        return focus.map(id -> SeePiece.show(view.windowCommands(), circuit, id)).orElse(false);
    }

    /**
     * The glow, the blink, the tooltips and F8 / Shift+F8 in {@code pane}; the snapshots of the active pane only are
     * shown (every pane shows the same document and simulation). Returns what undoes it.
     */
    private Runnable installOn(CircuitCanvas pane) {
        Consumer<SimulationSnapshot> paneSnapshots = latest -> {
            if (pane == view.canvas()) {
                snapshotListener.accept(latest);
            }
        };
        pane.addOverlay(pulse);
        pane.addOverlay(blink);
        pane.addOverlay(connectivityOverlay);
        pane.setToolTipProvider(gridPoint -> tooltipAt(pane, gridPoint));
        pane.addSnapshotListener(paneSnapshots);
        pane.bindKey(NEXT_KEY, "nextProblem", nextProblem);
        pane.bindKey(PREVIOUS_KEY, "previousProblem", previousProblem);
        return () -> uninstallFrom(pane, paneSnapshots);
    }

    private void uninstallFrom(CircuitCanvas pane, Consumer<SimulationSnapshot> paneSnapshots) {
        pane.removeSnapshotListener(paneSnapshots);
        pane.removeOverlay(pulse);
        pane.removeOverlay(blink);
        pane.removeOverlay(connectivityOverlay);
        pane.clearToolTipProvider();
        pane.unbindKey(NEXT_KEY, "nextProblem");
        pane.unbindKey(PREVIOUS_KEY, "previousProblem");
    }

    /** Called with every new displayed snapshot; the parts only rebuild when their problems change. */
    public void showSnapshot(SimulationSnapshot latest) {
        boolean current = latest.equals(SimulationSnapshot.EMPTY) || latest.token() == openDocument.netlistToken();
        if (disposed || !current) {
            return;
        }
        snapshot = latest;
        refreshProblems();
        pulse.showSnapshot(latest);
        statusBar.showProblems(latest.shortCircuits().size(), latest.widthMismatches().size(),
                tunnelErrorCount(latest));
    }

    /** Refreshes structural warnings even while the simulation is paused or its snapshot is still stale. */
    private void refreshStructure() {
        if (disposed) {
            return;
        }
        if (snapshot.token() != openDocument.netlistToken()) {
            snapshot = SimulationSnapshot.EMPTY;
        }
        refreshProblems();
        EveryPane.repaint(view).run();
    }

    /**
     * Lists the circuit's rows ({@link ListedProblems}, which the AI reads too), with this view's own library and
     * linked-file reports: a component tab lists its own document's.
     */
    private void refreshProblems() {
        ListedProblems.Sources sources = circuit.problemSources(listedSnapshot())
                .withReports(openDocument.outdatedPieces(), openDocument.linkedFileProblems());
        List<Problem> problems = ListedProblems.of(circuit.document(), circuit.registry(), sources);
        SimulationSnapshot combined = new SimulationSnapshot(snapshot.revision(), openDocument.netlistToken(),
                snapshot.time(), snapshot.running(), snapshot.netValues(), snapshot.componentStates(), problems,
                snapshot.failure());
        navigator.showSnapshot(combined);
        panel.showSnapshot(combined);
        showBadge(countsOf(problems, libraryProblemCount));
        boolean anyProblem = problems.stream().anyMatch(walked);
        nextProblem.setEnabled(anyProblem);
        previousProblem.setEnabled(anyProblem);
    }

    /**
     * The snapshot whose problems are listed: the one shown, or in a component tab the circuit's latest (the canvas
     * shows the context instance's part of it), while it belongs to the circuit's current netlist.
     */
    private SimulationSnapshot listedSnapshot() {
        if (circuit == openDocument) {
            return snapshot;
        }
        SimulationSnapshot latest = circuit.latestSnapshot();
        return latest.token() == circuit.netlistToken() ? latest : SimulationSnapshot.EMPTY;
    }

    /**
     * What the Problemas list offers on a right click on {@code problem}: forgetting a piece's own contents that do
     * not apply, or going back to the component's (and its linked file), one undo step.
     */
    private List<Action> quickActionsOf(Problem problem) {
        if (!(problem instanceof ConnectivityProblem connectivity)) {
            return List.of();
        }
        String key = switch (connectivity.cause()) {
            case OWN_CONTENTS_FOR_NOTHING -> "problem.ownContents.forget";
            case OWN_CONTENTS_OVER_LINK -> "memory.piece.backToComponent";
            default -> "";
        };
        if (key.isEmpty()) {
            return List.of();
        }
        PieceMemories.Place place = new PieceMemories.Place(
                new ElementId(InstancePath.segments(connectivity.elementId()).getFirst()),
                connectivity.netId().substring(ConnectivityProblem.OWN_CONTENTS_PREFIX.length()));
        return List.of(Actions.of(Messages.text(key),
                () -> circuit.execute(SetInstanceMemoryContentsCommand.clear(place))));
    }

    /**
     * Lists the pieces that use an older version than the library's and would break if updated (what
     * {@code OutdatedPieceChecks} found); replaces the previous list. Kept by the document, which every view of it
     * and the AI read; each view still lists it at once.
     */
    public void showOutdatedPieces(List<ConnectivityProblem> pieces) {
        if (disposed) {
            return;
        }
        openDocument.reportOutdatedPieces(pieces);
        refreshStructure();
    }

    /**
     * Lists the linked memory files that are missing or unreadable (what the document's {@code LinkedMemoryWatcher}
     * found); replaces the previous list. Kept by the document, as {@link #showOutdatedPieces}.
     */
    public void showLinkedFileProblems(List<LinkedFileProblem> found) {
        if (disposed) {
            return;
        }
        openDocument.reportLinkedFileProblems(found);
        refreshStructure();
    }

    /** The reported linked-file problems that are still true of the view's document. */
    List<LinkedFileProblem> linkedFileProblems() {
        return openDocument.linkedFileProblems();
    }

    /** The tunnel problems that are errors (the warnings show only in the Problems tab, like display warnings). */
    private static int tunnelErrorCount(SimulationSnapshot snapshot) {
        return (int) snapshot.problems().stream()
                .filter(problem -> problem instanceof TunnelProblem tunnel && !tunnel.isWarning())
                .count();
    }

    /**
     * Shows the component library's load problems in the Problems tab (texts already localized); only
     * {@code fileCount} of them count as files in the header.
     */
    public void showLibraryProblems(List<String> descriptions, int fileCount) {
        if (!disposed) {
            panel.showLibraryProblems(descriptions, fileCount);
            libraryProblemCount = descriptions.size();
            showBadge(problemCounts());
        }
    }

    /** What the Problemas list holds, split the way the strip's badge and the circuit card count it. */
    public record Counts(int errors, int warnings) {
    }

    /** The listed problems (and the library's) as errors and warnings: what the badge and the circuit card show. */
    public Counts problemCounts() {
        return countsOf(navigator.problems(), libraryProblemCount);
    }

    /**
     * Errors are the short circuits, the width mismatches, the tunnel errors (what the status bar alarms about) and
     * the state machines' errors; everything else the list holds is a warning: display, tunnel and machine warnings,
     * outdated pieces, linked-file problems and the library files that did not load.
     */
    static Counts countsOf(List<Problem> problems, int libraryProblems) {
        int errors = 0;
        int warnings = libraryProblems;
        for (Problem problem : problems) {
            boolean isError = problem instanceof ShortCircuit || problem instanceof WidthMismatch
                    || problem instanceof TunnelProblem tunnel && !tunnel.isWarning()
                    || problem instanceof MachineProblem machine && !machine.isWarning();
            if (isError) {
                errors++;
            } else {
                warnings++;
            }
        }
        return new Counts(errors, warnings);
    }

    /** Red with errors (their count), else amber with the warnings', none when there is nothing: also panel closed. */
    private void showBadge(Counts counts) {
        boolean errors = counts.errors() > 0;
        view.inspector().setBadge(InspectorPanel.PROBLEMS, errors ? counts.errors() : counts.warnings(),
                errors ? InspectorPanel.Badge.ERROR : InspectorPanel.Badge.WARNING);
        view.labelFeatures().properties().setProblems(counts.errors(), counts.warnings());
    }

    /**
     * Lets {@code shower} show the problems it knows where (a state machine's in its tab) before this view looks for
     * their place: on F8, Mayús+F8 and a click in the list, it answers true when it showed one. Returns its removal.
     */
    public Runnable addProblemShower(Predicate<Problem> shower) {
        problemShowers.add(Objects.requireNonNull(shower, "shower"));
        return () -> problemShowers.remove(shower);
    }

    /**
     * Makes F8 / Mayús+F8 walk only the problems {@code scope} holds for (a machine's tab walks that machine's); the
     * list still shows every one. Returns what walks them all again.
     */
    public Runnable walkOnly(Predicate<Problem> scope) {
        Objects.requireNonNull(scope, "scope");
        walked = scope;
        navigator.walkOnly(scope);
        refreshStructure();
        return () -> {
            walked = problem -> true;
            navigator.walkOnly(problem -> true);
            refreshStructure();
        };
    }

    /** The heading of the library section of the Problems tab. */
    public String libraryProblemsHeader() {
        return panel.libraryHeader().getText();
    }

    public List<String> libraryProblems() {
        return panel.libraryProblemTexts();
    }

    public Action nextProblem() {
        return nextProblem;
    }

    public Action previousProblem() {
        return previousProblem;
    }

    public ProblemNavigator navigator() {
        return navigator;
    }

    ProblemsPanel panel() {
        return panel;
    }

    NetBlink blink() {
        return blink;
    }

    private void refreshPulse() {
        pulse.refresh();
    }

    ShortCircuitPulse pulse() {
        return pulse;
    }

    /**
     * Stops the timers and removes what this controller registered on the canvas and the menus. The Problems tab and
     * the status bar click stay (neither can be unregistered) but do nothing any more.
     */
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        openDocument.document().removeListener(structureListener);
        circuit.document().removeListener(structureListener);
        circuit.history().removeListener(historyListener);
        blink.dispose();
        stopFollowingAnimations.run();
        pulse.dispose();
        removeFromPanes.run();
        menuEntries().forEach(editMenu::remove);
        simulationMenu.remove(pauseItem);
        simulationMenu.removeMenuListener(pauseListener);
    }

    /**
     * Editar ▸ «Siguiente problema» (F8) and «Problema anterior» (Mayús+F8), a group of their own right after «Buscar
     * anterior» (since 0.9; they were in Ver), else at the end of the menu. The view calls it again once its
     * extensions are in, since the find items arrive with an extension.
     */
    public void placeMenuItems() {
        menuEntries().forEach(editMenu::remove);
        Action findPrevious = view.shortcutActions().get(FIND_PREVIOUS_ID);
        int index = findPrevious == null ? -1 : Menus.indexOf(editMenu, findPrevious);
        if (index < 0) {
            editMenu.add(separatorBefore);
            editMenu.add(nextItem);
            editMenu.add(previousItem);
            return;
        }
        editMenu.add(separatorBefore, ++index);
        editMenu.add(nextItem, ++index);
        editMenu.add(previousItem, ++index);
        index++;
        if (index < editMenu.getMenuComponentCount()
                && !(editMenu.getMenuComponent(index) instanceof JPopupMenu.Separator)) {
            editMenu.add(separatorAfter, index);
        }
    }

    private List<java.awt.Component> menuEntries() {
        return List.of(separatorBefore, nextItem, previousItem, separatorAfter);
    }

    /**
     * A pin within {@link ConnectionPoints#PIN_RADIUS} of {@code gridPoint} comes first (M6.1-E): its name, bit, width
     * and value, then the short circuit or width mismatch of its net. Else, when the snapshot matches the current
     * netlist: for the wire under it, the drivers of its short circuit, else the pins of its width mismatch, else the
     * value of its bus; for a 7-segment display showing «–», why. Problems are looked up under the
     * id the engine reports them with: a top-level net joined to another through a template uses the merged net's root
     * id ({@link TopLevelNets}); a net whose own pins disagree falls back to the netlist's mismatch flag and its pins.
     */
    private Optional<String> tooltipAt(CircuitCanvas canvas, Point2D gridPoint) {
        CircuitDocument document = openDocument.document();
        boolean current = snapshot.token() == openDocument.netlistToken();
        Optional<ConnectionPoints.PinHit> pin = connectionPoints.pinNear(document, gridPoint);
        if (pin.isPresent()) {
            return Optional.of(pinTooltip(canvas, document, pin.get(), current));
        }
        Optional<DocumentElement> hit = canvas.hitTester().elementAt(document, gridPoint);
        if (hit.isPresent() && hit.get() instanceof Component component
                && MultiBitLayout.isMultiBit(openDocument.registry().typeOf(component))) {
            return multiBitTooltip(component, gridPoint, current);
        }
        if (!current) {
            return Optional.empty();
        }
        if (hit.isPresent() && hit.get() instanceof Wire wire) {
            if (wireBalloonVetoed(canvas)) {
                return Optional.empty();
            }
            return openDocument.netlist().netForWire(wire.id()).flatMap(net -> wireTooltip(canvas, document, net));
        }
        if (hit.isPresent() && hit.get() instanceof Component component) {
            return displayTooltip(component);
        }
        return Optional.empty();
    }

    /**
     * Adds a veto on the balloon of a wire (the bus balloon and the problems of its net), consulted on every tooltip
     * with the pane it is asked in: while {@code veto} holds there the signal card shows it instead. The pin balloon is
     * never vetoed. Returns its removal.
     */
    public Runnable addWireBalloonVeto(Predicate<CircuitCanvas> veto) {
        wireBalloonVetoes.add(Objects.requireNonNull(veto, "veto"));
        return () -> wireBalloonVetoes.remove(veto);
    }

    private boolean wireBalloonVetoed(CircuitCanvas canvas) {
        return wireBalloonVetoes.stream().anyMatch(veto -> veto.test(canvas));
    }

    /**
     * Any pin of any component (M6.1-E): {@link PinText} with the value of its net while a current snapshot is shown;
     * a short circuit or width mismatch of that net follows after « · ». Shown even with a stale snapshot, without
     * the value.
     */
    private String pinTooltip(CircuitCanvas canvas, CircuitDocument document, ConnectionPoints.PinHit pin,
                              boolean current) {
        Component component = pin.component();
        Optional<Net> net = openDocument.netlist().netForPin(new PinRef(component.id(), pin.pinIndex()));
        boolean withValues = current && !snapshot.equals(SimulationSnapshot.EMPTY);
        Optional<Value> value = withValues
                ? net.map(found -> snapshot.netValues().get(found.id().value()))
                : Optional.empty();
        boolean unconnected = connectionPoints.isOpen(document, component, pin.pinIndex(), net);
        String text = PinText.describe(component, openDocument.registry().typeOf(component),
                pin.pinIndex(), unconnected, value);
        Optional<String> problem = current ? net.flatMap(found -> problemText(canvas, document, found))
                : Optional.empty();
        return problem.map(found -> text + PinText.SEPARATOR + found).orElse(text);
    }

    /**
     * A multi-bit Switch or LED: its value (only from a current snapshot) and the bit under the pointer, so a stale
     * picture still names the bit.
     */
    private Optional<String> multiBitTooltip(Component component, Point2D gridPoint, boolean current) {
        Optional<Value> value = current
                ? MultiBitReadout.valueOf(snapshot.componentState(component.id().value()))
                : Optional.empty();
        ComponentType type = openDocument.registry().typeOf(component);
        return MultiBitReadout.text(value, MultiBitCells.bitAt(type, component, gridPoint),
                MultiBitReadout.numbersOf(type, component.parameters()));
    }

    /** A 7-segment display showing «–» (a Z input) explains it (M6.1-E); any other component has no tooltip. */
    private Optional<String> displayTooltip(Component component) {
        return snapshot.componentState(component.id().value()) instanceof VisibleState.SevenSegmentsState display
                && !display.value().isFullyDefined()
                ? Optional.of(Messages.text("display.undefined"))
                : Optional.empty();
    }

    private Optional<String> wireTooltip(CircuitCanvas canvas, CircuitDocument document, Net net) {
        Optional<String> problem = problemText(canvas, document, net);
        if (problem.isPresent()) {
            return problem;
        }
        Value value = snapshot.netValues().get(net.id().value());
        if (net.width() > 1 && value != null) {
            if (value.conflict()) {
                return Optional.of(Messages.format("bus.tooltipConflict", net.width(), BusValueText.of(value)));
            }
            String head = Messages.format("bus.tooltip", net.width(), BusValueText.of(value),
                    BusValueText.binary(value));
            String others = BusValueText.otherFormats(value,
                    PartFormats.of(net, document, openDocument.registry()).orElse(""));
            return Optional.of(others.isEmpty() ? head : head + " · " + others);
        }
        return Optional.empty();
    }

    /** The drivers of the short circuit on {@code net}, else its width-mismatch text, if it has either. */
    private Optional<String> problemText(CircuitCanvas canvas, CircuitDocument document, Net net) {
        String reportedId = reportedId(canvas, document, net);
        Optional<String> drivers = snapshot.shortCircuits().stream()
                .filter(shortCircuit -> shortCircuit.netId().equals(reportedId))
                .findFirst()
                .map(shortCircuit -> ProblemText.drivers(shortCircuit, document));
        if (drivers.isPresent()) {
            return drivers;
        }
        return mismatchText(document, net, reportedId);
    }

    /** The id the engine reports the problems of {@code net} under (the merged net's root through a template). */
    private String reportedId(CircuitCanvas canvas, CircuitDocument document, Net net) {
        String netId = net.id().value();
        // Tooltips are asked on every mouse move: the canvas's cache flattens once per revision and netlist.
        return snapshot.problems().isEmpty() ? netId
                : canvas.highlights().topLevelNets(document, openDocument.netlist()).rootOf(netId);
    }

    /** The width-mismatch text of {@code net}: the one reported under {@code reportedId}, else its own pins'. */
    private Optional<String> mismatchText(CircuitDocument document, Net net, String reportedId) {
        Optional<WidthMismatch> mismatch = snapshot.widthMismatches().stream()
                .filter(widthMismatch -> widthMismatch.netId().equals(reportedId))
                .findFirst();
        if (mismatch.isEmpty() && net.widthMismatch()) {
            mismatch = Optional.of(ProblemText.ownPinsMismatch(net, document, openDocument.registry()));
        }
        return mismatch.map(found -> ProblemText.describe(found, document, openDocument.registry()));
    }
}
