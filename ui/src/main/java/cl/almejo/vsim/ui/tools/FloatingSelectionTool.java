package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.command.MirrorElementsCommand;
import cl.almejo.vsim.core.command.PasteCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.Guide;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.SnapMatch;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.tunnel.TunnelKind;
import cl.almejo.vsim.core.tunnel.Tunnels;
import cl.almejo.vsim.core.wiring.NewContact;
import cl.almejo.vsim.ui.actions.MirrorRules;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.snap.AlignmentLinesPainter;
import cl.almejo.vsim.ui.snap.ContactCache;
import cl.almejo.vsim.ui.snap.ContactDots;
import cl.almejo.vsim.ui.snap.MatchedGuides;
import cl.almejo.vsim.ui.snap.SnappedPlacement;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.geom.Point2D;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A pasted or dropped fragment that floats over the canvas. It is not part of the document until it is committed as
 * one {@link PasteCommand}. It follows the mouse (its origin at the pointer) until the first primary press. If that
 * first press is released without dragging, the fragment is committed right there (one click drops a paste). If it is
 * dragged, the fragment moves with the drag and stays floating; afterwards a press outside it commits and a press on
 * it grabs and drags it. Enter commits; Esc, Delete and Backspace cancel; the user's rotate shortcuts turn it. Leaving the tool any other way (pasting again, choosing another
 * tool) commits it.
 *
 * <p>Ajustar (alignment-guides spec §3.4): where the pointer puts the fragment is snapped to the circuit's parts,
 * guides and grid lines (with the fragment's own types for its bounds) when the tool starts and on every move, and its
 * alignment lines are drawn; {@link #refreshSnap} redoes it from the last raw place, so Enter commits what is shown.
 * Before the lines, a dot marks each point where the fragment would touch a net of the circuit it is not on
 * ({@link ContactDots}); committing adds nothing to that.
 */
public final class FloatingSelectionTool implements Tool {

    /** Extra grid units around the fragment bounds that still count as "on the fragment". */
    public static final double GRAB_MARGIN = 0.5;
    /** A press that moves less than this many grid units before release is a click. */
    public static final double CLICK_TOLERANCE = 0.5;

    private CircuitFragment fragment;
    private final Optional<ComponentType> fromPalette;
    private GridPoint position;
    /** Where the pointer puts the fragment's (0,0) before the magnet. */
    private GridPoint rawPosition;
    private SnappedPlacement snapped;
    private final ContactCache contactCache = new ContactCache();
    /** Where the pointer last was, in grid units, for the pin names of the contacts; empty before it came. */
    private Optional<Point2D> pointer = Optional.empty();
    private GridPoint grabOffset = GridPoint.ORIGIN;
    private boolean following = true;
    private boolean dragging;
    private boolean firstPress;
    private boolean draggedSincePress;
    private Point2D pressPoint;
    private boolean finished;
    private ComponentTypeRegistry types;
    private CanvasCursor shownCursor;

    public FloatingSelectionTool(CircuitFragment fragment, GridPoint position) {
        this(fragment, position, Optional.empty());
    }

    /**
     * A fragment that came from the palette (a user component dragged out of it) reports {@code fromPalette} as
     * placed when it lands; a pasted or duplicated one passes empty and counts for nothing.
     */
    public FloatingSelectionTool(CircuitFragment fragment, GridPoint position, Optional<ComponentType> fromPalette) {
        this.fragment = fragment;
        this.position = position;
        this.rawPosition = position;
        this.fromPalette = fromPalette;
    }

    public CircuitFragment fragment() {
        return fragment;
    }

    /** Where the fragment's (0,0) currently is, in grid units. */
    public GridPoint position() {
        return position;
    }

    @Override
    public boolean followsThePointer() {
        return true;
    }

    @Override
    public String gesturePhrase(ToolContext context) {
        if (finished) {
            return "";
        }
        boolean mirrorable = MirrorRules.mirrorable(fragment.components());
        return fromPalette.map(type -> dropping(Messages.componentName(type), mirrorable, context))
                .orElseGet(() -> mirrorable ? GesturePhrases.pasting(context)
                        : GesturePhrases.pastingWithoutMirror(context));
    }

    private static String dropping(String componentName, boolean mirrorable, ToolContext context) {
        return mirrorable ? GesturePhrases.dropping(componentName, context)
                : GesturePhrases.droppingWithoutMirror(componentName, context);
    }

    /** The document selection is cleared so that nothing but the floating fragment can be acted upon. */
    @Override
    public void activated(ToolContext context) {
        context.selection().clear();
        place(context);
    }

    /** A snap preference, the zoom or the guides changed: the fragment lands again from its last raw place. */
    @Override
    public boolean refreshSnap(ToolContext context) {
        if (finished) {
            return false;
        }
        place(context);
        context.repaint();
        return true;
    }

    @Override
    public List<Guide> snappedGuides() {
        return snapped == null ? List.of() : MatchedGuides.of(snapped.matches());
    }

    @Override
    public void deactivated(ToolContext context) {
        if (!finished) {
            commit(context, false);
        }
    }

    @Override
    public void mouseMoved(ToolContext context, CanvasMouseEvent event) {
        if (finished) {
            return;
        }
        pointer = Optional.of(event.gridPosition());
        if (following) {
            moveTo(context, event.snapped());
        }
        // a press on the fragment grabs it; elsewhere a click fixes it where it is
        CanvasCursor next = following || covers(context, event.gridPosition()) ? CanvasCursor.MOVE
                : CanvasCursor.DEFAULT;
        if (next != shownCursor) {
            shownCursor = next;
            context.setCursor(next);
        }
    }

    @Override
    public void mouseDragged(ToolContext context, CanvasMouseEvent event) {
        if (finished) {
            return;
        }
        pointer = Optional.of(event.gridPosition());
        if (dragging && pressPoint != null && pressPoint.distance(event.gridPosition()) >= CLICK_TOLERANCE) {
            draggedSincePress = true;
        }
        if (following || dragging) {
            moveTo(context, event.snapped());
        }
    }

    @Override
    public void mousePressed(ToolContext context, CanvasMouseEvent event) {
        if (finished || event.button() != CanvasMouseEvent.PRIMARY) {
            return;
        }
        if (following || covers(context, event.gridPosition())) {
            firstPress = following;
            following = false;
            dragging = true;
            draggedSincePress = false;
            pressPoint = event.gridPosition();
            grabOffset = new GridPoint(event.snapped().x() - position.x(), event.snapped().y() - position.y());
        } else {
            commit(context, true);
        }
    }

    @Override
    public void mouseReleased(ToolContext context, CanvasMouseEvent event) {
        if (!dragging) {
            return;
        }
        dragging = false;
        if (firstPress && !draggedSincePress) {
            commit(context, true);
        }
        firstPress = false;
    }

    @Override
    public boolean keyPressed(ToolContext context, int keyCode, boolean shiftDown) {
        if (finished) {
            return false;
        }
        if (keyCode == KeyEvent.VK_ENTER) {
            commit(context, true);
            return true;
        }
        if (keyCode == KeyEvent.VK_ESCAPE || keyCode == KeyEvent.VK_DELETE || keyCode == KeyEvent.VK_BACK_SPACE) {
            finished = true;
            context.repaint();
            context.useDefaultTool();
            return true;
        }
        return false;
    }

    /**
     * The user's rotate shortcuts turn the whole floating fragment a quarter turn, the way Girar turns a selection (it
     * keeps its top-left where it was), and the mirror shortcuts mirror it as a group (nothing happens while it holds a
     * part that cannot be mirrored); nothing reaches the document until it is dropped, so it is still one undo step.
     */
    @Override
    public boolean keyStrokePressed(ToolContext context, javax.swing.KeyStroke stroke) {
        if (finished) {
            return false;
        }
        Optional<Boolean> clockwise = RotateShortcuts.clockwise(context, stroke);
        Optional<MirrorElementsCommand.Direction> mirror = RotateShortcuts.mirror(context, stroke);
        if (clockwise.isEmpty() && mirror.isEmpty()) {
            return false;
        }
        if (clockwise.isPresent()) {
            fragment = fragment.rotated(clockwise.get(), types(context));
        } else if (MirrorRules.mirrorable(fragment.components())) {
            fragment = fragment.mirrored(mirror.get(), types(context));
        } else {
            return true; // a screen in the group cannot be mirrored: the key does nothing
        }
        place(context);
        context.repaint();
        return true;
    }

    @Override
    public void paintOverlay(Graphics2D graphics, ToolContext context) {
        if (finished) {
            return;
        }
        // a pasted salida shows the colour it will have: its entrada's in the circuit, else a pasted entrada's
        Map<String, Integer> tunnelColors = hasSalida()
                ? Tunnels.colorsByName(context.openDocument().document(), fragment.components()) : Map.of();
        for (DocumentElement element : fragment.elements()) {
            context.paintGhost(graphics, element.translate(position.x(), position.y()), types(context), tunnelColors);
        }
        ContactDots.paint(graphics, context, contacts(context), pointer);
        if (snapped != null) {
            AlignmentLinesPainter.paint(graphics, context, snapped.box(), snapped.matches());
        }
    }

    /**
     * The points where the fragment, put down where it is, would join two nets of the circuit that are not joined
     * today, or itself to the circuit (spec §3.7); none once it is committed or cancelled.
     */
    List<NewContact> contacts(ToolContext context) {
        if (finished) {
            return List.of();
        }
        return contactCache.contacts(context.openDocument().document(), types(context), fragment.elements(),
                position.x(), position.y(), Set.of());
    }

    /** True when the fragment holds a salida: only its ghost needs the circuit's tunnel colours. */
    private boolean hasSalida() {
        return fragment.components().stream()
                .anyMatch(component -> Tunnels.kindOf(component).orElse(null) == TunnelKind.EXIT);
    }

    @Override
    public Cursor cursor() {
        return Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR);
    }

    private void moveTo(ToolContext context, GridPoint pointer) {
        rawPosition = new GridPoint(pointer.x() - grabOffset.x(), pointer.y() - grabOffset.y());
        GridPoint before = position;
        List<SnapMatch> linesBefore = snapped == null ? List.of() : snapped.matches();
        place(context);
        if (!position.equals(before) || !linesBefore.equals(snapped.matches())) {
            context.repaint();
        }
    }

    /** Puts the fragment where the magnet takes {@link #rawPosition}. */
    private void place(ToolContext context) {
        snapped = SnappedPlacement.ofFragment(context, fragment, types(context), rawPosition);
        position = snapped.position();
    }

    private boolean covers(ToolContext context, Point2D gridPoint) {
        Bounds bounds = fragment.bounds(types(context));
        return gridPoint.getX() >= position.x() + bounds.x() - GRAB_MARGIN
                && gridPoint.getX() <= position.x() + bounds.maximumX() + GRAB_MARGIN
                && gridPoint.getY() >= position.y() + bounds.y() - GRAB_MARGIN
                && gridPoint.getY() <= position.y() + bounds.maximumY() + GRAB_MARGIN;
    }

    /** The document's types plus the fragment's own definitions (it is not pasted yet). */
    private ComponentTypeRegistry types(ToolContext context) {
        if (types == null) {
            types = fragment.registryFor(context.openDocument().registry());
        }
        return types;
    }

    /** Adds the fragment as one undo step and selects it; {@code switchTool} is false when called on deactivation. */
    private void commit(ToolContext context, boolean switchTool) {
        finished = true;
        if (!fragment.isEmpty()) {
            PasteCommand command = new PasteCommand(fragment, position);
            context.openDocument().execute(command);
            context.selection().set(command.pastedIds());
            fromPalette.map(ComponentType::id).ifPresent(context::componentPlaced);
        }
        context.repaint();
        if (switchTool) {
            context.useDefaultTool();
        }
    }
}
