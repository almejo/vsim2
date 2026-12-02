package cl.almejo.vsim.core.io.verilog;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.TreeMap;
import java.util.function.IntPredicate;

/**
 * The columns of an imported module, left to right, and the order of the parts in each (pure: no grid, no document).
 * <ul>
 *   <li>Inputs in the first column, outputs in the last, everything else in between at the length of the longest
 *   path from the inputs: a part comes right after the last part that feeds it, so data flows left to right.</li>
 *   <li>Sequential parts (registers, flip-flops, machines) cut the cycles: their outputs start new paths, so a
 *   register comes after the logic that computes its next value and its output goes back to that logic as
 *   feedback.</li>
 *   <li>A constant goes in the column right before the first part it feeds, not with the inputs.</li>
 *   <li>Inside a column the order follows the barycentre of each part's neighbours (sweeps right and left), which
 *   lowers the crossings.</li>
 * </ul>
 */
final class LayeredPlacement {

    /** What a part is to the layering. */
    enum Role {
        INPUT, OUTPUT, SEQUENTIAL, CONSTANT, OTHER
    }

    /** {@code from} feeds {@code to}. */
    record Edge(int from, int to) {
    }

    /** Right and left sweeps of the barycentre ordering. */
    private static final int ORDERING_SWEEPS = 8;

    private LayeredPlacement() {
    }

    /** The parts' indices by column, in their order top to bottom. */
    static List<List<Integer>> columns(List<Role> roles, List<Edge> edges) {
        int[] column = layers(roles, edges);
        TreeMap<Integer, List<Integer>> byColumn = new TreeMap<>();
        for (int node = 0; node < roles.size(); node++) {
            byColumn.computeIfAbsent(column[node], key -> new ArrayList<>()).add(node);
        }
        List<List<Integer>> columns = new ArrayList<>(byColumn.values());
        order(columns, edges);
        return columns.stream().map(List::copyOf).toList();
    }

    /** Each part's column: inputs 0, the rest by longest path, constants just before their first reader. */
    private static int[] layers(List<Role> roles, List<Edge> edges) {
        int count = roles.size();
        IntPredicate layered = node -> roles.get(node) != Role.INPUT && roles.get(node) != Role.OUTPUT
                && roles.get(node) != Role.CONSTANT;
        List<Edge> paths = edges.stream()
                .filter(edge -> roles.get(edge.from()) != Role.SEQUENTIAL && roles.get(edge.from()) != Role.CONSTANT)
                .filter(edge -> layered.test(edge.to()))
                .toList();
        int[] column = longestPaths(count, paths, roles);
        boolean constantBesideInputs = false;
        for (int node = 0; node < count; node++) {
            if (roles.get(node) == Role.CONSTANT && firstReader(node, edges, column, roles) <= 1) {
                constantBesideInputs = true;
            }
        }
        int shift = constantBesideInputs ? 1 : 0;
        int last = 0;
        for (int node = 0; node < count; node++) {
            if (layered.test(node)) {
                column[node] += shift;
                last = Math.max(last, column[node]);
            }
        }
        int outputs = last + 1;
        for (int node = 0; node < count; node++) {
            if (roles.get(node) == Role.CONSTANT) {
                // An output reader counts as the outputs' column, so the constant stands right before it.
                column[node] = Math.max(1, Math.min(firstReader(node, edges, column, roles), outputs) - 1);
                outputs = Math.max(outputs, column[node] + 1);
            }
        }
        for (int node = 0; node < count; node++) {
            if (roles.get(node) == Role.OUTPUT) {
                column[node] = outputs;
            }
        }
        return column;
    }

