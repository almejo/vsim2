package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.geom.Point2D;
import java.util.Comparator;
import java.util.Optional;

/**
 * What hovering the map says (spec §1): the problem under the pointer, else the part, followed by the frame it lies in
 * («AND · Entradas»); only the frame's title over an empty spot of a frame; nothing elsewhere. The innermost part and
 * frame win where several overlap.
 */
final class MapNames {

    private MapNames() {
    }

    /**
     * The name of what lies at {@code grid} (grid units) on {@code host}'s map, counting anything within {@code slack}
     * grid units as under the pointer; empty when there is nothing named there.
     */
    static String under(MapHost host, Point2D grid, double slack) {
        Optional<String> problem = host.problems().stream()
                .filter(candidate -> near(candidate.bounds(), grid, slack))
                .map(MapProblem::text).findFirst();
        Optional<String> first = problem.or(() -> innermost(host, MapItem.Kind.PART, grid, slack));
        Optional<String> frame = innermost(host, MapItem.Kind.FRAME, grid, slack);
        if (first.isPresent() && frame.isPresent() && !first.get().equals(frame.get())) {
            return Messages.format("minimap.hover.inFrame", first.get(), frame.get());
        }
        return first.or(() -> frame).orElse("");
    }

    private static Optional<String> innermost(MapHost host, MapItem.Kind kind, Point2D grid, double slack) {
        return host.content().items().stream()
                .filter(item -> item.kind() == kind && !item.name().isBlank() && near(item.bounds(), grid, slack))
                .min(Comparator.comparingLong(item -> (long) item.bounds().width() * item.bounds().height()))
                .map(MapItem::name);
    }

    private static boolean near(Bounds bounds, Point2D grid, double slack) {
        return grid.getX() >= bounds.x() - slack && grid.getX() <= bounds.maximumX() + slack
                && grid.getY() >= bounds.y() - slack && grid.getY() <= bounds.maximumY() + slack;
    }
}
