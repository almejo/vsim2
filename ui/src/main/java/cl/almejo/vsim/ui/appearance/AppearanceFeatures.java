package cl.almejo.vsim.ui.appearance;

import cl.almejo.vsim.core.command.ChangeAppearanceCommand;
import cl.almejo.vsim.core.component.appearance.ComponentAppearance;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.library.AppearanceReconciler;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.DefinitionUpdateSafety;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.library.UnsafeDefinitionUpdateException;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.wiring.ShapeChangePlan;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.canvas.Selection;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.i18n.PinNames;
import cl.almejo.vsim.ui.library.LibraryDialogs;
import cl.almejo.vsim.ui.library.LibraryService;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.panes.EveryPane;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Per-view entry points and application of a completed appearance draft. */
final class AppearanceFeatures {
    private static final Logger LOGGER = LoggerFactory.getLogger(AppearanceFeatures.class);
    private final EditorView view;
    private final LibraryService library;
    private final LibraryDialogs dialogs;
    private final ShapeEditor editor;
    private final AppearancePrompts prompts;
    private final List<Runnable> removals = new ArrayList<>();

    AppearanceFeatures(EditorView view, LibraryService library, LibraryDialogs dialogs, ShapeEditor editor,
                       AppearancePrompts prompts) {
        this.view = view;
        this.library = library;
        this.dialogs = dialogs;
        this.editor = editor;
        this.prompts = prompts;
    }

    void install() {
        removals.add(view.addContextMenuContributor(
                (menu, target, selection, point) -> contributeShapeEntries(menu, target, selection)));
        removals.add(view.palette().addUserMenuContributor((entry, menu) -> entry.ifPresent(component ->
                menu.add(item("shape.change",
                        () -> edit(Optional.empty(), component.bundle().root().id(), component.inLibrary()))))));
        // the same «Cambiar forma…» of a piece for the panels that offer it outside this menu (the circuit tree)
        removals.add(view.setInstanceShapeEditor(instanceId -> document().component(instanceId)
                .flatMap(instance -> SubcircuitTypes.definitionIdOf(instance.typeId()))
                .ifPresent(definitionId -> edit(Optional.of(instanceId), definitionId, false))));
        installOwnShapeMark();
        // «Actualizar componente» / «desde la librería» ask with the same connections sheet (spec §6.3 step 4).
        view.templateActions().ifPresent(actions ->
                removals.add(actions.useConnectionsConfirmation(plan -> confirm(plan, false, circuit().document()))));
    }

    private void installOwnShapeMark() {
        OwnShapeMark mark = new OwnShapeMark(view.openDocument(), () -> view.canvas().scheme(),
                EveryPane.repaint(view));
        removals.add(view.forEachPane(pane -> showOwnShapeMark(mark, pane)));
    }

    private static Runnable showOwnShapeMark(OwnShapeMark mark, CircuitCanvas pane) {
        pane.addOverlay(mark);
        Runnable unfollow = mark.follow(pane);
        Runnable unhelp = pane.addToolTipOverride(mark::tooltipAt);
        return () -> {
            unhelp.run();
            unfollow.run();
            pane.removeOverlay(mark);
        };
    }

    private void contributeShapeEntries(JPopupMenu menu, Optional<DocumentElement> target, Selection selection) {
        if (selection.size() != 1 || target.isEmpty() || !(target.get() instanceof Component instance)
                || !selection.contains(instance.id()) || SubcircuitTypes.definitionIdOf(instance.typeId()).isEmpty()) {
            return;
        }
        menu.add(item("shape.change", () -> edit(Optional.of(instance.id()),
                SubcircuitTypes.definitionIdOf(instance.typeId()).orElseThrow(), false)));
        if (instance.appearance().isPresent()) {
            menu.add(item("shape.useDefinition", () -> clear(instance.id())));
        }
    }

    void dispose() {
        for (int index = removals.size() - 1; index >= 0; index--) {
            removals.get(index).run();
        }
    }

