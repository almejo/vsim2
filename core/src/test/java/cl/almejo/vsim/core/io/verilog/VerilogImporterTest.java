package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.io.importing.ImportResult;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Map;
import java.util.Optional;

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

    /** Until machines are imported, a {@code $fsm} cell is a note and a text where it would be. */
    @Test
    void unsupportedCellIsANoteAndAText() {
        ImportResult result = VerilogImporter.importModule(
                VerilogTestImports.netlist("detector-101", VerilogLevel.BLOCKS), "detector_101",
                StandardComponentTypes.registry(), List.of(), type -> "No se pudo traducir: " + type);
        ImportNote note = theNote(result, VerilogNotes.UNSUPPORTED_CELL);
        assertThat(note.kind()).isEqualTo(ImportNote.Kind.UNSUPPORTED);
        assertThat(note.arguments()).containsExactly("$fsm");
        assertThat(note.where()).hasValueSatisfying(where -> assertThat(where).startsWith("detector-101.v:"));
        assertThat(note.element()).isEqualTo(Optional.of(result.document().labels().getFirst().id()));
        assertThat(result.document().labels()).extracting(TextLabel::text)
                .containsExactly("No se pudo traducir: $fsm");
        assertThat(inputPinLabels(result.document())).containsExactlyInAnyOrder("clk", "reset", "x");
        assertThat(outputPinLabels(result.document())).containsExactly("z");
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

    @Test
    void nonZeroResetIsAProblem() {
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
        ImportNote note = theNote(result, VerilogNotes.RESET_VALUE);
        assertThat(note.kind()).isEqualTo(ImportNote.Kind.DIFFERENT);
        assertThat(note.arguments()).containsExactly("q", "2");
        assertThat(note.where()).contains("r.v:7");
        Component register = result.document().components().stream()
                .filter(component -> component.typeId().equals(StandardComponentTypes.REGISTER)).findFirst()
                .orElseThrow();
        ExampleSimulation simulation = simulation(result.document());
        set(simulation, Map.of("clk", Value.ZERO, "rst", Value.ZERO, "d", Value.of(2, 3)));
        set(simulation, Map.of("clk", Value.ONE));
        assertThat(output(simulation, "q")).as("still a register").isEqualTo(3);
        assertThat(register.label()).isEqualTo("q");
    }

    // --- helpers ---

    private static ImportNote theNote(ImportResult result, String messageKey) {
        return result.notes().stream().filter(note -> note.messageKey().equals(messageKey)).findFirst()
                .orElseThrow(() -> new AssertionError("no note " + messageKey + " in " + result.notes()));
    }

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
