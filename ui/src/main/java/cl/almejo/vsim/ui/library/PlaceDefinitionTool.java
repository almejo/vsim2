package cl.almejo.vsim.ui.library;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.CompositeCommand;
import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;
import cl.almejo.vsim.ui.tools.PlacingTool;
import cl.almejo.vsim.ui.tools.RotateShortcuts;
import cl.almejo.vsim.ui.tools.ToolContext;

import java.awt.Graphics2D;
import java.util.List;
import java.util.Map;

/**
 * Places an instance of a user definition where the user clicks: the definitions it needs and the instance are one
 * undo step (overview M4-A). A definition the document already has is kept (M4-0 {@code PutDefinitionsCommand}).
 * Shift keeps placing; R / Shift+R rotate; Esc or a right click return to the default tool.
 */
public final class PlaceDefinitionTool extends PlacingTool {

    private static final ElementId PREVIEW_ID = new ElementId("preview");

    private final DefinitionBundle bundle;
    private final ComponentType type;
    private final CircuitFragment definitions;
    private final String cancelNotice;
    private Rotation rotation = Rotation.R0;
    private GridPoint hover;

    public PlaceDefinitionTool(DefinitionBundle bundle) {
        this(bundle, null);
    }

    /**
     * As above, saying {@code cancelNotice} in the status line when Esc or a right click leaves without placing: for
     * a definition made on the spot (a converted or duplicated machine) that exists only if it is placed.
     */
    public PlaceDefinitionTool(DefinitionBundle bundle, String cancelNotice) {
        this.cancelNotice = cancelNotice;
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
        Component instance = type.newComponent(openDocument.document().newComponentId(), event.snapped(), rotation,
                Map.of(), "");
        openDocument.execute(new CompositeCommand("command.add", List.of(
                new PutDefinitionsCommand(bundle.all()), new AddElementsCommand(List.of(instance)))));
        context.selection().select(instance.id());
        context.componentPlaced(type.id());
        context.repaint();
    }

    @Override
    public void mousePressed(ToolContext context, CanvasMouseEvent event) {
        if (event.button() == CanvasMouseEvent.SECONDARY) {
            sayCancelled(context);
        }
        super.mousePressed(context, event);
    }

    @Override
    public boolean keyPressed(ToolContext context, int keyCode, boolean shiftDown) {
        if (keyCode == java.awt.event.KeyEvent.VK_ESCAPE) {
            sayCancelled(context);
        }
        return super.keyPressed(context, keyCode, shiftDown);
    }

    private void sayCancelled(ToolContext context) {
        if (cancelNotice != null) {
            context.showNotice(cancelNotice);
        }
    }

    @Override
    public boolean keyStrokePressed(ToolContext context, javax.swing.KeyStroke stroke) {
        java.util.Optional<Rotation> turned = RotateShortcuts.turned(context, stroke, rotation);
        if (turned.isEmpty()) {
            return false;
        }
        rotation = turned.get();
        context.repaint();
        return true;
    }

    public Rotation rotation() {
        return rotation;
    }

    @Override
    public void paintOverlay(Graphics2D graphics, ToolContext context) {
        if (hover != null) {
            context.paintGhost(graphics, type.newComponent(PREVIEW_ID, hover, rotation, Map.of(), ""),
                    definitions.registryFor(context.openDocument().registry()));
        }
    }
}