    private void edit(Optional<ElementId> instanceId, String definitionId, boolean libraryScope) {
        Optional<ComponentDefinition> source = source(definitionId, libraryScope);
        if (source.isEmpty()) {
            return;
        }
        ComponentDefinition starting = source.get();
        Optional<Component> instance = instanceId.flatMap(id -> document().component(id));
        ComponentAppearance draft = instance.flatMap(Component::appearance)
                .orElseGet(() -> ComponentAppearance.of(source.get()));
        ShapeEditScope scope = startingScope(instanceId, libraryScope);
        Optional<DefinitionBundle> librarySnapshot = library.library().find(definitionId);
        while (true) {
            boolean appliesToCircuit = !libraryScope || librarySnapshot.filter(this::matchesCircuitBundle).isPresent();
            ShapeEditRequest request = buildRequest(starting, draft, scope,
                    new EditedShape(instanceId, definitionId, libraryScope), instance, appliesToCircuit);
            Optional<ShapeEditResult> result = editor.edit(view, request);
            if (result.isEmpty()) {
                return;
            }
            ShapeEditResult accepted = result.get();
            scope = accepted.scope();
            draft = accepted.appearance();
            Optional<ComponentDefinition> latest = source(definitionId, libraryScope);
            Optional<Component> latestInstance = instanceId.flatMap(id -> document().component(id));
            if (latest.isEmpty() || instanceId.isPresent() && latestInstance.isEmpty()) {
                dialogs.showMessage(view, Messages.text("shape.stale.message"));
                return;
            }
            Optional<DefinitionBundle> latestBundle = library.library().find(definitionId);
            if (changedMeanwhile(starting, latest.get(), instance, latestInstance, libraryScope, librarySnapshot,
                    latestBundle)) {
                if (!prompts.reopenStale(view)) {
                    return;
                }
                draft = AppearanceReconciler.reconcile(starting, latest.get(), Optional.of(draft))
                        .orElseGet(() -> ComponentAppearance.of(latest.get()));
                starting = latest.get();
                instance = latestInstance;
                librarySnapshot = latestBundle;
                continue;
            }
            if (changesNothing(scope, draft, request.initialScope(), starting, instance.flatMap(Component::appearance)
                    .orElseGet(() -> ComponentAppearance.of(latest.get())))) {
                return;
            }
            if (applyOrExplain(scope, draft, starting, instanceId, definitionId, appliesToCircuit, latestBundle)) {
                return;
            }
        }
    }

    private static ShapeEditScope startingScope(Optional<ElementId> instanceId, boolean libraryScope) {
        if (instanceId.isPresent()) {
            return ShapeEditScope.INSTANCE;
        }
        return libraryScope ? ShapeEditScope.LIBRARY_DEFINITION : ShapeEditScope.CIRCUIT_DEFINITION;
    }

    /** {@link #apply}, with the refusal of an unsafe definition update told to the user; false when it must go on. */
    private boolean applyOrExplain(ShapeEditScope scope, ComponentAppearance draft, ComponentDefinition starting,
                                   Optional<ElementId> instanceId, String definitionId, boolean appliesToCircuit,
                                   Optional<DefinitionBundle> latestBundle) {
        try {
            return apply(scope, draft, starting, instanceId, definitionId, appliesToCircuit, latestBundle);
        } catch (UnsafeDefinitionUpdateException exception) {
            dialogs.showMessage(view, Messages.format(exception.messageKey(),
                    String.join(", ", exception.containingNames())));
            return false;
        }
    }

    /** What the editor is opened on: a piece's own shape, or a definition's, in the circuit or in the library. */
    private record EditedShape(Optional<ElementId> instanceId, String definitionId, boolean libraryScope) {
    }

    /**
     * Whether the shape changed under the user's open editor: the definition, the piece or (for a library
     * definition) the library's bundle.
     */
    private static boolean changedMeanwhile(ComponentDefinition starting, ComponentDefinition latest,
                                            Optional<Component> instance, Optional<Component> latestInstance,
                                            boolean libraryScope, Optional<DefinitionBundle> librarySnapshot,
                                            Optional<DefinitionBundle> latestBundle) {
        return !latest.equals(starting) || !latestInstance.equals(instance)
                || libraryScope && !latestBundle.equals(librarySnapshot);
    }

