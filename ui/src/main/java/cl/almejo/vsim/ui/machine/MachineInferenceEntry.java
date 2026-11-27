package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.command.Command;
import cl.almejo.vsim.core.command.CompositeCommand;
import cl.almejo.vsim.core.command.CreateMachineCommand;
import cl.almejo.vsim.core.command.RemoveElementsCommand;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ElementBounds;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBuilder;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.machine.MachineDefinitions;
import cl.almejo.vsim.core.machine.StateMachineTypes;
import cl.almejo.vsim.core.machine.infer.InferenceNames;
import cl.almejo.vsim.core.machine.infer.InferenceObstacle;
import cl.almejo.vsim.core.machine.infer.InferenceResult;
import cl.almejo.vsim.core.machine.infer.MachineInference;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Background;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuSlot;
import cl.almejo.vsim.ui.window.MenuSlots;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.Action;
import javax.swing.JMenuItem;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Lógica ▸ «¿Qué máquina es?» (spec §1, hito 6): reads the selection (the whole circuit when nothing is chosen) as a
 * state machine. The reading walks every register state with every input, so it runs on the {@code background} worker
 * over a copy of the document, never on the EDT. The answer is either the sentences of what stops it, or the machine
 * for the dialog ({@link MachineInferenceModel}); «Crear la máquina» puts it in the circuit as one undo step, as a new
 * piece to the right of what was read (or, if the user asks, in place of it), and opens its tab. The circuit is
 * otherwise untouched.
 */
final class MachineInferenceEntry {

    /** The shortcut catalog's id of Lógica ▸ «¿Qué máquina es?». */
    static final String SHORTCUT_ID = "tools.inferMachine";

    private static final Logger LOGGER = LoggerFactory.getLogger(MachineInferenceEntry.class);

    /** Where the answer is shown (a dialog; tests record it). */
    interface Screen {

        /** Says why the selection is no machine, one sentence for each obstacle. */
        void refuse(EditorView view, List<String> sentences);

        /** Shows the machine read from the selection; {@code create} is «Crear la máquina» pressed. */
        void offer(EditorView view, MachineInferenceModel model, Runnable create);
    }

    private final EditorView view;
    private final Screen screen;
    private final Background background;
    private final Action action;
    private final List<Runnable> removals = new ArrayList<>();
    private boolean reading;

    private MachineInferenceEntry(EditorView view, Screen screen, Background background) {
        this.view = view;
        this.screen = screen;
        this.background = background;
        this.action = Actions.of(Messages.text("action.inferMachine"), this::ask);
    }

    /**
     * Puts the Lógica item and its shortcut id in {@code view}. Call before the machine mode is installed, so a
     * machine's tab disables the item with the circuit's other actions ({@link MachineActionPolicy}).
     */
    static MachineInferenceEntry install(EditorView view, Screen screen, Background background) {
        MachineInferenceEntry entry = new MachineInferenceEntry(Objects.requireNonNull(view, "view"),
                Objects.requireNonNull(screen, "screen"), Objects.requireNonNull(background, "background"));
        JMenuItem item = new JMenuItem(entry.action);
        item.putClientProperty(Actions.SEARCH_TERMS, Messages.text("action.inferMachine.searchTerms"));
        entry.removals.add(view.registerShortcutAction(SHORTCUT_ID, entry.action));
        entry.removals.add(MenuSlots.add(view, MenuSlot.INFER_MACHINE, item));
        return entry;
    }

    /** Lógica ▸ «¿Qué máquina es?». */
    Action action() {
        return action;
    }

    /** Takes everything back. */
    void uninstall() {
        for (int index = removals.size() - 1; index >= 0; index--) {
            removals.get(index).run();
        }
        removals.clear();
    }

    /** Starts reading what is chosen; a second click while one reading runs does nothing. */
    private void ask() {
        if (reading) {
            return;
        }
        reading = true;
        OpenDocument place = view.openDocument();
        Set<ElementId> selection = Set.copyOf(view.selection().ids());
        CircuitDocument snapshot = place.document().copy();
        ComponentTypeRegistry registry = SubcircuitTypes.registryOver(place.registry(), snapshot);
        view.showNotice(Messages.text("machine.infer.reading"));
        background.run(() -> MachineInference.infer(snapshot, selection, registry, InferenceNames.DEFAULTS),
                result -> answer(result, snapshot, selection), this::failed);
    }

