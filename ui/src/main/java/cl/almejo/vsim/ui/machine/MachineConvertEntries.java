package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.command.CreateComponentCommand;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ElementBounds;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionNames;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.MachineConversion;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.actions.ContextMenuContributor;
import cl.almejo.vsim.ui.app.Animations;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Background;
import cl.almejo.vsim.ui.machine.convert.ConversionAssistant;
import cl.almejo.vsim.ui.machine.convert.ConversionAssistantModel;
import cl.almejo.vsim.ui.machine.convert.ConversionTexts;
import cl.almejo.vsim.ui.panels.PopupMouseListener;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuSlot;
import cl.almejo.vsim.ui.window.MenuSlots;
import cl.almejo.vsim.ui.window.PlaceBar;

import javax.swing.Action;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Where «Convertir a circuito…» starts (decision 5 of hitos 5–7): one action, the same everywhere — Lógica ▸
 * «Convertir a circuito…» (so «Acciones» finds it), the machine tab's top bar and its «»», the machine's palette, the
 * right-click menu of a machine's piece and of the diagram's background. It converts the machine of the tab, or the
 * one machine piece chosen in a circuit; it is off with its reason elsewhere, while the machine is tested (its draft
 * is not the machine) and while the machine has errors.
 * <p>
 * The new component goes into the circuit, with one piece next to the machine's piece (in a machine's tab, the
 * machine's first piece in the circuit, or right of everything when it has none), chosen; definition and piece in
 * one undo step ({@link CreateComponentCommand}).
 */
final class MachineConvertEntries {

    /** The shortcut catalog's id of Lógica ▸ «Convertir a circuito…». */
    static final String SHORTCUT_ID = "tools.convertMachine";
    /** Grid units left free right of the circuit when the piece goes right of everything. */
    private static final int GAP = 4;

    /** The machine to convert and where its circuit goes. */
    record Target(OpenDocument place, ComponentDefinition machine, Optional<Component> piece) {

        StateMachine stateMachine() {
            return machine.machine().orElseThrow();
        }
    }

    private final EditorView view;
    private final Action action;
    private final List<Runnable> removals = new ArrayList<>();
    private ConversionAssistant.Opener opener = ConversionAssistant.Opener.dialog();
    private Background background = Background.application();

    private MachineConvertEntries(EditorView view) {
        this.view = view;
        this.action = Actions.of(Messages.text("action.convertMachine"), this::convert);
        action.putValue(Action.SHORT_DESCRIPTION, Messages.text("machine.palette.convertHint"));
    }

    /**
     * Puts the Lógica item and the piece's menu item in {@code view}. Call before the machine mode is installed, so a
     * machine's tab keeps the item ({@link MachineActionPolicy}), and {@link #followMachineMode()} after.
     */
    static MachineConvertEntries install(EditorView view) {
        MachineConvertEntries entries = new MachineConvertEntries(view);
        JMenuItem item = new JMenuItem(entries.action);
        item.putClientProperty(Actions.SEARCH_TERMS, Messages.text("action.convertMachine.searchTerms"));
        entries.removals.add(view.registerShortcutAction(SHORTCUT_ID, entries.action));
        entries.removals.add(MenuSlots.add(view, MenuSlot.CONVERT_MACHINE, item));
        entries.removals.add(view.addContextMenuContributor(entries.pieceContributor()));
        Runnable refresh = entries::refresh;
        view.selection().addListener(refresh);
        view.openDocument().addChangeListener(refresh);
        entries.removals.add(() -> view.openDocument().removeChangeListener(refresh));
        entries.removals.add(() -> view.selection().removeListener(refresh));
        view.putClientProperty(MachineConvertEntries.class, entries);
        entries.removals.add(() -> view.putClientProperty(MachineConvertEntries.class, null));
        entries.refresh();
        return entries;
    }

    /** The entries installed in {@code view}, when the machine mode's extension is. */
    static Optional<MachineConvertEntries> of(EditorView view) {
        return view.getClientProperty(MachineConvertEntries.class) instanceof MachineConvertEntries entries
                ? Optional.of(entries) : Optional.empty();
    }