    /** Whether the accepted draft is the shape the editor was opened with, so there is nothing to apply. */
    private static boolean changesNothing(ShapeEditScope scope, ComponentAppearance draft,
                                          ShapeEditScope initialScope, ComponentDefinition starting,
                                          ComponentAppearance originalEffective) {
        return scope == ShapeEditScope.INSTANCE && draft.equals(originalEffective)
                && initialScope == ShapeEditScope.INSTANCE
                || scope != ShapeEditScope.INSTANCE && draft.equals(ComponentAppearance.of(starting));
    }

    private ShapeEditRequest buildRequest(ComponentDefinition starting, ComponentAppearance draft, ShapeEditScope scope,
                                          EditedShape edited, Optional<Component> instance,
                                          boolean appliesToCircuit) {
        List<String> parents = appliesToCircuit
                ? DefinitionUpdateSafety.containingNames(circuit().document(), edited.definitionId()) : List.of();
        String definitionId = edited.definitionId();
        boolean libraryScope = edited.libraryScope();
        int count = (int) circuit().document().components().stream()
                .filter(piece -> piece.typeId().equals(SubcircuitTypes.typeIdOf(definitionId)))
                .filter(piece -> piece.appearance().isEmpty()).count();
        String instanceName = instance.map(piece -> piece.label().isBlank() ? piece.id().value() : piece.label())
                .orElse("");
        boolean savesToLibrary = !libraryScope
                && library.library().find(definitionId).filter(this::matchesCircuitBundle).isPresent();
        boolean circuitUsesOtherVersion = libraryScope && !appliesToCircuit
                && circuit().document().definition(definitionId).isPresent();
        return new ShapeEditRequest(starting, draft, scope, edited.instanceId().isPresent(),
                !parents.isEmpty(), String.join(", ", parents), count, instanceName, savesToLibrary,
                circuitUsesOtherVersion);
    }

    /** Applies the accepted draft; true when {@code edit} is done, false when it must reopen the editor. */
    private boolean apply(ShapeEditScope scope, ComponentAppearance draft, ComponentDefinition starting,
                          Optional<ElementId> instanceId, String definitionId, boolean appliesToCircuit,
                          Optional<DefinitionBundle> latestBundle) {
        boolean writesLibrary = scope == ShapeEditScope.LIBRARY_DEFINITION || scope == ShapeEditScope.CIRCUIT_DEFINITION
                && latestBundle.filter(this::matchesCircuitBundle).isPresent();
        Optional<DefinitionBundle> expectedLibrary = library.library().find(definitionId);
        if (scope == ShapeEditScope.LIBRARY_DEFINITION && !appliesToCircuit) {
            ComponentDefinition changed = draft.appliedTo(starting);
            DefinitionBundle preserved = new DefinitionBundle(changed, expectedLibrary.orElseThrow().dependencies());
            return saveLibrary(preserved, false, expectedLibrary);
        }
        // a piece's own shape is an edit of the place it lies in; a definition's shape is the circuit's (C1)
        OpenDocument target = scope == ShapeEditScope.INSTANCE ? view.openDocument() : circuit();
        ChangeAppearanceCommand command = scope == ShapeEditScope.INSTANCE
                ? ChangeAppearanceCommand.forInstance(target.document(), target.registry(), instanceId.orElseThrow(),
                Optional.of(draft))
                : ChangeAppearanceCommand.forDefinition(target.document(), target.registry(), definitionId, draft);
        if (!confirm(command.plan(), scope == ShapeEditScope.INSTANCE, target.document())) {
            return false;
        }
        if (command.isStale(target.document())) {
            return false;
        }
        if (writesLibrary && !library.library().find(definitionId).equals(expectedLibrary)) {
            return false;
        }
        target.execute(command);
        if (writesLibrary) {
            CircuitDocument circuitDocument = circuit().document();
            ComponentDefinition changed = circuitDocument.definition(definitionId).orElseThrow();
            saveLibrary(DefinitionBundle.of(changed, circuitDocument::definition), true, expectedLibrary);
        }
        if (!command.plan().disconnected().isEmpty()) {
            view.statusBar()
                    .showNotice(Messages.format("shape.connections.notice", command.plan().disconnected().size()));
        }
        return true;
    }

