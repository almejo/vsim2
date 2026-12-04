package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.io.placement.GridOccupancy;
import cl.almejo.vsim.core.tunnel.Tunnels;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A tunnel the import draws stands in the clear: its tag (the name is inside it) touches no wire but the one
 * arriving at its pin, and no part, no part's label and no other tunnel. A tag drawn over wires or a gate reads as
 * joined to them and hides them (the user's hand test of the 8-bit ALU in gates, 2026-12-02).
 */
class VerilogTunnelPlacesTest {

    /** Rows a part's label takes above it, and the label font as core estimates it (as the layout does). */
    private static final int LABEL_ROWS = 2;
    private static final int CHARACTER_EIGHTHS = 5;
    private static final int EIGHTHS = 8;

    private static final Map<String, Imported> IMPORTS = new ConcurrentHashMap<>();

    static Stream<Arguments> everyFixture() {
        return VerilogTestImports.EVERY_FIXTURE.stream()
                .flatMap(name -> Stream.of(VerilogLevel.values()).map(level -> Arguments.of(name, level)));
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("everyFixture")
    void noWireRunsOverATunnel(String name, VerilogLevel level) {
        assertNoWireRunsOverATunnel(document(name, level));
    }

    static void assertNoWireRunsOverATunnel(CircuitDocument document) {
        ComponentTypeRegistry registry = VerilogTestImports.registryFor(document);
        for (Component tunnel : tunnelsOf(document)) {
            assertThat(wiresOver(document, registry, tunnel)).as("wires over tunnel %s", Tunnels.nameOf(tunnel))
                    .isEmpty();
        }
    }

    /** The wires that pass over {@code tunnel}'s tag (its pin aside). */
    private static List<Wire> wiresOver(CircuitDocument document, ComponentTypeRegistry registry, Component tunnel) {
        Bounds tag = registry.typeOf(tunnel).bounds(tunnel);
        GridPoint pin = registry.typeOf(tunnel).pinLocation(tunnel, 0);
        return document.wires().stream().filter(wire -> GridOccupancy.pointsOf(wire.start(), wire.end()).stream()
                .anyMatch(point -> tag.contains(point) && !point.equals(pin))).toList();
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("everyFixture")
    void noTunnelTouchesAPartOrALabel(String name, VerilogLevel level) {
        assertNoTunnelTouchesAPartOrALabel(document(name, level));
    }

    static void assertNoTunnelTouchesAPartOrALabel(CircuitDocument document) {
        ComponentTypeRegistry registry = VerilogTestImports.registryFor(document);
        for (Component tunnel : tunnelsOf(document)) {
            assertThat(partsTouched(document, registry, tunnel)).as("tunnel %s on parts", Tunnels.nameOf(tunnel))
                    .isEmpty();
        }
    }

    /** The parts (other tunnels included) whose box or label {@code tunnel}'s tag touches. */
    private static List<Component> partsTouched(CircuitDocument document, ComponentTypeRegistry registry,
                                                Component tunnel) {
        Bounds tag = registry.typeOf(tunnel).bounds(tunnel);
        return document.components().stream().filter(other -> !other.equals(tunnel))
                .filter(other -> takenBy(registry, other).stream().anyMatch(tag::intersects)).toList();
    }

    /** The tunnels that lie over a wire, a part, a label or another tunnel. */
    static List<Component> tunnelsOverSomething(CircuitDocument document) {
        ComponentTypeRegistry registry = VerilogTestImports.registryFor(document);
        return tunnelsOf(document).stream().filter(tunnel -> !wiresOver(document, registry, tunnel).isEmpty()
                || !partsTouched(document, registry, tunnel).isEmpty()).toList();
    }

    /** A part's box, and the box of its label above it when it has one. */
    private static List<Bounds> takenBy(ComponentTypeRegistry registry, Component part) {
        Bounds box = registry.typeOf(part).bounds(part);
        List<Bounds> taken = new ArrayList<>(List.of(box));
        if (!part.label().isBlank() && !Tunnels.isTunnel(part.typeId())) {
            int width = Math.ceilDiv(part.label().length() * CHARACTER_EIGHTHS, EIGHTHS);
            taken.add(new Bounds(box.x() + box.width() / 2 - Math.ceilDiv(width, 2), box.y() - LABEL_ROWS, width,
                    LABEL_ROWS - 1));
        }
        return taken;
    }

    private static List<Component> tunnelsOf(CircuitDocument document) {
        return document.components().stream().filter(component -> Tunnels.isTunnel(component.typeId())).toList();
    }

    private static CircuitDocument document(String name, VerilogLevel level) {
        return IMPORTS.computeIfAbsent(name + "." + level, key -> VerilogTestImports.imported(name, level)).result()
                .document();
    }
}
