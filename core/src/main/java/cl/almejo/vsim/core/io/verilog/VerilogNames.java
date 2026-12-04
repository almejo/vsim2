package cl.almejo.vsim.core.io.verilog;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The Verilog names of a module's bits, for labels and tunnels: never Yosys's net numbers. A list of bits is named
 * after the visible wire ({@code netnames} without {@code hide_name}) that holds them all in order: the whole wire
 * ({@code valor}), or the slice ({@code a[1:0]}, {@code a[2]}). A wire that is not a port wins over a port (a register
 * {@code valor} drives the port {@code cuenta}: the register is {@code valor}); between equals, the shorter name, then
 * the first one.
 */
final class VerilogNames {

    private final List<YosysNet> visible;
    private final Set<String> portNames;

    VerilogNames(YosysModule module) {
        this.visible = module.netNames().values().stream().filter(net -> !net.hideName()).toList();
        this.portNames = module.ports().keySet();
    }

    /** The Verilog name of {@code bits}, or {@code ""} when no visible wire holds them in order. */
    String nameOf(List<YosysBit> bits) {
        return candidates(bits).findFirst().orElse("");
    }

    /** Whether {@code name} is some visible wire's own name (so a made-up name must not take it). */
    boolean isVerilogName(String name) {
        return visible.stream().anyMatch(net -> net.name().equals(name));
    }

    private Stream<String> candidates(List<YosysBit> bits) {
        if (bits.isEmpty() || bits.stream().anyMatch(YosysBit.Constant.class::isInstance)) {
            return Stream.empty();
        }
        return visible.stream()
                .sorted(Comparator.comparing((YosysNet net) -> portNames.contains(net.name()))
                        .thenComparingInt(net -> net.name().length()))
                .map(net -> slice(net, bits))
                .flatMap(Optional::stream);
    }

    /** {@code net}'s name for {@code bits} when they are a run of it, lowest first. */
    private static Optional<String> slice(YosysNet net, List<YosysBit> bits) {
        int first = net.bits().indexOf(bits.getFirst());
        if (first < 0 || first + bits.size() > net.bits().size()
                || !net.bits().subList(first, first + bits.size()).equals(bits)) {
            return Optional.empty();
        }
        if (bits.size() == net.bits().size()) {
            return Optional.of(net.name());
        }
        int last = first + bits.size() - 1;
        return Optional.of(net.name() + "[" + (last == first ? String.valueOf(first) : last + ":" + first) + "]");
    }
}