    private Optional<ComponentDefinition> source(String id, boolean libraryScope) {
        return libraryScope ? library.library().find(id).map(DefinitionBundle::root)
                : circuit().document().definition(id);
    }

    private boolean matchesCircuitBundle(DefinitionBundle bundle) {
        CircuitDocument circuitDocument = circuit().document();
        return circuitDocument.definition(bundle.root().id()).map(definition ->
                DefinitionBundle.of(definition, circuitDocument::definition).equals(bundle)).orElse(false);
    }

    private boolean saveLibrary(DefinitionBundle bundle, boolean circuitApplied, Optional<DefinitionBundle> expected) {
        while (true) {
            if (!library.library().find(bundle.root().id()).equals(expected)) {
                dialogs.showMessage(view, Messages.text("shape.stale.message"));
                return false;
            }
            try {
                library.save(bundle);
                return true;
            }
            catch (IOException exception) {
                LOGGER.warn("Could not save appearance for {}", bundle.root().id(), exception);
                if (!prompts.retryLibraryWrite(view, circuitApplied)) {
                    return false;
                }
            }
        }
    }

    private void clear(ElementId instance) {
        ChangeAppearanceCommand command = ChangeAppearanceCommand.forInstance(document(),
                view.openDocument().registry(), instance, Optional.empty());
        if (confirm(command.plan(), true, document()) && !command.isStale(document())) {
            view.openDocument().execute(command);
        }
    }

    /** Asks about {@code plan}, prepared on {@code planned} (where its pieces are named from). */
    private boolean confirm(ShapeChangePlan plan, boolean instanceScope, CircuitDocument planned) {
        if (plan.disconnected().isEmpty() && plan.keptOldShape().isEmpty()) {
            return true;
        }
        List<ConnectionsQuestion.Entry> disconnected = plan.disconnected().stream()
                .map(pin -> entry(pin, planned)).toList();
        List<ConnectionsQuestion.Entry> kept = plan.keptOldShape().stream().map(contact ->
                new ConnectionsQuestion.Entry(contact.instanceName(), PinNames.display(contact.pinName()),
                contact.touchedNetName())).toList();
        return prompts.confirmConnections(view, new ConnectionsQuestion(disconnected, kept, unaffectedPieces(plan),
                instanceScope && !kept.isEmpty()));
    }

    /** The pieces that change with no pin to connect by hand and no pin touching another wire. */
    private List<String> unaffectedPieces(ShapeChangePlan plan) {
        Set<ElementId> affected = new HashSet<>(plan.disconnected().stream().map(PinRef::componentId).toList());
        plan.keptOldShape().forEach(contact -> affected.add(contact.instance()));
        return plan.instances().values().stream().filter(piece -> !affected.contains(piece.id()))
                .map(this::pieceName).toList();
    }

    private String pieceName(Component piece) {
        return piece.label().isBlank() ? piece.id().value() : piece.label();
    }

    private ConnectionsQuestion.Entry entry(PinRef pin, CircuitDocument planned) {
        return planned.component(pin.componentId()).map(component -> new ConnectionsQuestion.Entry(pieceName(component),
                PinNames.display(view.openDocument().registry().typeOf(component).pin(pin.pinIndex()).name()), ""))
                .orElse(new ConnectionsQuestion.Entry(pin.componentId().value(), "", ""));
    }

    private CircuitDocument document() {
        return view.openDocument().document();
    }

    /**
     * The circuit whose definitions change: the document itself, also from a component tab, whose working copy only
     * edits the body (a definition's shape changed there would never reach the circuit).
     */
    private OpenDocument circuit() {
        return view.openDocument().circuit();
    }

    private JMenuItem item(String key, Runnable action) {
        return new JMenuItem(Actions.of(Messages.text(key), action));
    }
}
