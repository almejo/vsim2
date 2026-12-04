package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.io.importing.ImportResult;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** What an imported module does when simulated, and what the import says about it. */
class VerilogImporterTest {

    private static final long SETTLE_TIME = 1_000;

    @ParameterizedTest
    @EnumSource(VerilogLevel.class)
    void adderSubtractorAddsAndSubtracts(VerilogLevel level) {
        ExampleSimulation simulation = simulation(VerilogTestImports.imported("sumador-restador", level));
        for (int a = 0; a < 16; a++) {
            for (int b = 0; b < 16; b++) {
                for (int resta = 0; resta < 2; resta++) {
                    set(simulation, Map.of("a", Value.of(4, a), "b", Value.of(4, b), "resta", Value.of(1, resta)));
                    int expected = (resta == 1 ? a - b : a + b) & 0xF;
                    assertThat(output(simulation, "y")).as("a=%d b=%d resta=%d", a, b, resta).isEqualTo(expected);
                }
            }
        }
    }

    @ParameterizedTest
    @EnumSource(VerilogLevel.class)
    void mux2Selects(VerilogLevel level) {
        ExampleSimulation simulation = simulation(VerilogTestImports.imported("mux2", level));
        for (int combination = 0; combination < 8; combination++) {
            int a = combination & 1;
            int b = combination >> 1 & 1;
            int sel = combination >> 2 & 1;
            set(simulation, Map.of("a", Value.of(1, a), "b", Value.of(1, b), "sel", Value.of(1, sel)));
            assertThat(output(simulation, "y")).as("a=%d b=%d sel=%d", a, b, sel).isEqualTo(sel == 1 ? b : a);
        }
    }

    /** {@code y = {a[1:0], b[3], 1'b1}; bit2 = a[2] & b[0]; z = {1'b0, a[3:2], b[1:0]} ^ 5'b10101}. */
    @ParameterizedTest
    @EnumSource(VerilogLevel.class)
    void sliceAndConcatModuleSimulatesLikeTheSource(VerilogLevel level) {
        ExampleSimulation simulation = simulation(VerilogTestImports.imported("buses", level));
        for (int a = 0; a < 16; a++) {
            for (int b = 0; b < 16; b++) {
                set(simulation, Map.of("a", Value.of(4, a), "b", Value.of(4, b)));
                int y = (a & 3) << 2 | (b >> 3 & 1) << 1 | 1;
                int bit2 = (a >> 2 & 1) & (b & 1);
                int z = ((a >> 2 & 3) << 2 | (b & 3)) ^ 0b10101;
                assertThat(output(simulation, "y")).as("y a=%d b=%d", a, b).isEqualTo(y);
                assertThat(output(simulation, "bit2")).as("bit2 a=%d b=%d", a, b).isEqualTo(bit2);
                assertThat(output(simulation, "z")).as("z a=%d b=%d", a, b).isEqualTo(z);
            }
        }
    }

    @Test
    void gateLevelAdderSubtractorMatchesBlocks() {
        ExampleSimulation blocks = simulation(VerilogTestImports.imported("sumador-restador", VerilogLevel.BLOCKS));
        ExampleSimulation gates = simulation(VerilogTestImports.imported("sumador-restador",
                VerilogLevel.BASIC_GATES));
        for (int combination = 0; combination < 512; combination++) {
            Map<String, Value> inputs = Map.of("a", Value.of(4, combination & 0xF),
                    "b", Value.of(4, combination >> 4 & 0xF), "resta", Value.of(1, combination >> 8));
            set(blocks, inputs);
            set(gates, inputs);
            assertThat(output(gates, "y")).as("combination %d", combination).isEqualTo(output(blocks, "y"));
        }
    }

