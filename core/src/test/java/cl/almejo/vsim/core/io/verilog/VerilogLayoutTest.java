package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.netlist.Net;
import cl.almejo.vsim.core.netlist.Netlist;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.tunnel.TunnelKind;
import cl.almejo.vsim.core.tunnel.Tunnels;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** How an imported module looks: every fixture at both levels. */
class VerilogLayoutTest {

    /**
     * The box around the parts, labels, texts and wires is at most this many times the area of the parts and texts
     * themselves. Measured on the fixtures (2026-12-01): 5.0 to 11.6 at the «Bloques» level, 6.6 to 15.5 at
     * «Compuertas básicas» (the 4-bit adder-subtractor in gates, 36 parts); the small ones are mostly label room
     * around 2 × 2 pins. LogisimCL leaves fixed margins (250 px each side, 150 between pins and cells) however
     * small the circuit (research note 2026-12-01, §1).
     */
    private static final double MOST_AREA_RATIO = 16.0;

    /** The same for a circuit of pins and one machine: measured 3.2 to 4.1 (2026-12-01). */
    private static final double MOST_AREA_RATIO_WITH_MACHINES = 6.0;

    static Stream<Arguments> everyFixture() {
        return VerilogTestImports.FIXTURES.stream()
                .flatMap(name -> Stream.of(VerilogLevel.values()).map(level -> Arguments.of(name, level)));
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("everyFixture")
    void noPartsOverlap(String name, VerilogLevel level) {
        assertNoPartsOverlap(document(name, level));
    }

    static void assertNoPartsOverlap(CircuitDocument document) {
        assertNoPartsOverlap(document, part -> true);
    }

    /** No two of the parts {@code checked} accepts share any area. */
    static void assertNoPartsOverlap(CircuitDocument document, java.util.function.Predicate<Component> checked) {
        ComponentTypeRegistry registry = registryFor(document);
        List<Component> components = document.components().stream().filter(checked).toList();
        for (int first = 0; first < components.size(); first++) {
            for (int second = first + 1; second < components.size(); second++) {
                Bounds firstBox = bounds(registry, components.get(first));
                Bounds secondBox = bounds(registry, components.get(second));
                assertThat(sharesArea(firstBox, secondBox))
                        .as("%s and %s", components.get(first), components.get(second)).isFalse();
            }
        }
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("everyFixture")
    void inputsLeftOfOutputs(String name, VerilogLevel level) {
        CircuitDocument document = document(name, level);
        ComponentTypeRegistry registry = registryFor(document);
        int rightmostInput = ofType(document, StandardComponentTypes.INPUT_PIN).stream()
                .mapToInt(component -> bounds(registry, component).maximumX()).max().orElseThrow();
        List<Component> parts = document.components();
        for (Component part : parts) {
            if (!part.typeId().equals(StandardComponentTypes.INPUT_PIN)) {
                assertThat(bounds(registry, part).x()).as("%s right of the inputs", part).isGreaterThan(rightmostInput);
            }
        }
        int leftmostOutput = ofType(document, StandardComponentTypes.OUTPUT_PIN).stream()
                .mapToInt(component -> bounds(registry, component).x()).min().orElseThrow();
        for (Component part : parts) {
            if (!part.typeId().equals(StandardComponentTypes.OUTPUT_PIN)) {
                assertThat(bounds(registry, part).maximumX()).as("%s left of the outputs", part)
                        .isLessThan(leftmostOutput);
            }
        }
    }

    /**
     * The inputs stand in the order of the pins they feed, so their wires do not cross: the detector's machine has x,
     * RST and CLK from top to bottom, the semaforo's RST and CLK.
     */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"detector-101:x,reset,clk", "semaforo:reset,clk"})
    void inputsStandInTheOrderOfThePinsTheyFeed(String fixtureAndOrder) {
        String[] parts = fixtureAndOrder.split(":");
        CircuitDocument document = document(parts[0], VerilogLevel.BLOCKS);
        assertThat(ofType(document, StandardComponentTypes.INPUT_PIN).stream()
                .sorted(java.util.Comparator.comparingInt(pin -> pin.position().y())).map(Component::label))
                .containsExactly(parts[1].split(","));
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("everyFixture")
    void everyWireIsOrthogonal(String name, VerilogLevel level) {
        assertThat(document(name, level).wires()).allSatisfy(wire -> assertThat(
                wire.start().x() == wire.end().x() || wire.start().y() == wire.end().y()).as("%s", wire).isTrue());
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("everyFixture")
    void labelsAreThePortNames(String name, VerilogLevel level) {
        YosysNetlist netlist = VerilogTestImports.netlist(name, level);
        YosysModule module = netlist.modules().get(netlist.topModule().orElseThrow());
        CircuitDocument document = document(name, level);
        assertThat(VerilogImporterTest.inputPinLabels(document)).containsExactlyInAnyOrderElementsOf(
                portNames(module, PortDirection.INPUT));
        assertThat(VerilogImporterTest.outputPinLabels(document)).containsExactlyInAnyOrderElementsOf(
                portNames(module, PortDirection.OUTPUT));
        assertThat(document.name()).isEqualTo(module.name());
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("everyFixture")
    void noFixtureNeedsATunnel(String name, VerilogLevel level) {
        Imported imported = VerilogTestImports.imported(name, level);
        assertThat(imported.result().document().components())
                .noneMatch(component -> Tunnels.isTunnel(component.typeId()));
        assertThat(imported.statistics().tunnels()).isZero();
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("everyFixture")
    void layoutIsCompact(String name, VerilogLevel level) {
        assertThat(VerilogTestImports.imported(name, level).statistics().areaRatio())
                .isLessThanOrEqualTo(MOST_AREA_RATIO);
    }

    /** A machine is one box among the parts: with it the circuit is still as compact, and needs no tunnel. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"detector-101", "detector-101-sv", "semaforo",
            "paquete-sv", "maquina-sincrona", "maquina-reset-bajo"})
    void layoutStaysCompactWithMachines(String name) {
        Imported imported = VerilogTestImports.imported(name, VerilogLevel.BLOCKS);
        assertThat(imported.result().document().definitions()).hasSize(1);
        assertThat(imported.statistics().areaRatio()).isLessThanOrEqualTo(MOST_AREA_RATIO_WITH_MACHINES);
        assertThat(imported.statistics().tunnels()).isZero();
    }

    /** The drawn circuit joins exactly what the glue meant: each signal one net, no two signals in one net. */
    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("everyFixture")
    void everyNetJoinsExactlyItsPins(String name, VerilogLevel level) {
        Imported imported = VerilogTestImports.imported(name, level);
        assertJoinsExactly(imported);
    }

    /** No wire runs over a part's body: it would hide what the part is and look joined to its pins. */
    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("everyFixture")
    void noWireCrossesABody(String name, VerilogLevel level) {
        assertNoWireCrossesABody(document(name, level));
    }

    static void assertNoWireCrossesABody(CircuitDocument document) {
        assertNoWireCrossesABody(document, part -> true);
    }

    /** No wire runs over the body of a part {@code checked} accepts. */
    static void assertNoWireCrossesABody(CircuitDocument document, java.util.function.Predicate<Component> checked) {
        ComponentTypeRegistry registry = registryFor(document);
        for (Wire wire : document.wires()) {
            for (Component part : document.components().stream().filter(checked).toList()) {
                Bounds box = bounds(registry, part);
                Set<GridPoint> pins = new HashSet<>(registry.typeOf(part).forComponent(part).pinLocations(part));
                for (GridPoint point : points(wire)) {
                    boolean inside = point.x() >= box.x() && point.x() <= box.maximumX()
                            && point.y() >= box.y() && point.y() <= box.maximumY();
                    assertThat(inside && !pins.contains(point)).as("%s over %s at %s", wire, part, point).isFalse();
                }
            }
        }
    }

    /**
     * With a rule that turns every wire into a tunnel, the tunnels carry the Verilog names (a port, a register, a
     * slice), entrance and exits read the same, and the circuit still counts.
     */
    @Test
    void tunnelsCarryTheVerilogName() {
        Imported imported = VerilogTestImports.imported(VerilogTestImports.netlist("contador", VerilogLevel.BLOCKS),
                new VerilogLayout.TunnelRule(0, 0));
        CircuitDocument document = imported.result().document();
        List<Component> tunnels = document.components().stream()
                .filter(component -> Tunnels.isTunnel(component.typeId())).toList();
        assertThat(tunnels).isNotEmpty();
        Set<String> names = tunnels.stream().map(Tunnels::nameOf).collect(Collectors.toSet());
        assertThat(names).contains("valor", "clk").allSatisfy(tunnelName -> assertThat(tunnelName)
                .matches("[A-Za-z_][A-Za-z0-9_]*(\\[[0-9]+(:[0-9]+)?])?(·[0-9]+)?"));
        for (String tunnelName : names) {
            assertThat(tunnels).filteredOn(tunnel -> Tunnels.nameOf(tunnel).equals(tunnelName))
                    .filteredOn(tunnel -> Tunnels.kindOf(tunnel).orElseThrow() == TunnelKind.ENTRANCE)
                    .as("one entrance for %s", tunnelName).hasSize(1);
        }
        assertThat(imported.statistics().tunnels()).isEqualTo(names.size());
        assertThat(imported.result().notes()).filteredOn(note -> note.messageKey().equals(VerilogNotes.TUNNELS))
                .as("one informational line for all the tunnels").hasSize(1)
                .allSatisfy(note -> assertThat(note.kind()).isEqualTo(ImportNote.Kind.INFORMATION));
        assertThat(imported.result().notes()).noneMatch(note -> note.kind() == ImportNote.Kind.APPROXIMATED
                && note.messageKey().contains("tunnel"));
        assertJoinsExactly(imported);
        ExampleSimulation simulation = VerilogImporterTest.simulation(document);
        VerilogImporterTest.set(simulation, Map.of("clk", Value.ZERO, "reset", Value.ZERO, "en", Value.ONE));
        for (int tick = 1; tick <= 3; tick++) {
            VerilogImporterTest.set(simulation, Map.of("clk", Value.ONE));
            VerilogImporterTest.set(simulation, Map.of("clk", Value.ZERO));
        }
        assertThat(VerilogImporterTest.output(simulation, "cuenta")).isEqualTo(3);
    }

    /**
     * A register's output going back to two parts before it ({@code q <= (q + a) + q}) is one run under the parts
     * with a tap up to each, not one loop back to the register per part: a 32-bit design's six registers drew a dense
     * bundle of loops under the whole circuit.
     */
    @Test
    void aRegisterFeedingBackToTwoPartsRunsOnceUnderTheParts() {
        YosysNetlist netlist = VerilogTestImports.netlistOf("""
                {"modules": {"top": {"attributes": {"top": "1"},
                  "ports": {"clk": {"direction": "input", "bits": [2]},
                            "a": {"direction": "input", "bits": [3, 4, 5, 6]},
                            "q": {"direction": "output", "bits": [7, 8, 9, 10]}},
                  "cells": {
                    "first": {"hide_name": 1, "type": "$add",
                      "parameters": {"A_SIGNED": 0, "A_WIDTH": 4, "B_SIGNED": 0, "B_WIDTH": 4, "Y_WIDTH": 4},
                      "port_directions": {"A": "input", "B": "input", "Y": "output"},
                      "connections": {"A": [3, 4, 5, 6], "B": [7, 8, 9, 10], "Y": [11, 12, 13, 14]}},
                    "second": {"hide_name": 1, "type": "$add",
                      "parameters": {"A_SIGNED": 0, "A_WIDTH": 4, "B_SIGNED": 0, "B_WIDTH": 4, "Y_WIDTH": 4},
                      "port_directions": {"A": "input", "B": "input", "Y": "output"},
                      "connections": {"A": [11, 12, 13, 14], "B": [7, 8, 9, 10], "Y": [15, 16, 17, 18]}},
                    "register": {"hide_name": 1, "type": "$dff",
                      "parameters": {"CLK_POLARITY": "1", "WIDTH": 4},
                      "port_directions": {"CLK": "input", "D": "input", "Q": "output"},
                      "connections": {"CLK": [2], "D": [15, 16, 17, 18], "Q": [7, 8, 9, 10]}}},
                  "netnames": {"q": {"hide_name": 0, "bits": [7, 8, 9, 10]}}}}}
                """);
        Imported imported = VerilogTestImports.imported(netlist, VerilogLayout.TunnelRule.DEFAULT);
        CircuitDocument document = imported.result().document();
        ComponentTypeRegistry registry = registryFor(document);
        int lowestPart = document.components().stream().mapToInt(part -> bounds(registry, part).maximumY()).max()
                .orElseThrow();
        Component register = ofType(document, StandardComponentTypes.REGISTER).getFirst();
        int output = registry.typeOf(register).forComponent(register).pins().stream().map(PinSpec::name)
                .toList().indexOf("Q");
        Net fedBack = new NetlistCompiler(registry).compile(document).netForPin(new PinRef(register.id(), output))
                .orElseThrow();
        Set<Integer> rowsUnderTheParts = document.wires().stream().filter(wire -> fedBack.wires().contains(wire.id()))
                .filter(wire -> wire.start().y() == wire.end().y() && wire.start().y() > lowestPart)
                .map(wire -> wire.start().y()).collect(Collectors.toSet());
        assertThat(rowsUnderTheParts).hasSize(1);
        assertJoinsExactly(imported);
        ExampleSimulation simulation = VerilogImporterTest.simulation(document);
        VerilogImporterTest.set(simulation, Map.of("clk", Value.ZERO, "a", Value.of(4, 3)));
        int expected = 0;
        for (int tick = 1; tick <= 4; tick++) {
            VerilogImporterTest.set(simulation, Map.of("clk", Value.ONE));
            VerilogImporterTest.set(simulation, Map.of("clk", Value.ZERO));
            expected = (2 * expected + 3) & 0xF;
            assertThat(VerilogImporterTest.output(simulation, "q")).as("tick %d", tick).isEqualTo(expected);
        }
    }

    /**
     * Signals side by side whose wires never meet share the gaps' room: six independent inverters are drawn as wide
     * as one. A gap used to keep a track for every signal turning in it, which spread a design's columns apart.
     */
    @Test
    void signalsSideBySideDoNotWidenTheGaps() {
        assertThat(drawingWidth(inverters(6))).isEqualTo(drawingWidth(inverters(1)));
    }

    /** {@code count} inputs, each through a NOT to its own output. */
    private static YosysNetlist inverters(int count) {
        StringBuilder ports = new StringBuilder();
        StringBuilder cells = new StringBuilder();
        for (int index = 0; index < count; index++) {
            int input = 2 + 2 * index;
            ports.append(index == 0 ? "" : ", ").append("""
                    "a%d": {"direction": "input", "bits": [%d]}, "y%d": {"direction": "output", "bits": [%d]}"""
                    .formatted(index, input, index, input + 1));
            cells.append(index == 0 ? "" : ", ").append("""
                    "not%d": {"hide_name": 1, "type": "$not", "parameters": {"A_SIGNED": 0, "A_WIDTH": 1,
                      "Y_WIDTH": 1}, "port_directions": {"A": "input", "Y": "output"},
                      "connections": {"A": [%d], "Y": [%d]}}""".formatted(index, input, input + 1));
        }
        return VerilogTestImports.netlistOf("""
                {"modules": {"top": {"attributes": {"top": "1"}, "ports": {%s}, "cells": {%s}, "netnames": {}}}}
                """.formatted(ports, cells));
    }

    private static int drawingWidth(YosysNetlist netlist) {
        return VerilogLayoutNumbersTest.drawingOf(VerilogTestImports.imported(netlist,
                VerilogLayout.TunnelRule.DEFAULT).result().document()).width();
    }

    // --- helpers ---

    static void assertJoinsExactly(Imported imported) {
        CircuitDocument document = imported.result().document();
        Netlist netlist = new NetlistCompiler(registryFor(document)).compile(document);
        Set<Net> used = new HashSet<>();
        for (Set<PinRef> intended : imported.intendedNets()) {
            Set<Net> nets = intended.stream().map(pin -> netlist.netForPin(pin).orElseThrow(
                    () -> new AssertionError("no net for " + pin))).collect(Collectors.toSet());
            assertThat(nets).as("one net for %s", intended).hasSize(1);
            Net net = nets.iterator().next();
            assertThat(used.add(net)).as("%s joined to another signal", intended).isTrue();
            assertThat(net.pins()).as("only its pins").filteredOn(pin -> !isTunnel(document, pin))
                    .containsExactlyInAnyOrderElementsOf(intended);
        }
    }

    private static boolean isTunnel(CircuitDocument document, PinRef pin) {
        return document.component(pin.componentId()).map(component -> Tunnels.isTunnel(component.typeId()))
                .orElse(false);
    }

    private static CircuitDocument document(String name, VerilogLevel level) {
        return VerilogTestImports.imported(name, level).result().document();
    }

    private static List<Component> ofType(CircuitDocument document, String typeId) {
        return document.components().stream().filter(component -> component.typeId().equals(typeId)).toList();
    }

    private static List<String> portNames(YosysModule module, PortDirection direction) {
        return module.ports().values().stream().filter(port -> port.direction() == direction)
                .map(YosysPort::name).toList();
    }

    /** The registry that also knows the machines the import put in {@code document}. */
    private static ComponentTypeRegistry registryFor(CircuitDocument document) {
        return VerilogTestImports.registryFor(document);
    }

    private static Bounds bounds(ComponentTypeRegistry registry, Component component) {
        ComponentType type = registry.typeOf(component);
        return type.bounds(component);
    }

    private static boolean sharesArea(Bounds first, Bounds second) {
        return first.x() < second.maximumX() && second.x() < first.maximumX()
                && first.y() < second.maximumY() && second.y() < first.maximumY();
    }

    private static List<GridPoint> points(Wire wire) {
        int steps = Math.abs(wire.end().x() - wire.start().x()) + Math.abs(wire.end().y() - wire.start().y());
        int stepX = Integer.signum(wire.end().x() - wire.start().x());
        int stepY = Integer.signum(wire.end().y() - wire.start().y());
        return java.util.stream.IntStream.rangeClosed(0, steps)
                .mapToObj(step -> wire.start().translate(step * stepX, step * stepY)).toList();
    }
}
