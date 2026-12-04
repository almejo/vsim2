package cl.almejo.vsim.core.io.verilog;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.function.Function;

/**
 * Names for a signal that no Verilog wire holds (a gate-level netlist's inner nets: Yosys hides their names): after the
 * nearest signal that has one, so a student reads {@code y[3]·1} as «something on the way to y[3]» instead of an
 * invented {@code and_4}. The nearest is searched through the parts the signal feeds first (what it ends in), then
 * through the parts that feed it (where it comes from), a few steps each.
 */
final class TunnelNaming {

    /** How many parts away the search goes. */
    private static final int MOST_STEPS = 6;

    private final List<BusGlue.Signal> signals;
    private final Function<List<YosysBit>, String> publicName;

    /** {@code publicName} gives a signal's Verilog name, or {@code ""} when it has none. */
    TunnelNaming(List<BusGlue.Signal> signals, Function<List<YosysBit>, String> publicName) {
        this.signals = List.copyOf(signals);
        this.publicName = publicName;
    }

    /** The name of the nearest signal with a Verilog name, going forward from {@code signal}, else backward. */
    Optional<String> nearestPublicName(BusGlue.Signal signal) {
        Optional<String> forward = search(signal, this::fedBy);
        return forward.isPresent() ? forward : search(signal, this::feeding);
    }

    /** The nearest signal with a Verilog name, at most {@value #MOST_STEPS} {@code neighbours} steps away. */
    private Optional<String> search(BusGlue.Signal start,
                                    Function<BusGlue.Signal, List<BusGlue.Signal>> neighbours) {
        Queue<BusGlue.Signal> queue = new ArrayDeque<>(List.of(start));
        Set<BusGlue.Signal> seen = new HashSet<>(queue);
        for (int step = 0; step < MOST_STEPS && !queue.isEmpty(); step++) {
            List<BusGlue.Signal> next = new ArrayList<>();
            for (BusGlue.Signal current : queue) {
                for (BusGlue.Signal neighbour : neighbours.apply(current)) {
                    if (seen.add(neighbour)) {
                        String name = publicName.apply(neighbour.bits());
                        if (!name.isEmpty()) {
                            return Optional.of(name);
                        }
                        next.add(neighbour);
                    }
                }
            }
            queue = new ArrayDeque<>(next);
        }
        return Optional.empty();
    }

    /** The signals driven by the parts {@code signal} feeds: one step forward. */
    private List<BusGlue.Signal> fedBy(BusGlue.Signal signal) {
        Set<Integer> parts = new HashSet<>();
        signal.consumers().forEach(consumer -> parts.add(consumer.part()));
        return signals.stream().filter(other -> parts.contains(other.driver().part())).toList();
    }

    /** The signals that feed the part driving {@code signal}: one step backward. */
    private List<BusGlue.Signal> feeding(BusGlue.Signal signal) {
        int driver = signal.driver().part();
        return signals.stream()
                .filter(other -> other.consumers().stream().anyMatch(consumer -> consumer.part() == driver)).toList();
    }
}
