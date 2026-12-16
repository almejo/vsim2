package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ElementBounds;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.Frame;
import cl.almejo.vsim.core.document.StickyNote;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.minimap.MapItem;
import cl.almejo.vsim.ui.minimap.MapLine;
import cl.almejo.vsim.ui.minimap.MapSnapshot;
import cl.almejo.vsim.ui.minimap.RebuiltMapContent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * The boxes the minimap and the edge arrows need from one document: parts, frames, notes and free texts as items and
 * wires as lines, from {@link ElementBounds} (a free text from {@link DrawnBounds}). Built again only when the document
 * or its structure revision changes (switch clicks and other live values do not), so a repaint never walks the
 * elements. One per pane, as {@code CrossingCache} is one per renderer: nothing static keeps a closed document alive.
 * EDT only.
 */
public final class ElementBoxes extends RebuiltMapContent {

    private final Supplier<OpenDocument> source;
    private OpenDocument builtFor;
    private long builtAtRevision = -1;

    /** @param source the document the pane shows now, read at each use */
    public ElementBoxes(Supplier<OpenDocument> source) {
        this.source = Objects.requireNonNull(source, "source");
    }

    @Override
    protected Optional<MapSnapshot> rebuiltIfChanged() {
        OpenDocument open = source.get();
        long current = open.document().structureRevision();
        if (open == builtFor && current == builtAtRevision) {
            return Optional.empty();
        }
        builtFor = open;
        builtAtRevision = current;
        List<MapItem> items = buildItems(open.document(), open.registry());
        List<MapLine> lines = buildLines(open.document());
        return Optional.of(new MapSnapshot(items, lines, extentOf(open, items)));
    }

    /**
     * The parts, frames, notes and free texts as items. A free text is as big as the canvas draws it (a label has no
     * size of its own), so a long text is a box on the map and counts in the extent.
     */
    private static List<MapItem> buildItems(CircuitDocument document, ComponentTypeRegistry registry) {
        List<MapItem> items = new ArrayList<>();
        for (Component component : document.components()) {
            items.add(item(MapItem.Kind.PART, component, nameOf(component, registry), registry));
        }
        for (Frame frame : document.frames()) {
            items.add(item(MapItem.Kind.FRAME, frame, frame.title(), registry));
        }
        for (StickyNote note : document.stickyNotes()) {
            items.add(item(MapItem.Kind.NOTE, note, "", registry));
        }
        for (TextLabel label : document.labels()) {
            items.add(new MapItem(MapItem.Kind.NOTE, DrawnBounds.of(label, registry), ""));
        }
        return items;
    }

    private static List<MapLine> buildLines(CircuitDocument document) {
        return document.wires().stream().map(wire -> new MapLine(wire.start(), wire.end())).toList();
    }

    /** The box around every item and every wire. */
    private static Optional<Bounds> extentOf(OpenDocument open, List<MapItem> items) {
        return Stream.concat(items.stream().map(MapItem::bounds),
                        open.document().wires().stream().map(wire -> ElementBounds.of(wire, open.registry())))
                .reduce(Bounds::union);
    }

    /**
     * What hovering the map calls a part: its label, else the name its type has in the palette («Interruptor», «NAND»,
     * a user component's name). Worked out once per structure revision, with the items.
     */
    private static String nameOf(Component component, ComponentTypeRegistry registry) {
        if (!component.label().isEmpty()) {
            return component.label();
        }
        return registry.findTypeOf(component)
                .map(type -> Messages.componentName(type, component.parameters()))
                .orElseGet(() -> Messages.componentName(component.typeId(), component.parameters()));
    }

    private static MapItem item(MapItem.Kind kind, DocumentElement element, String name,
                                ComponentTypeRegistry registry) {
        return new MapItem(kind, ElementBounds.of(element, registry), name);
    }
}
