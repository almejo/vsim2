package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ElementBounds;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.Frame;
import cl.almejo.vsim.core.document.StickyNote;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.minimap.MapContent;
import cl.almejo.vsim.ui.minimap.MapItem;
import cl.almejo.vsim.ui.minimap.MapLine;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The boxes the minimap and the edge arrows need from one document: parts, frames, notes and free texts as items and
 * wires as lines, from {@link ElementBounds}. Built again only when the document or its structure revision changes
 * (switch clicks and other live values do not), so a repaint never walks the elements. One per pane, as
 * {@code CrossingCache} is one per renderer: nothing static keeps a closed document alive. EDT only.
 */
public final class ElementBoxes implements MapContent {

    private final Supplier<OpenDocument> source;
    private OpenDocument builtFor;
    private long builtAtRevision = -1;
    private long generation;
    private List<MapItem> items = List.of();
    private List<MapLine> lines = List.of();
    private Optional<Bounds> extent = Optional.empty();

    /** @param source the document the pane shows now, read at each use */
    public ElementBoxes(Supplier<OpenDocument> source) {
        this.source = Objects.requireNonNull(source, "source");
    }

    /** Grows with every rebuild, so it tells two documents apart even when their own revisions are equal. */
    @Override
    public long revision() {
        refresh();
        return generation;
    }

    @Override
    public List<MapItem> items() {
        refresh();
        return items;
    }

    @Override
    public List<MapLine> lines() {
        refresh();
        return lines;
    }

    @Override
    public Optional<Bounds> extent() {
        refresh();
        return extent;
    }

    private void refresh() {
        OpenDocument open = source.get();
        long current = open.document().structureRevision();
        if (open == builtFor && current == builtAtRevision) {
            return;
        }
        CircuitDocument document = open.document();
        ComponentTypeRegistry registry = open.registry();
        List<MapItem> builtItems = new ArrayList<>();
        for (Component component : document.components()) {
            builtItems.add(item(MapItem.Kind.PART, component, nameOf(component, registry), registry));
        }
        for (Frame frame : document.frames()) {
            builtItems.add(item(MapItem.Kind.FRAME, frame, frame.title(), registry));
        }
        for (StickyNote note : document.stickyNotes()) {
            builtItems.add(item(MapItem.Kind.NOTE, note, "", registry));
        }
        for (TextLabel label : document.labels()) {
            builtItems.add(item(MapItem.Kind.NOTE, label, "", registry));
        }
        List<MapLine> builtLines = new ArrayList<>();
        Bounds around = null;
        for (MapItem builtItem : builtItems) {
            around = union(around, builtItem.bounds());
        }
        for (Wire wire : document.wires()) {
            builtLines.add(new MapLine(wire.start(), wire.end()));
            around = union(around, ElementBounds.of(wire, registry));
        }
        items = List.copyOf(builtItems);
        lines = List.copyOf(builtLines);
        extent = Optional.ofNullable(around);
        builtFor = open;
        builtAtRevision = current;
        generation++;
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

    private static Bounds union(Bounds accumulated, Bounds next) {
        return accumulated == null ? next : accumulated.union(next);
    }
}
