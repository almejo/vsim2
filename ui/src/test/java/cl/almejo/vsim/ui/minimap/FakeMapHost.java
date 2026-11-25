package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.ui.canvas.Viewport;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A {@link MapHost} for the widget tests: a pane of a fixed size at zoom 1 (8 px per grid unit, the grid origin in
 * the pane's top-left), items added by hand, and a record of the travels and repaints the widgets asked for.
 */
final class FakeMapHost implements MapHost {

    final List<MapItem> items = new ArrayList<>();
    final List<Bounds> travelled = new ArrayList<>();
    List<MapProblem> problems = List.of();
    Optional<Rectangle> presentPanel = Optional.empty();
    int repaints;
    boolean toolOwnsThePointer;
    private final Viewport viewport = new Viewport();
    private final Dimension size;

    FakeMapHost(Dimension size) {
        this.size = size;
    }

    @Override
    public Viewport viewport() {
        return viewport;
    }

    @Override
    public Dimension size() {
        return size;
    }

    @Override
    public MapContent content() {
        return new MapContent() {
            @Override
            public long revision() {
                return items.size();
            }

            @Override
            public List<MapItem> items() {
                return items;
            }

            @Override
            public List<MapLine> lines() {
                return List.of();
            }

            @Override
            public Optional<Bounds> extent() {
                Bounds extent = null;
                for (MapItem item : items) {
                    extent = extent == null ? item.bounds() : extent.union(item.bounds());
                }
                return Optional.ofNullable(extent);
            }
        };
    }

    @Override
    public List<MapProblem> problems() {
        return problems;
    }

    @Override
    public void travelTo(Bounds bounds) {
        travelled.add(bounds);
    }

    @Override
    public void repaint() {
        repaints++;
    }

    @Override
    public boolean toolOwnsThePointer() {
        return toolOwnsThePointer;
    }

    @Override
    public Optional<Rectangle> presentPanelArea() {
        return presentPanel;
    }

    /** A 4 x 4 part with its top-left at ({@code x}, {@code y}). */
    FakeMapHost part(int x, int y) {
        return item(MapItem.Kind.PART, new Bounds(x, y, 4, 4), "");
    }

    FakeMapHost item(MapItem.Kind kind, Bounds bounds, String name) {
        items.add(new MapItem(kind, bounds, name));
        return this;
    }
}
