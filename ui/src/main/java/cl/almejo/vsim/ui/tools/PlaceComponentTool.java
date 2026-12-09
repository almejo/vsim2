package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Guide;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.wiring.NewContact;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.snap.AlignmentLinesPainter;
import cl.almejo.vsim.ui.snap.ContactCache;
import cl.almejo.vsim.ui.snap.ContactDots;
import cl.almejo.vsim.ui.snap.MatchedGuides;
import cl.almejo.vsim.ui.snap.SnappedPlacement;

import javax.swing.KeyStroke;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Places a component where the user clicks, then returns to the default tool (Shift keeps placing). Ajustar
 * (alignment-guides spec §3.4): the ghost is snapped to the circuit's parts, guides and grid lines and shows its
 * alignment lines; a press places it where the magnet takes the press point (the ghost's place when the pointer has
 * not moved), and the rotate shortcuts or {@link #refreshSnap} redo the ghost from the last raw point. A dot marks each point where
 * the ghost would touch a net of the circuit ({@link ContactDots}), before the lines.
 */
public final class PlaceComponentTool extends PlacingTool {

    private static final ElementId PREVIEW_ID = new ElementId("preview");

    private final ComponentType type;
    /** A palette preset's parameters (NAND: {@code negate}) on top of the type's defaults; empty for a type. */
    private final Map<String, Object> presetParameters;
    private Orientation orientation = Orientation.UPRIGHT;
    private GridPoint hover;
    /** The grid point under the pointer before the magnet. */
    private GridPoint rawHover;
    private SnappedPlacement snapped;
    private final ContactCache contactCache = new ContactCache();
    /** Where the pointer last was, in grid units, for the pin names of the contacts. */
    private Point2D pointer;

    public PlaceComponentTool(ComponentType type) {
        this(type, Map.of());
    }

    /** Places {@code type} with {@code presetParameters} set: the palette's NAND is an AND with «Negar salida». */
    public PlaceComponentTool(ComponentType type, Map<String, Object> presetParameters) {
        this.type = type;
        this.presetParameters = Map.copyOf(presetParameters);
    }

    public Rotation rotation() {
        return orientation.rotation();
    }

    public Orientation orientation() {
        return orientation;
    }

    @Override
    public String gesturePhrase(ToolContext context) {
        String name = Messages.componentName(type, presetParameters);
        return mirrorable() ? GesturePhrases.placing(name, context)
                : GesturePhrases.placingWithoutMirror(name, context);
    }

    @Override
    public void mouseMoved(ToolContext context, CanvasMouseEvent event) {
        rawHover = event.snapped();
        pointer = event.gridPosition();
        snapHover(context);
        context.repaint();
    }

    @Override
    public boolean refreshSnap(ToolContext context) {
        if (rawHover == null) {
            return false;
        }
        snapHover(context);
        context.repaint();
        return true;
    }

    @Override
    public List<Guide> snappedGuides() {
        return snapped == null ? List.of() : MatchedGuides.of(snapped.matches());
    }

    /** For tests: where the ghost is (after the magnet), or null before the pointer came over the canvas. */
    GridPoint hover() {
        return hover;
    }

    private void snapHover(ToolContext context) {
        snapped = ComponentPlacement.snapped(context, type, presetParameters, rawHover, orientation);
        hover = snapped.position();
    }

    @Override
    protected void place(ToolContext context, CanvasMouseEvent event) {
        if (!event.snapped().equals(rawHover)) {
            rawHover = event.snapped();
            snapHover(context);
        }
        ComponentPlacement.place(context, type, presetParameters, hover, orientation);
    }

    /** A part that cannot be mirrored (a screen) takes the mirror keys and keeps its orientation. */
    private Optional<Orientation> mirroredIfAllowed(ToolContext context, KeyStroke stroke) {
        return RotateShortcuts.mirrored(context, stroke, orientation)
                .map(mirrored -> mirrorable() ? mirrored : orientation);
    }

    private boolean mirrorable() {
        return StandardComponentTypes.isMirrorable(type.id());
    }

    @Override
    public boolean keyStrokePressed(ToolContext context, KeyStroke stroke) {
        Optional<Orientation> turned = RotateShortcuts.turned(context, stroke, orientation)
                .or(() -> mirroredIfAllowed(context, stroke));
        if (turned.isEmpty()) {
            return false;
        }
        orientation = turned.get();
        if (rawHover != null) {
            snapHover(context);
        }
        context.repaint();
        return true;
    }

    @Override
    public void paintOverlay(Graphics2D graphics, ToolContext context) {
        if (hover != null) {
            context.paintGhost(graphics, ghost(context));
            ContactDots.paint(graphics, context, contacts(context), Optional.ofNullable(pointer));
            AlignmentLinesPainter.paint(graphics, context, snapped.box(), snapped.matches());
        }
    }

    private Component ghost(ToolContext context) {
        return ComponentPlacement.newPart(context, type, PREVIEW_ID, hover, orientation, presetParameters);
    }

    /**
     * The points where the ghost, placed where it is, would join two nets of the circuit that are not joined today
     * (spec §3.7); none before the pointer came over the canvas.
     */
    List<NewContact> contacts(ToolContext context) {
        if (hover == null) {
            return List.of();
        }
        return contactCache.contacts(context.openDocument().document(), context.openDocument().registry(),
                List.of(ghost(context)), 0, 0, Set.of());
    }
}
