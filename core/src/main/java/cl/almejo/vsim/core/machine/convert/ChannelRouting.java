package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.geometry.GridPoint;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The wires of a channel: nets that go from a source on its left to a target on its right, each as a straight wire
 * when both are on the same row, else as a horizontal wire to its own vertical track, the track, and a horizontal wire
 * to the target.
 * <p>
 * A point where a wire ends joins every wire that passes over it (crossing wires do not join), so the only danger is
 * two nets' horizontal wires on one row: the source of one on the row where another arrives. The one leaving there gets
 * the track to the left of the one arriving, so the two wires never touch. When two nets would each need the other's
 * track first (one leaves where the other arrives and the other way round) there is no order, and the caller moves one
 * side a row and tries again. Sources must be on distinct rows, and so must targets.
 */
final class ChannelRouting {

    /** One net to route: where it leaves the left side and where it arrives on the right. */
    record Connection(GridPoint source, GridPoint target) {

        boolean straight() {
            return source.y() == target.y();
        }
    }

    private ChannelRouting() {
    }

    /**
     * The track of each connection (by index; -1 for a straight one), 0 being the leftmost, or empty when no order of
     * tracks keeps the nets apart.
     */
    static Optional<int[]> tracks(List<Connection> connections) {
        int count = connections.size();
        int[] tracks = new int[count];
        List<Integer> pending = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            tracks[index] = -1;
            if (!connections.get(index).straight()) {
                pending.add(index);
            }
        }
        int next = 0;
        while (!pending.isEmpty()) {
            Optional<Integer> free = pending.stream().filter(index -> mayGoNext(index, pending, connections))
                    .findFirst();
            if (free.isEmpty()) {
                return Optional.empty();
            }
            tracks[free.get()] = next++;
            pending.remove(free.get());
        }
        return Optional.of(tracks);
    }

    /** Whether no pending net leaves on the row where {@code index} arrives (that one must take an earlier track). */
    private static boolean mayGoNext(int index, List<Integer> pending, List<Connection> connections) {
        int arrivalRow = connections.get(index).target().y();
        return pending.stream().noneMatch(other -> other != index
                && connections.get(other).source().y() == arrivalRow);
    }

    /** How many tracks {@code tracks} uses. */
    static int trackCount(int[] tracks) {
        int count = 0;
        for (int track : tracks) {
            count = Math.max(count, track + 1);
        }
        return count;
    }

    /** The corners of {@code connection} on track {@code track} at {@code firstTrackX} + track: its polyline. */
    static List<GridPoint> path(Connection connection, int track, int firstTrackX) {
        if (track < 0) {
            return List.of(connection.source(), connection.target());
        }
        int x = firstTrackX + track;
        return List.of(connection.source(), new GridPoint(x, connection.source().y()),
                new GridPoint(x, connection.target().y()), connection.target());
    }
}