    /** In a machine's tab: the top bar's and the palette's buttons, the diagram's right click, the test mode. */
    void followMachineMode() {
        MachineMode.of(view).ifPresent(this::followMachineMode);
        refresh();
    }

    private void followMachineMode(MachineMode mode) {
        removals.add(mode.addTestModeListener(this::refresh));
        removals.add(mode.palette().addAction(action));
        PlaceBar.of(view).ifPresent(bar -> removals.add(bar.showMachineAction(action)));
        followBackgroundClicks(mode.canvas());
    }

    private void followBackgroundClicks(MachineCanvas canvas) {
        PopupMouseListener listener = new PopupMouseListener(this::backgroundPopup);
        canvas.addMouseListener(listener);
        removals.add(() -> canvas.removeMouseListener(listener));
    }

    /** Takes everything back. */
    void uninstall() {
        for (int index = removals.size() - 1; index >= 0; index--) {
            removals.get(index).run();
        }
        removals.clear();
    }

    /** Lógica ▸ «Convertir a circuito…», the one action of every entry. */
    Action action() {
        return action;
    }

    /** Opens the assistant through {@code replacement} (tests) and works on {@code worker} (tests: inline). */
    void openWith(ConversionAssistant.Opener replacement, Background worker) {
        opener = replacement;
        background = worker;
    }

    /** Enables the action or says why not; a new reason is put each time so the tooltips follow a changed one. */
    private void refresh() {
        Optional<String> why = reason();
        Actions.disabledBecause(action, () -> why.orElse(""));
        action.setEnabled(why.isEmpty());
    }

    /** Why the action is off now; empty when it converts. */
    Optional<String> reason() {
        Optional<Target> target = target();
        if (target.isEmpty()) {
            return Optional.of(Messages.text("machine.convert.enterFirst"));
        }
        if (tested(target.get())) {
            return Optional.of(Messages.text("machine.convert.testing"));
        }
        List<String> blockers = MachineConversion.blockers(target.get().stateMachine());
        return blockers.isEmpty() ? Optional.empty() : Optional.of(ConversionTexts.blocked(blockers));
    }

    /** The machine of this tab, or the one machine piece chosen in this circuit. */
    Optional<Target> target() {
        Optional<MachineMode> mode = MachineMode.of(view);
        if (mode.isPresent()) {
            OpenDocument circuit = view.openDocument().circuit();
            String definitionId = mode.get().canvas().definitionId();
            return circuit.document().definition(definitionId).filter(ComponentDefinition::isMachine)
                    .map(machine -> new Target(circuit, machine, firstPiece(circuit, definitionId)));
        }
        if (view.selection().size() != 1) {
            return Optional.empty();
        }
        OpenDocument place = view.openDocument();
        return place.document().component(view.selection().ids().iterator().next())
                .flatMap(piece -> place.registry().findTypeOf(piece).flatMap(SubcircuitTypes::definitionOf)
                        .filter(ComponentDefinition::isMachine)
                        .map(machine -> new Target(place, machine, Optional.of(piece))));
    }

    private static Optional<Component> firstPiece(OpenDocument circuit, String definitionId) {
        String typeId = SubcircuitTypes.typeIdOf(definitionId);
        return circuit.document().components().stream().filter(piece -> piece.typeId().equals(typeId)).findFirst();
    }

    /** Whether the machine is in test mode here or in another view (its draft is not what would be converted). */
    private boolean tested(Target target) {
        if (MachineMode.of(view).filter(MachineMode::isTesting).isPresent()) {
            return true;
        }
        return MachineTestsUnderWay.isTested(target.place(), target.machine().id());
    }

    /** Opens the assistant on the target. */
    private void convert() {
        target().filter(found -> reason().isEmpty()).ifPresent(found -> opener.open(view, assistant(found)));
    }

