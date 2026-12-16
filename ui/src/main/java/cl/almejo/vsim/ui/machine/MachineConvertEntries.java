package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.command.Command;
import cl.almejo.vsim.core.command.EditMachineCommand;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionNames;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.MachineConversion;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.actions.ContextMenuContributor;
import cl.almejo.vsim.ui.app.Animations;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Background;
import cl.almejo.vsim.ui.machine.convert.ConversionAssistant;
import cl.almejo.vsim.ui.machine.convert.ConversionAssistantModel;
import cl.almejo.vsim.ui.machine.convert.ConversionTexts;
import cl.almejo.vsim.ui.panels.PopupMouseListener;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuSlot;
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
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Where «Convertir a circuito…» starts (decision 5 of hitos 5–7): one action, the same everywhere — Lógica ▸
 * «Convertir a circuito…» (so «Acciones» finds it), the machine tab's top bar and its «»», the machine's palette, the
 * right-click menu of a machine's piece and of the diagram's background. It converts the machine of the tab, or the
 * one machine piece chosen in a circuit; it is off with its reason elsewhere, while the machine is tested (its draft
 * is not the machine) and while the machine has errors.
 * <p>
 * The new component is not put anywhere: the editor is left placing it ({@link MachinePlacing}), in the circuit
 * of the machine, and the definition and the piece it makes are one undo step.
 */
final class MachineConvertEntries {

    /** The shortcut catalog's id of Lógica ▸ «Convertir a circuito…». */
    static final String SHORTCUT_ID = "tools.convertMachine";

    /** The machine to convert and where its circuit goes. */
    record Target(OpenDocument place, ComponentDefinition machine, Optional<Component> piece) {

        StateMachine stateMachine() {
            return machine.machine().orElseThrow();
        }
    }

    private final EditorView view;
    private final Action action;
    private final Teardown teardown = new Teardown();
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
        MachineLogicItem.put(view, entries.teardown, entries.action, SHORTCUT_ID, MenuSlot.CONVERT_MACHINE,
                "action.convertMachine.searchTerms");
        entries.teardown.add(view.addContextMenuContributor(entries.pieceContributor()));
        Runnable refresh = entries::refresh;
        view.selection().addListener(refresh);
        view.openDocument().addChangeListener(refresh);
        entries.teardown.add(() -> view.openDocument().removeChangeListener(refresh));
        entries.teardown.add(() -> view.selection().removeListener(refresh));
        view.putClientProperty(MachineConvertEntries.class, entries);
        entries.teardown.add(() -> view.putClientProperty(MachineConvertEntries.class, null));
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
        teardown.add(mode.addTestModeListener(this::refresh));
        teardown.add(mode.palette().addAction(action));
        PlaceBar.of(view).ifPresent(bar -> teardown.add(bar.showMachineAction(action)));
        followBackgroundClicks(mode.canvas());
    }

    private void followBackgroundClicks(MachineCanvas canvas) {
        PopupMouseListener listener = new PopupMouseListener(this::backgroundPopup);
        canvas.addMouseListener(listener);
        teardown.add(() -> canvas.removeMouseListener(listener));
    }

    /** Takes everything back. */
    void uninstall() {
        teardown.run();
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
     * Leaves the circuit's editor placing {@code definition}, as if the user had chosen it in the palette: the piece
     * goes where they click, with the usual snapping, and the definition comes with it in the same undo step.
     * Nothing, with a notice, when the machine is no longer the one the assistant converted (the AI may edit it while
     * it is open).
     */
    void create(Target target, ComponentDefinition definition) {
        OpenDocument place = target.place();
        Supplier<Optional<String>> refusal = () -> stale(target, definition);
        Optional<String> refused = refusal.get();
        if (refused.isPresent()) {
            view.showNotice(refused.get());
            return;
        }
        if (place == view.openDocument()) {
            MachinePlacing.arm(view, definition, MachinePlacing.Kind.CONVERT, comparing(target, definition), refusal);
            return;
        }
        view.windowCommands().showPlace(place, Optional.empty(), Optional.empty())
                .ifPresent(shown -> MachinePlacing.arm(shown, definition, MachinePlacing.Kind.CONVERT,
                        comparing(target, definition), refusal));
    }

    /**
     * Why the circuit made from {@code target} may not be created: the machine is no longer the one the assistant
     * converted (the AI may edit it while the assistant is open, or between «Crear» and the click that places). The
     * tests' «Comparar con» our own placing already set (Shift places more copies) is not a change.
     */
    private static Optional<String> stale(Target target, ComponentDefinition definition) {
        StateMachine afterOurPlacing = comparingWith(target.stateMachine(), definition.id());
        Optional<StateMachine> now = target.place().circuit().document().definition(target.machine().id())
                .flatMap(ComponentDefinition::machine);
        boolean unchanged = now.filter(target.stateMachine()::equals).isPresent();
        boolean changedByOurPlacing = now.filter(afterOurPlacing::equals).isPresent();
        return unchanged || changedByOurPlacing ? Optional.empty()
                : Optional.of(Messages.text("machine.convert.stale"));
    }

    /**
     * The edit that goes with the placing: every saved test of the machine that compares with nothing now compares
     * with {@code definition} (tests already comparing with something keep theirs). Read from the machine as it is
     * when the click comes; none when no test is left to change.
     */
    private static Function<CircuitDocument, List<Command>> comparing(Target target, ComponentDefinition definition) {
        return document -> comparingEdits(document, target.machine().id(), definition.id());
    }

    private static List<Command> comparingEdits(CircuitDocument document, String machineId, String circuitId) {
        Optional<StateMachine> machine = document.definition(machineId).flatMap(ComponentDefinition::machine);
        if (machine.isEmpty() || machine.get().tests().stream().noneMatch(test -> test.compareWith().isEmpty())) {
            return List.of();
        }
        return List.of(new EditMachineCommand(machineId, comparingWith(machine.get(), circuitId)));
    }

    /** {@code machine} with every test that compares with nothing comparing with {@code circuitId}. */
    private static StateMachine comparingWith(StateMachine machine, String circuitId) {
        List<MachineTest> compared = machine.tests().stream()
                .map(test -> test.compareWith().isEmpty() ? test.withCompareWith(Optional.of(circuitId)) : test)
                .toList();
        return machine.withTests(compared);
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
