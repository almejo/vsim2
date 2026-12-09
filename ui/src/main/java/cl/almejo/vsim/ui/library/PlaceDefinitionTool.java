package cl.almejo.vsim.ui.library;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.Command;
import cl.almejo.vsim.core.command.CompositeCommand;
import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;
import cl.almejo.vsim.ui.tools.PlacingTool;
import cl.almejo.vsim.ui.tools.RotateShortcuts;
import cl.almejo.vsim.ui.tools.ToolContext;
import cl.almejo.vsim.ui.window.EditorView;

import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.swing.KeyStroke;

/**
 * Places an instance of a user definition where the user clicks: the definitions it needs and the instance are one
 * undo step (overview M4-A). A definition the document already has is kept (M4-0 {@code PutDefinitionsCommand}).
 * Shift keeps placing; R / Shift+R rotate, M / Shift+M mirror; Esc or a right click return to the default tool.
 */
public final class PlaceDefinitionTool extends PlacingTool {

    private static final ElementId PREVIEW_ID = new ElementId("preview");

    private final DefinitionBundle bundle;
    private final ComponentType type;
    private final CircuitFragment definitions;
    private final Extras extras;
    private Orientation orientation = Orientation.UPRIGHT;
    private GridPoint hover;

    public PlaceDefinitionTool(DefinitionBundle bundle) {
        this(bundle, Extras.NONE);
    }

    /**
     * What a definition made on the spot (a converted, duplicated or inferred machine) adds to placing: it exists
     * only if it is placed, so the tool says what to do while it is active and what was not added if it ends without
     * placing. One value is shared by the tool of every pane. {@link #NONE} is plain placing, of a definition that
     * already exists.
     */
    public static final class Extras {

        /** A piece of a definition that already exists: «Agregar» as its undo step, no hint, nothing to say on Esc. */
        public static final Extras NONE = new Extras("command.add", "", Optional.empty(), false,
                document -> List.of(), Optional::empty);

        private final String undoLabel;
        private final String hint;
        private final Optional<String> cancelled;
        private final boolean enterPlaced;
        private final Function<CircuitDocument, List<Command>> alongside;
        /** Asked at the click: why the piece may no longer be placed (what it was made from changed meanwhile). */
        private final Supplier<Optional<String>> refusal;
        /** Whether the piece was placed or the cancel told already, by the tool of any pane. */
        private final AtomicBoolean settled = new AtomicBoolean();

        private Extras(String undoLabel, String hint, Optional<String> cancelled, boolean enterPlaced,
                       Function<CircuitDocument, List<Command>> alongside, Supplier<Optional<String>> refusal) {
            this.undoLabel = Objects.requireNonNull(undoLabel, "undoLabel");
            this.hint = Objects.requireNonNull(hint, "hint");
            this.cancelled = Objects.requireNonNull(cancelled, "cancelled");
            this.enterPlaced = enterPlaced;
            this.alongside = Objects.requireNonNull(alongside, "alongside");
            this.refusal = Objects.requireNonNull(refusal, "refusal");
        }

        public static Extras of(String undoLabel, String hint, String cancelled, boolean enterPlaced) {
            return of(undoLabel, hint, cancelled, enterPlaced, document -> List.of());
        }

        /**
         * @param undoLabel   the message key of the undo step
         * @param hint        what the status bar says while the tool is active
         * @param cancelled   what the status line says when the tool ends (Esc, a right click, another tool) before
         *                    placing
         * @param enterPlaced whether the new piece's own tab opens once it is placed
         * @param alongside   other edits that go in the same undo step as the placing, made from the document as it
         *                    is when the click comes (a machine's tests that now compare with the new circuit)
         */
        public static Extras of(String undoLabel, String hint, String cancelled, boolean enterPlaced,
                                Function<CircuitDocument, List<Command>> alongside) {
            return new Extras(undoLabel, hint, Optional.of(cancelled), enterPlaced, alongside, Optional::empty);
        }

        /**
         * These extras, the click asking {@code newRefusal} first: when it gives a reason, nothing is placed, the
         * reason is told and the tool ends (a converted machine edited between «Crear» and the click).
         */
        public Extras refusingWhen(Supplier<Optional<String>> newRefusal) {
            return new Extras(undoLabel, hint, cancelled, enterPlaced, alongside, newRefusal);
        }

        /** True the first time only, on whichever pane: the piece is placed, or its cancel is told, once. */
        private boolean settle() {
            return settled.compareAndSet(false, true);
        }
    }

    /**
     * Leaves {@code shown} placing {@code bundle}'s piece on every pane (a definition made on the spot: it joins the
     * circuit with the click), the canvas ready for the click or Esc.
     */
    public static void arm(EditorView shown, DefinitionBundle bundle, Extras extras) {
        shown.setToolOnEveryPane(() -> new PlaceDefinitionTool(bundle, extras));
        shown.canvas().requestFocusInWindow();
    }

    public PlaceDefinitionTool(DefinitionBundle bundle, Extras extras) {
        this.extras = Objects.requireNonNull(extras, "extras");
        this.bundle = bundle;
        this.type = SubcircuitTypes.typeOf(bundle.root());
        this.definitions = new CircuitFragment(List.of(), List.of(), List.of(), bundle.all());
    }

    public DefinitionBundle bundle() {
        return bundle;
    }

    @Override
    public void mouseMoved(ToolContext context, CanvasMouseEvent event) {
        hover = event.snapped();
        context.repaint();
    }

    @Override
    protected void place(ToolContext context, CanvasMouseEvent event) {
        OpenDocument openDocument = context.openDocument();
        Component instance = type.newComponent(openDocument.document().newComponentId(), event.snapped(), orientation,
                Map.of(), "");
        Optional<String> refused = extras.refusal.get();
        extras.settle();
        if (refused.isPresent()) {
            context.showNotice(refused.get());
            context.useDefaultTool();
            return;
        }
        List<Command> steps = new ArrayList<>(List.of(new PutDefinitionsCommand(bundle.all()),
                new AddElementsCommand(List.of(instance))));
        steps.addAll(extras.alongside.apply(openDocument.document()));
        openDocument.execute(new CompositeCommand(extras.undoLabel, steps));
        context.selection().select(instance.id());
        if (extras.enterPlaced) {
            context.enterComponent(instance);
        }
        context.componentPlaced(type.id());
        context.repaint();
    }

    @Override
    public String gesturePhrase(ToolContext context) {
        return extras.hint;
    }

    @Override
    public void deactivated(ToolContext context) {
        extras.cancelled.filter(notice -> extras.settle()).ifPresent(context::showNotice);
    }

    @Override
    public boolean keyStrokePressed(ToolContext context, KeyStroke stroke) {
        Optional<Orientation> turned = RotateShortcuts.reoriented(context, stroke, orientation);
        if (turned.isEmpty()) {
            return false;
        }
        orientation = turned.get();
        context.repaint();
        return true;
    }

    public Rotation rotation() {
        return orientation.rotation();
    }

    public Orientation orientation() {
        return orientation;
    }

    @Override
    public void paintOverlay(Graphics2D graphics, ToolContext context) {
        if (hover != null) {
            context.paintGhost(graphics, type.newComponent(PREVIEW_ID, hover, orientation, Map.of(), ""),
                    definitions.registryFor(context.openDocument().registry()));
        }
    }
}