    ConversionAssistant assistant(Target target) {
        OpenDocument circuit = target.place().circuit();
        Set<String> takenIds = new HashSet<>(view.services().library().ids());
        List<String> takenNames = new ArrayList<>();
        circuit.document().definitions().forEach(definition -> {
            takenIds.add(definition.id());
            takenNames.add(definition.name());
        });
        String definitionId = MachineCreation.freeCircuitId(takenIds);
        String machineName = target.machine().name();
        String name = DefinitionNames.unique(Messages.format("machine.convert.defaultName", machineName), takenNames);
        MachineLibrary library = MachineLibrary.of(view);
        ConversionAssistantModel model = new ConversionAssistantModel(target.stateMachine(), machineName,
                definitionId, name, typed -> MachineNaming.problem(target.place(), library, definitionId, typed),
                target.place().registry().copy(), background);
        return new ConversionAssistant(model, definition -> create(target, definition),
                () -> view.services().appearance().scheme(), () -> Animations.enabled(view.services().preferences()));
    }

    /**
     * Puts {@code definition} and one piece of it next to the machine's piece, chosen; one undo step. Nothing, with a
     * notice, when the machine is no longer the one the assistant converted (the AI may edit it while it is open).
     */
    void create(Target target, ComponentDefinition definition) {
        OpenDocument place = target.place();
        boolean same = place.circuit().document().definition(target.machine().id())
                .flatMap(ComponentDefinition::machine).filter(target.stateMachine()::equals).isPresent();
        if (!same) {
            view.showNotice(Messages.text("machine.convert.stale"));
            return;
        }
        ComponentTypeRegistry registry = place.registry();
        GridPoint spot = target.piece()
                .map(piece -> MachineDuplication.spotRightOf(place.document(), registry,
                        ElementBounds.of(piece, registry), definition.size()))
                .orElseGet(() -> rightOfEverything(place.document(), registry));
        CreateComponentCommand command = new CreateComponentCommand(definition, spot, "command.convertMachine");
        place.execute(command);
        command.instanceId().ifPresent(piece -> select(place, piece));
    }

    private void select(OpenDocument place, ElementId piece) {
        if (place == view.openDocument()) {
            view.selection().select(piece);
            return;
        }
        view.windowCommands().showPlace(place, Optional.empty(), Optional.empty())
                .ifPresent(shown -> shown.selection().select(piece));
    }

    private static GridPoint rightOfEverything(CircuitDocument document, ComponentTypeRegistry registry) {
        List<Bounds> boxes = document.components().stream()
                .map(component -> ElementBounds.of(component, registry)).toList();
        int right = boxes.stream().mapToInt(Bounds::maximumX).max().orElse(0);
        int top = boxes.stream().mapToInt(Bounds::y).min().orElse(0);
        return new GridPoint(right + GAP, top);
    }

    /** «Convertir a circuito…» on the right-click menu of a machine's piece. */
    private ContextMenuContributor pieceContributor() {
        return (menu, target, selection, gridPosition) -> MachineDuplicationActions
                .soleMachinePiece(view.openDocument(), target, selection)
                .ifPresent(piece -> menu.add(new JMenuItem(action)));
    }

    /** A right click on the diagram where there is no state, arrow or note: a menu with «Convertir a circuito…». */
    private void backgroundPopup(MouseEvent event) {
        Optional<MachineMode> mode = MachineMode.of(view);
        if (!event.isPopupTrigger() || mode.isEmpty() || !onBackground(mode.get().canvas(), event)) {
            return;
        }
        JPopupMenu menu = new JPopupMenu();
        menu.add(new JMenuItem(action));
        menu.show(event.getComponent(), event.getX(), event.getY());
    }

    static boolean onBackground(MachineCanvas canvas, MouseEvent event) {
        Optional<StateMachine> machine = canvas.machine();
        if (machine.isEmpty()) {
            return false;
        }
        DiagramPoint point = canvas.toDiagram(event.getPoint());
        Point2D at = new Point2D.Double(point.x(), point.y());
        MachineDiagramGeometry geometry = MachineDiagramGeometry.of(machine.get());
        return geometry.stateAt(at, canvas.drawingOrder(machine.get())).isEmpty()
                && canvas.transitionAt(machine.get(), geometry, at).isEmpty();
    }
}
