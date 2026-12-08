package cl.almejo.vsim.core.command;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ElementBounds;
import cl.almejo.vsim.core.component.standard.MultiBitOrientation;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Frame;
import cl.almejo.vsim.core.document.StickyNote;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Mirrors components, wires, text labels, frames and sticky notes as a group about the vertical ({@link
 * Direction#HORIZONTAL}, left to right) or horizontal ({@link Direction#VERTICAL}, top to bottom) axis through the
 * centre of their bounds. The axis is the exact centre (in half units, so it always reflects grid points onto grid
 * points) and a reflection keeps the bounds of the group, so mirroring twice gives back the very same elements, and
 * unlike a turn it needs no pivot nudged onto the grid.
 * <p>
 * A part flips its mirror ({@link Orientation#screenMirrorHorizontal}) and moves to {@link Orientation#originIn} its
 * reflected box; its texts are drawn upright by the painters. A Switch or LED never carries a mirror: its pin goes to
 * the reflected side ({@link MultiBitOrientation}). Text labels move but keep their text; a sticky note's whole paper
 * is reflected. Wires are not merged (like a move). Elements that look the same afterwards (a lone text label) are
 * left untouched, and if none changes the document is not touched at all.
 */
public final class MirrorElementsCommand implements Command {

    /** The axis a mirror flips about. */
    public enum Direction {
        /** Left to right: about a vertical axis; x becomes the mirror of x. */
        HORIZONTAL,
        /** Top to bottom: about a horizontal axis; y becomes the mirror of y. */
        VERTICAL
    }

    private final List<ElementId> ids;
    private final Mirroring mirroring;
    private List<DocumentElement> previous = List.of();

    public MirrorElementsCommand(Collection<ElementId> ids, Direction direction, ComponentTypeRegistry registry) {
        this.ids = List.copyOf(ids);
        this.mirroring = new Mirroring(direction, registry);
    }

    /** Whether applying this command now would change {@code document} (a lone text label on the axis does not). */
    public boolean changes(CircuitDocument document) {
        return !mirrored(document).isEmpty();
    }

    @Override
    public void apply(CircuitDocument document) {
        List<Mirror> mirrored = mirrored(document);
        previous = mirrored.stream().map(Mirror::before).toList();
        if (mirrored.isEmpty()) {
            return;
        }
        document.batch(() -> mirrored.forEach(change -> document.replace(change.after())));
    }

    /**
     * {@code elements} mirrored as a group, exactly as the command would mirror them in a document, in the same order
     * (an element that looks the same afterwards comes back as it was). For a floating selection.
     */
    public static List<DocumentElement> mirroredGroup(List<DocumentElement> elements, Direction direction,
                                                      ComponentTypeRegistry registry) {
        Map<DocumentElement, DocumentElement> after = new IdentityHashMap<>();
        new Mirroring(direction, registry).mirroredElements(elements)
                .forEach(mirror -> after.put(mirror.before(), mirror.after()));
        return elements.stream().map(element -> after.getOrDefault(element, element)).toList();
    }

    private List<Mirror> mirrored(CircuitDocument document) {
        return mirroring.mirroredElements(ids.stream().map(document::element).flatMap(Optional::stream).toList());
    }

    @Override
    public void revert(CircuitDocument document) {
        document.batch(() -> previous.forEach(document::replace));
    }

    @Override
    public String description() {
        return "command.mirror";
    }

    /** The line of reflection: twice the coordinate of the group's centre, so reflecting is an exact integer sum. */
    private record Axis(Direction direction, int doubledCentre) {

        Axis(Direction direction, Bounds bounds) {
            this(direction, direction == Direction.HORIZONTAL ? 2 * bounds.x() + bounds.width()
                    : 2 * bounds.y() + bounds.height());
        }

        boolean horizontal() {
            return direction == Direction.HORIZONTAL;
        }

        GridPoint reflect(GridPoint point) {
            return horizontal() ? new GridPoint(doubledCentre - point.x(), point.y())
                    : new GridPoint(point.x(), doubledCentre - point.y());
        }

        Bounds reflect(Bounds box) {
            return horizontal() ? new Bounds(doubledCentre - box.maximumX(), box.y(), box.width(), box.height())
                    : new Bounds(box.x(), doubledCentre - box.maximumY(), box.width(), box.height());
        }

        Orientation reflect(Orientation orientation) {
            return horizontal() ? orientation.screenMirrorHorizontal() : orientation.screenMirrorVertical();
        }
    }

    /** What a mirror needs to know: the direction and the registry that gives the boxes of the parts. */
    private record Mirroring(Direction direction, ComponentTypeRegistry registry) {

        List<Mirror> mirroredElements(List<DocumentElement> elements) {
            boolean holdsAScreen = elements.stream().anyMatch(element -> element instanceof Component component
                    && !StandardComponentTypes.isMirrorable(component.typeId()));
            Optional<Bounds> bounds = holdsAScreen ? Optional.empty() : boundsOf(elements);
            if (bounds.isEmpty()) {
                return List.of();
            }
            Axis axis = new Axis(direction, bounds.get());
            List<Mirror> mirrored = new ArrayList<>();
            for (DocumentElement element : elements) {
                DocumentElement reflected = reflected(element, axis);
                if (!reflected.equals(element)) {
                    mirrored.add(new Mirror(element, reflected));
                }
            }
            return mirrored;
        }

        /** The bounds of the group; a Switch or LED counts as {@link MultiBitOrientation#mirrorBox}. */
        private Optional<Bounds> boundsOf(List<DocumentElement> elements) {
            Bounds result = null;
            for (DocumentElement element : elements) {
                Bounds bounds = element instanceof Component component && MultiBitOrientation.hasSide(component)
                        ? MultiBitOrientation.mirrorBox(component, typeOf(component),
                                direction == Direction.HORIZONTAL)
                        : ElementBounds.of(element, registry);
                result = result == null ? bounds : result.union(bounds);
            }
            return Optional.ofNullable(result);
        }

        private DocumentElement reflected(DocumentElement element, Axis axis) {
            return switch (element) {
                case Component component when MultiBitOrientation.hasSide(component) ->
                        MultiBitOrientation.mirroredAbout(component, typeOf(component), axis::reflect,
                                axis.horizontal());
                case Component component -> mirroredPart(component, axis);
                case Wire wire -> wire.withEndpoints(axis.reflect(wire.start()), axis.reflect(wire.end()));
                case TextLabel label -> label.placed(label.id(), axis.reflect(label.position()));
                case Frame frame -> mirroredFrame(frame, axis);
                case StickyNote note -> mirroredNote(note, axis);
            };
        }

        private Component mirroredPart(Component component, Axis axis) {
            ComponentType type = typeOf(component);
            Orientation after = axis.reflect(component.orientation());
            GridPoint origin = after.originIn(axis.reflect(type.bounds(component)));
            return component.withOrientation(after).withPosition(origin);
        }

        private Frame mirroredFrame(Frame frame, Axis axis) {
            Bounds box = axis.reflect(new Bounds(frame.topLeft().x(), frame.topLeft().y(), frame.width(),
                    frame.height()));
            return frame.withRectangle(new GridPoint(box.x(), box.y()), frame.width(), frame.height());
        }

        private StickyNote mirroredNote(StickyNote note, Axis axis) {
            Bounds box = axis.reflect(new Bounds(note.position().x(), note.position().y(), note.visibleWidth(),
                    note.visibleHeight()));
            return note.placed(note.id(), new GridPoint(box.x(), box.y()));
        }

        private ComponentType typeOf(Component component) {
            return registry.typeOf(component);
        }
    }

    private record Mirror(DocumentElement before, DocumentElement after) {
    }
}
