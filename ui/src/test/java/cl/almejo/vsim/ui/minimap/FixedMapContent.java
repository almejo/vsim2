package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;

import java.util.List;
import java.util.Optional;

/** A {@link MapContent} fixed for a test: the extent is the union of every item and line, as a real content's. */
record FixedMapContent(long revision, List<MapItem> items, List<MapLine> lines) implements MapContent {

    @Override
    public Optional<Bounds> extent() {
        Optional<Bounds> fromItems = items.stream().map(MapItem::bounds).reduce(Bounds::union);
        Optional<Bounds> fromLines = lines.stream().map(line -> Bounds.of(line.start(), line.end()))
                .reduce(Bounds::union);
        return fromItems.map(bounds -> fromLines.map(bounds::union).orElse(bounds)).or(() -> fromLines);
    }
}