    private void answer(InferenceResult result, CircuitDocument snapshot, Set<ElementId> selection) {
        reading = false;
        view.showNotice("");
        if (result instanceof InferenceResult.Refused refused) {
            screen.refuse(view, refused.obstacles().stream().map(obstacle -> sentence(obstacle, snapshot)).toList());
            return;
        }
        MachineInferenceModel model = new MachineInferenceModel(((InferenceResult.Inferred) result).machine());
        screen.offer(view, model, () -> create(model, selection));
    }

    private void failed(Throwable failure) {
        reading = false;
        view.showNotice("");
        LOGGER.warn("Could not read the selection as a machine", failure);
        screen.refuse(view, List.of(Messages.text("machine.infer.failed")));
    }

    /** The friendly sentence of {@code obstacle}; a part's type id is said with its visible name. */
    static String sentence(InferenceObstacle obstacle, CircuitDocument document) {
        List<String> arguments = new ArrayList<>(obstacle.arguments());
        if (obstacle.kind() == InferenceObstacle.Kind.UNSUPPORTED_PART && !arguments.isEmpty()) {
            arguments.set(0, partName(arguments.getFirst(), document));
        }
        return Messages.format(obstacle.kind().key(), arguments.toArray());
    }

    /** A user component's or a machine's name (the reading names a machine piece by its native type), else the type's. */
    private static String partName(String typeId, CircuitDocument document) {
        return SubcircuitTypes.definitionIdOf(typeId).or(() -> machineDefinitionId(typeId))
                .flatMap(document::definition).map(ComponentDefinition::name)
                .orElseGet(() -> Messages.componentName(typeId, Map.of()));
    }

    private static Optional<String> machineDefinitionId(String typeId) {
        return typeId.startsWith(StateMachineTypes.PREFIX)
                ? Optional.of(typeId.substring(StateMachineTypes.PREFIX.length())) : Optional.empty();
    }

    /** «Crear la máquina»: one undo step; the machine is chosen and its tab opened. */
    private void create(MachineInferenceModel model, Set<ElementId> selection) {
        OpenDocument place = view.openDocument();
        CircuitDocument document = place.document();
        ComponentTypeRegistry registry = place.registry();
        Set<ElementId> read = stillThere(document, selection);
        ComponentDefinition definition = MachineDefinitions.edited(
                MachineCreation.nextDefinition(place, view.services().library().ids()), model.machine());
        boolean replace = model.replaceSelection() && !read.isEmpty();
        GridPoint origin = replace ? DefinitionBuilder.origin(document, read, registry)
                : spotBeside(document, registry, read, definition);
        CreateMachineCommand creation = new CreateMachineCommand(definition, origin);
        Command command = replace
                ? new CompositeCommand("command.inferMachine", List.of(new RemoveElementsCommand(read, registry),
                creation))
                : creation;
        place.execute(command);
        creation.instanceId().ifPresent(id -> {
            view.selection().select(id);
            document.component(id).ifPresent(view::enterComponent);
        });
    }

    /** What was read, still in the circuit: the chosen parts, or every part when nothing was chosen. */
    private static Set<ElementId> stillThere(CircuitDocument document, Set<ElementId> selection) {
        Set<ElementId> ids = new LinkedHashSet<>();
        for (DocumentElement element : document.elements()) {
            if (selection.isEmpty() || selection.contains(element.id())) {
                ids.add(element.id());
            }
        }
        return ids;
    }

    private static GridPoint spotBeside(CircuitDocument document, ComponentTypeRegistry registry,
                                        Set<ElementId> read, ComponentDefinition definition) {
        List<DocumentElement> elements = read.stream().flatMap(id -> document.element(id).stream()).toList();
        return ElementBounds.union(elements, registry)
                .map((Bounds bounds) -> MachineDuplication.spotRightOf(document, registry, bounds,
                        definition.size()))
                .orElse(GridPoint.ORIGIN);
    }
}