    /**
     * The longest path from the inputs to each layered part, at least 1 (column 0 is the inputs'). Inputs stay at 0.
     * Should a cycle remain (combinational feedback), its first part is taken as a start.
     */
    private static int[] longestPaths(int count, List<Edge> paths, List<Role> roles) {
        int[] column = new int[count];
        int[] pending = new int[count];
        Map<Integer, List<Integer>> next = new HashMap<>();
        for (Edge edge : paths) {
            pending[edge.to()]++;
            next.computeIfAbsent(edge.from(), key -> new ArrayList<>()).add(edge.to());
        }
        boolean[] done = new boolean[count];
        Deque<Integer> ready = new ArrayDeque<>();
        for (int node = 0; node < count; node++) {
            column[node] = roles.get(node) == Role.INPUT ? 0 : 1;
            if (pending[node] == 0) {
                ready.add(node);
            }
        }
        int finished = 0;
        while (finished < count) {
            if (ready.isEmpty()) {
                ready.add(firstNotDone(done));
            }
            int node = ready.poll();
            if (done[node]) {
                continue;
            }
            done[node] = true;
            finished++;
            for (int reader : next.getOrDefault(node, List.of())) {
                column[reader] = Math.max(column[reader], column[node] + 1);
                if (--pending[reader] == 0 && !done[reader]) {
                    ready.add(reader);
                }
            }
        }
        return column;
    }

    private static int firstNotDone(boolean[] done) {
        for (int node = 0; node < done.length; node++) {
            if (!done[node]) {
                return node;
            }
        }
        throw new IllegalStateException("every part is done");
    }

    /** The column of the leftmost part {@code node} feeds (an output reader counts as after everything). */
    private static int firstReader(int node, List<Edge> edges, int[] column, List<Role> roles) {
        return edges.stream().filter(edge -> edge.from() == node && edge.to() != node)
                .mapToInt(edge -> roles.get(edge.to()) == Role.OUTPUT ? Integer.MAX_VALUE / 2 : column[edge.to()])
                .min().orElse(1);
    }

    /** Barycentre sweeps: each column sorted by where its neighbours on one side are, alternating sides. */
    private static void order(List<List<Integer>> columns, List<Edge> edges) {
        Map<Integer, List<Integer>> neighbours = new HashMap<>();
        for (Edge edge : edges) {
            neighbours.computeIfAbsent(edge.from(), key -> new ArrayList<>()).add(edge.to());
            neighbours.computeIfAbsent(edge.to(), key -> new ArrayList<>()).add(edge.from());
        }
        Map<Integer, Integer> columnOf = new HashMap<>();
        for (int index = 0; index < columns.size(); index++) {
            for (int node : columns.get(index)) {
                columnOf.put(node, index);
            }
        }
        for (int sweep = 0; sweep < ORDERING_SWEEPS; sweep++) {
            boolean rightwards = sweep % 2 == 0;
            for (int step = 0; step < columns.size(); step++) {
                int index = rightwards ? step : columns.size() - 1 - step;
                sortByBarycentre(columns, index, neighbours, columnOf, rightwards);
            }
        }
    }

    private static void sortByBarycentre(List<List<Integer>> columns, int index,
                                         Map<Integer, List<Integer>> neighbours, Map<Integer, Integer> columnOf,
                                         boolean fromTheLeft) {
        List<Integer> column = columns.get(index);
        Map<Integer, Double> keys = new HashMap<>();
        for (int position = 0; position < column.size(); position++) {
            int node = column.get(position);
            OptionalDouble barycentre = neighbours.getOrDefault(node, List.of()).stream()
                    .filter(other -> fromTheLeft ? columnOf.get(other) < index : columnOf.get(other) > index)
                    .mapToDouble(other -> rank(columns.get(columnOf.get(other)), other))
                    .average();
            keys.put(node, barycentre.orElse(rank(column, node)));
        }
        column.sort(Comparator.comparingDouble(keys::get));
    }

    /** Where {@code node} is in its column, from 0 (top) to 1 (bottom). */
    private static double rank(List<Integer> column, int node) {
        return (column.indexOf(node) + 0.5) / column.size();
    }
}