    @ParameterizedTest
    @EnumSource(VerilogLevel.class)
    void registerEdgeIsRising(VerilogLevel level) {
        ExampleSimulation simulation = simulation(VerilogTestImports.imported("contador", level));
        set(simulation, Map.of("clk", Value.ZERO, "reset", Value.ZERO, "en", Value.ONE));
        assertThat(output(simulation, "cuenta")).isZero();
        set(simulation, Map.of("clk", Value.ONE));
        assertThat(output(simulation, "cuenta")).as("counts on the rising edge").isEqualTo(1);
        set(simulation, Map.of("clk", Value.ZERO));
        assertThat(output(simulation, "cuenta")).as("not on the falling edge").isEqualTo(1);
        for (int tick = 2; tick <= 17; tick++) {
            set(simulation, Map.of("clk", Value.ONE));
            set(simulation, Map.of("clk", Value.ZERO));
            assertThat(output(simulation, "cuenta")).isEqualTo(tick & 0xF);
        }
        set(simulation, Map.of("en", Value.ZERO));
        set(simulation, Map.of("clk", Value.ONE));
        assertThat(output(simulation, "cuenta")).as("holds without en").isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(VerilogLevel.class)
    void asyncResetUsesClr(VerilogLevel level) {
        Imported imported = VerilogTestImports.imported("contador", level);
        assertThat(imported.result().document().components())
                .filteredOn(component -> component.typeId().equals(StandardComponentTypes.REGISTER))
                .isNotEmpty()
                .allSatisfy(register -> assertThat(register.parameters())
                        .containsEntry(StandardComponentTypes.TRIGGER, "rising"));
        ExampleSimulation simulation = simulation(imported);
        set(simulation, Map.of("clk", Value.ZERO, "reset", Value.ZERO, "en", Value.ONE));
        for (int tick = 0; tick < 5; tick++) {
            set(simulation, Map.of("clk", Value.ONE));
            set(simulation, Map.of("clk", Value.ZERO));
        }
        assertThat(output(simulation, "cuenta")).isEqualTo(5);
        set(simulation, Map.of("reset", Value.ONE));
        assertThat(output(simulation, "cuenta")).as("cleared without a clock edge").isZero();
    }

    /**
     * {@code $scopeinfo} is Yosys's note of where a flattened submodule was (its name and source), not logic: it is
     * left out without a word at both levels, never «No se pudo traducir».
     */
    @ParameterizedTest
    @ValueSource(strings = {"$and", "$_AND_"})
    void theScopeInfoOfAFlattenedSubmoduleIsLeftOutSilently(String andType) {
        YosysNetlist netlist = VerilogTestImports.netlistOf("""
                {"modules": {"top": {"attributes": {"top": "1"},
                  "ports": {"a": {"direction": "input", "bits": [2]}, "b": {"direction": "input", "bits": [3]},
                            "y": {"direction": "output", "bits": [4]}},
                  "cells": {"inner": {"hide_name": 0, "type": "$scopeinfo", "parameters": {"TYPE": "module"},
                    "attributes": {"hdlname": "inner", "module": "half", "src": "top.v:5.3-5.30"},
                    "port_directions": {}, "connections": {}},
                    "and": {"hide_name": 1, "type": "%s", "parameters": {},
                    "port_directions": {"A": "input", "B": "input", "Y": "output"},
                    "connections": {"A": [2], "B": [3], "Y": [4]}}},
                  "netnames": {"y": {"hide_name": 0, "bits": [4]}}}}}
                """.formatted(andType));
        ImportResult result = VerilogTestImports.imported(netlist, VerilogLayout.TunnelRule.DEFAULT).result();
        assertThat(result.notes()).isEmpty();
        assertThat(result.document().labels()).isEmpty();
        assertThat(result.document().components()).extracting(Component::typeId)
                .contains(StandardComponentTypes.AND);
    }

    /**
     * At «Bloques» a wide reduction ({@code ready = RY == 0} becomes a 32-bit {@code $logic_not}) is one comparator
     * against a constant, not a splitter fanning every bit into a tree of gates; it still gives what Verilog says.
     */
    @ParameterizedTest
    @ValueSource(strings = {"$logic_not", "$reduce_or", "$reduce_bool", "$reduce_and"})
    void aWideReductionIsOneComparatorWithAConstant(String reductionType) {
        YosysNetlist netlist = VerilogTestImports.netlistOf("""
                {"modules": {"top": {"attributes": {"top": "1"},
                  "ports": {"a": {"direction": "input", "bits": [2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13]},
                            "y": {"direction": "output", "bits": [14]}},
                  "cells": {"reduce": {"hide_name": 1, "type": "%s",
                    "parameters": {"A_SIGNED": 0, "A_WIDTH": 12, "Y_WIDTH": 1},
                    "port_directions": {"A": "input", "Y": "output"},
                    "connections": {"A": [2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13], "Y": [14]}}},
                  "netnames": {"y": {"hide_name": 0, "bits": [14]}}}}}
                """.formatted(reductionType));
        CircuitDocument document = VerilogTestImports.imported(netlist, VerilogLayout.TunnelRule.DEFAULT).result()
                .document();
        assertThat(document.components()).extracting(Component::typeId)
                .containsOnlyOnce(StandardComponentTypes.COMPARATOR)
                .doesNotContain(StandardComponentTypes.OR, StandardComponentTypes.AND, StandardComponentTypes.BUFFER,
                        StandardComponentTypes.BUS_SPLITTER);
        ExampleSimulation simulation = simulation(document);
        for (int a : new int[] {0, 1, 0x800, 0x7FF, 0xFFF, 0x0F0}) {
            set(simulation, Map.of("a", Value.of(12, a)));
            boolean expected = switch (reductionType) {
                case "$logic_not" -> a == 0;
                case "$reduce_and" -> a == 0xFFF;
                default -> a != 0;
            };
            assertThat(output(simulation, "y")).as("%s of %d", reductionType, a).isEqualTo(expected ? 1 : 0);
        }
    }

    /**
     * A reduction of bits that come from several places ({@code |{x == 1, x == 2, x == 3}}) stays one gate: a
     * comparator would need a bus joiner to gather them first.
     */
    @Test
    void aReductionOfBitsFromSeveralPlacesStaysAGate() {
        YosysNetlist netlist = VerilogTestImports.netlistOf("""
                {"modules": {"top": {"attributes": {"top": "1"},
                  "ports": {"a": {"direction": "input", "bits": [2]}, "b": {"direction": "input", "bits": [3]},
                            "c": {"direction": "input", "bits": [4]}, "y": {"direction": "output", "bits": [5]}},
                  "cells": {"any": {"hide_name": 1, "type": "$reduce_or",
                    "parameters": {"A_SIGNED": 0, "A_WIDTH": 3, "Y_WIDTH": 1},
                    "port_directions": {"A": "input", "Y": "output"},
                    "connections": {"A": [2, 3, 4], "Y": [5]}}},
                  "netnames": {"y": {"hide_name": 0, "bits": [5]}}}}}
                """);
        CircuitDocument document = VerilogTestImports.imported(netlist, VerilogLayout.TunnelRule.DEFAULT).result()
                .document();
        assertThat(document.components()).extracting(Component::typeId)
                .containsOnlyOnce(StandardComponentTypes.OR).doesNotContain(StandardComponentTypes.COMPARATOR);
    }

    /** {@code $logic_and} of two wide operands: each one «not zero» is a comparator, then the AND gate. */
    @Test
    void aWideLogicalAndComparesEachOperandWithZero() {
        YosysNetlist netlist = VerilogTestImports.netlistOf("""
                {"modules": {"top": {"attributes": {"top": "1"},
                  "ports": {"a": {"direction": "input", "bits": [2, 3, 4, 5]},
                            "b": {"direction": "input", "bits": [6, 7, 8, 9]},
                            "y": {"direction": "output", "bits": [10]}},
                  "cells": {"both": {"hide_name": 1, "type": "$logic_and",
                    "parameters": {"A_SIGNED": 0, "A_WIDTH": 4, "B_SIGNED": 0, "B_WIDTH": 4, "Y_WIDTH": 1},
                    "port_directions": {"A": "input", "B": "input", "Y": "output"},
                    "connections": {"A": [2, 3, 4, 5], "B": [6, 7, 8, 9], "Y": [10]}}},
                  "netnames": {"y": {"hide_name": 0, "bits": [10]}}}}}
                """);
        CircuitDocument document = VerilogTestImports.imported(netlist, VerilogLayout.TunnelRule.DEFAULT).result()
                .document();
        assertThat(document.components()).extracting(Component::typeId)
                .containsOnlyOnce(StandardComponentTypes.AND).doesNotContain(StandardComponentTypes.OR);
        ExampleSimulation simulation = simulation(document);
        for (int combination = 0; combination < 256; combination++) {
            int a = combination & 0xF;
            int b = combination >> 4;
            set(simulation, Map.of("a", Value.of(4, a), "b", Value.of(4, b)));
            assertThat(output(simulation, "y")).as("a=%d b=%d", a, b).isEqualTo(a != 0 && b != 0 ? 1 : 0);
        }
    }

    /** A register that resets to 2 (bits {@code 10}): exact, with a NOT around the bit that resets to 1. */
    @Test
    void nonZeroResetIsExact() {
        YosysNetlist netlist = VerilogTestImports.netlistOf("""
                {"modules": {"r": {"attributes": {"top": "1"},
                  "ports": {"clk": {"direction": "input", "bits": [2]}, "rst": {"direction": "input", "bits": [3]},
                            "d": {"direction": "input", "bits": [4, 5]}, "q": {"direction": "output", "bits": [6, 7]}},
                  "cells": {"$procdff$1": {"hide_name": 1, "type": "$adff",
                    "parameters": {"ARST_POLARITY": "1", "ARST_VALUE": "10", "CLK_POLARITY": "1", "WIDTH": 2},
                    "attributes": {"src": "r.v:7.5-9.8"},
                    "port_directions": {"ARST": "input", "CLK": "input", "D": "input", "Q": "output"},
                    "connections": {"ARST": [3], "CLK": [2], "D": [4, 5], "Q": [6, 7]}}},
                  "netnames": {"q": {"hide_name": 0, "bits": [6, 7]}}}}}
                """);
        ImportResult result = VerilogTestImports.imported(netlist, VerilogLayout.TunnelRule.DEFAULT).result();
        assertThat(result.notes()).isEmpty();
        Component register = result.document().components().stream()
                .filter(component -> component.typeId().equals(StandardComponentTypes.REGISTER)).findFirst()
                .orElseThrow();
        ExampleSimulation simulation = simulation(result.document());
        set(simulation, Map.of("clk", Value.ZERO, "rst", Value.ZERO, "d", Value.of(2, 1)));
        set(simulation, Map.of("clk", Value.ONE));
        assertThat(output(simulation, "q")).as("still a register").isEqualTo(1);
        set(simulation, Map.of("rst", Value.ONE));
        assertThat(output(simulation, "q")).as("the reset loads 2").isEqualTo(2);
        assertThat(register.label()).isEqualTo("q");
    }

    // --- helpers ---

    static ExampleSimulation simulation(Imported imported) {
        return simulation(imported.result().document());
    }

    static ExampleSimulation simulation(CircuitDocument document) {
        return new ExampleSimulation(document, Map.of()).settle();
    }

    static void set(ExampleSimulation simulation, Map<String, Value> inputs) {
        inputs.forEach(simulation::setInput);
        simulation.settle().runUntil(simulation.engine().now() + SETTLE_TIME).settle();
    }

    static long output(ExampleSimulation simulation, String label) {
        Value value = simulation.outputPin(label);
        assertThat(value.isFullyDefined()).as("%s is defined: %s", label, value).isTrue();
        return value.bits();
    }

    static List<String> inputPinLabels(CircuitDocument document) {
        return document.components().stream()
                .filter(component -> component.typeId().equals(StandardComponentTypes.INPUT_PIN))
                .map(Component::label).toList();
    }

    static List<String> outputPinLabels(CircuitDocument document) {
        return document.components().stream()
                .filter(component -> component.typeId().equals(StandardComponentTypes.OUTPUT_PIN))
                .map(Component::label).toList();
    }
}
