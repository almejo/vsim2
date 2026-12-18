package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.tunnel.Tunnels;
import cl.almejo.vsim.ui.memory.MemoryNames;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.ComponentDrawing;
import cl.almejo.vsim.ui.paint.PainterRegistry;

import java.awt.Font;
import java.awt.geom.Rectangle2D;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Where everything of a circuit is drawn, so a paint of a piece of it looks only at what is near: a frame may be
 * painted in several pieces and none of them walks the circuit. Also what else a paint would have to walk it for:
 * each part's type with its parameters, the memories' names and the tunnels' colours. Good for one revision of one
 * document (and one label font); any change to the document, a click included, makes it again, so nothing stale is
 * kept.
 */
final class DrawnPlaces {

    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    /** Document pixels around a part that may still show: its pins' dots and rings, its shadow and its outlines. */
    private static final double PART_MARGIN = UNIT + 3;
    /** The same around a wire and around a junction. */
    private static final double LINE_MARGIN = UNIT;

    /**
     * A part: its {@code type} with its parameters, the {@code area} it fills ({@link SelectionArea}), all it draws
     * with its margin ({@code drawn}), its {@code name} when it is a memory (RAM2 is RAM2 whatever else is painted)
     * and its label.
     */
    record Part(Component component, ComponentType type, Rectangle2D area, Rectangle2D drawn, String name,
                Optional<Label> label) {
    }

    /** A part's label and all it may draw. */
    record Label(LabelLayout.PlacedText text, Rectangle2D drawn) {

        static Optional<Label> of(ComponentType type, Component component) {
            return LabelLayout.componentLabel(type, component).map(text -> new Label(text, grown(text.bounds(),
                    text.width() * InkBounds.TEXT_SLACK + PART_MARGIN, PART_MARGIN)));
        }
    }

    private final CircuitDocument document;
    private final long revision;
    private final Font labelFont;
    private final ComponentTypeRegistry registry;
    private final PainterRegistry painters;
    private final PlaceGrid<Wire> wires = new PlaceGrid<>();
    private final PlaceGrid<GridPoint> junctions = new PlaceGrid<>();
    private final PlaceGrid<Part> parts = new PlaceGrid<>();
    private final PlaceGrid<Label> labels = new PlaceGrid<>();
    private final Map<ElementId, Part> partsById = new HashMap<>();
    private final Map<String, Integer> tunnelColors;

    DrawnPlaces(CircuitDocument document, Collection<GridPoint> junctions, ComponentTypeRegistry registry,
                PainterRegistry painters) {
        this.document = document;
        this.revision = document.revision();
        this.labelFont = LabelLayout.font();
        this.registry = registry;
        this.painters = painters;
        this.tunnelColors = Tunnels.colorsByName(document);
        for (Wire wire : document.wires()) {
            wires.add(wire, grown(inPixels(Bounds.of(wire.start(), wire.end())), LINE_MARGIN, LINE_MARGIN));
        }
        for (GridPoint junction : junctions) {
            this.junctions.add(junction, grown(new Rectangle2D.Double(junction.x() * UNIT, junction.y() * UNIT, 0, 0),
                    LINE_MARGIN, LINE_MARGIN));
        }
        MemoryNames.Numbering names = new MemoryNames.Numbering();
        for (Component component : document.components()) {
            Part part = partOf(component, names.nameOf(component));
            parts.add(part, part.drawn());
            partsById.put(component.id(), part);
            part.label().ifPresent(label -> labels.add(label, label.drawn()));
        }
    }

    /** Whether these are still the places of {@code other}. */
    boolean areOf(CircuitDocument other) {
        return document == other && revision == other.revision() && labelFont.equals(LabelLayout.font());
    }

    private Part partOf(Component component, String name) {
        ComponentType type = registry.typeOf(component);
        Rectangle2D area = SelectionArea.of(type, component);
        return new Part(component, type, area, grown(area.createUnion(inkOf(type, component, area)), PART_MARGIN,
                PART_MARGIN), name, Label.of(type, component));
    }

    /** What {@code component} draws: a component's own shape may have texts and pin names outside its box. */
    private Rectangle2D inkOf(ComponentType type, Component component, Rectangle2D area) {
        if (SubcircuitTypes.definitionOf(type).isEmpty()) {
            return area;
        }
        return InkBounds.of(graphics -> ComponentDrawing.paint(graphics, type, component, VisibleState.NONE,
                ColorScheme.LIGHT, painters));
    }

    private static Rectangle2D inPixels(Bounds bounds) {
        return new Rectangle2D.Double(bounds.x() * UNIT, bounds.y() * UNIT, bounds.width() * UNIT,
                bounds.height() * UNIT);
    }

    private static Rectangle2D grown(Rectangle2D box, double marginX, double marginY) {
        return new Rectangle2D.Double(box.getX() - marginX, box.getY() - marginY, box.getWidth() + 2 * marginX,
                box.getHeight() + 2 * marginY);
    }

    /** The wires that may show in {@code area} (document pixels; null for everything), in the document's order. */
    List<Wire> wiresIn(Rectangle2D area) {
        return wires.touching(area);
    }

    List<GridPoint> junctionsIn(Rectangle2D area) {
        return junctions.touching(area);
    }

    /** The parts that may show in {@code area}, in the document's order, as {@code state} shows them. */
    List<Part> partsIn(RenderState state, Rectangle2D area) {
        if (state.previewedParts().isEmpty()) {
            return parts.touching(area);
        }
        return previewed(state).stream().filter(part -> area == null || part.drawn().intersects(area)).toList();
    }

    /** The labels that may show in {@code area}, as {@code state} shows their parts. */
    List<Label> labelsIn(RenderState state, Rectangle2D area) {
        if (state.previewedParts().isEmpty()) {
            return labels.touching(area);
        }
        return previewed(state).stream().flatMap(part -> part.label().stream())
                .filter(label -> area == null || label.drawn().intersects(area)).toList();
    }

    /** Every part, those a gesture is moving or changing as their previews; then the whole pane is painted. */
    private List<Part> previewed(RenderState state) {
        return parts.all().stream().map(part -> shown(state, part)).toList();
    }

    private Part shown(RenderState state, Part part) {
        Component preview = state.shown(part.component());
        return preview == part.component() ? part : partOf(preview, part.name());
    }

    /** The part of {@code component} as {@code state} shows it. */
    Part partOf(RenderState state, Component component) {
        Part part = partsById.get(component.id());
        return part == null ? partOf(state.shown(component), component.label()) : shown(state, part);
    }

    Map<String, Integer> tunnelColors() {
        return tunnelColors;
    }

    /** For tests: how many wires and parts were compared with an area so far. */
    int lookedAt() {
        return wires.lookedAt() + parts.lookedAt();
    }
}
