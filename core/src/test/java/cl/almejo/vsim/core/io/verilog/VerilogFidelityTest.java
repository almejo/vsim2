package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.io.importing.ImportResult;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.core.io.verilog.VerilogImporterTest.output;
import static cl.almejo.vsim.core.io.verilog.VerilogImporterTest.set;
import static cl.almejo.vsim.core.io.verilog.VerilogImporterTest.simulation;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Where the import used to be wrong or silent (the final review of «Importar Verilog», items 2 to 11): each case
 * simulates the imported circuit like the Verilog source says, or checks the note that says what differs.
 */
class VerilogFidelityTest {

    private static List<ImportNote> notes(Imported imported, String messageKey) {
        return imported.result().notes().stream().filter(note -> note.messageKey().equals(messageKey)).toList();
    }

    private static String labelOf(ImportResult result, ImportNote note) {
        ElementId element = note.element().orElseThrow(() -> new AssertionError("no element in " + note));
        return result.document().component(element).map(Component::label).orElseThrow();
    }

    // --- right shifts of an operand wider than the result ---

    /** {@code estrecho = w >> s}, {@code aritmetico = sw >>> s} (both 4 bits of an 8-bit operand), {@code ancho}. */
    @Test
    void rightShiftOfAWiderOperandShiftsTheWholeOperandThenCuts() {
        ExampleSimulation simulation = simulation(VerilogTestImports.imported("desplazamientos", VerilogLevel.BLOCKS));
        for (int operand = 0; operand < 256; operand += 5) {
            for (int amount = 0; amount < 4; amount++) {
                set(simulation, Map.of("w", Value.of(8, operand), "sw", Value.of(8, operand),
                        "s", Value.of(2, amount)));
                int signedOperand = (byte) operand;
                assertThat(output(simulation, "estrecho")).as("w=%d s=%d", operand, amount)
                        .isEqualTo((operand >> amount) & 0xF);
                assertThat(output(simulation, "aritmetico")).as("sw=%d s=%d", signedOperand, amount)
                        .isEqualTo((signedOperand >> amount) & 0xF);
                assertThat(output(simulation, "ancho")).as("ancho w=%d s=%d", operand, amount)
                        .isEqualTo(operand >> amount);
            }
        }
    }

    // --- latches ---

    @ParameterizedTest
    @EnumSource(VerilogLevel.class)
    void anInferredLatchHoldsWhileClosed(VerilogLevel level) {
        ExampleSimulation simulation = simulation(VerilogTestImports.imported("cerrojo", level));
        set(simulation, Map.of("en", Value.ONE, "d", Value.of(2, 2)));
        assertThat(output(simulation, "q")).as("open: follows d").isEqualTo(2);
        set(simulation, Map.of("en", Value.ZERO));
        set(simulation, Map.of("d", Value.of(2, 1)));
        assertThat(output(simulation, "q")).as("closed: holds").isEqualTo(2);
        set(simulation, Map.of("en", Value.ONE));
        assertThat(output(simulation, "q")).as("open again").isEqualTo(1);
    }

    // --- initial values ---

    @ParameterizedTest
    @EnumSource(VerilogLevel.class)
    void anInitialValueIsNotedOnceWithItsName(VerilogLevel level) {
        Imported imported = VerilogTestImports.imported("inicial", level);

        assertThat(notes(imported, VerilogNotes.INITIAL_VALUE)).singleElement().satisfies(note -> {
            assertThat(note.kind()).isEqualTo(ImportNote.Kind.DIFFERENT);
            assertThat(note.arguments()).containsExactly("valor", "13");
            assertThat(note.where()).hasValueSatisfying(place -> assertThat(place).startsWith("inicial.v:7"));
        });
    }

    @Test
    void aZeroInitialValueIsNotANote() {
        assertThat(notes(VerilogTestImports.imported("contador", VerilogLevel.BLOCKS), VerilogNotes.INITIAL_VALUE))
                .isEmpty();
    }

    // --- glue notes keep their name and their place ---

    @Test
    void undefinedBitsInTwoPlacesAreTwoNotesEachWithItsPortAndElement() {
        Imported imported = VerilogTestImports.imported("indefinidos", VerilogLevel.BLOCKS);

        List<ImportNote> undefined = notes(imported, VerilogNotes.UNDEFINED_BITS);

        assertThat(undefined).hasSize(2);
        assertThat(undefined).extracting(note -> note.arguments().getFirst()).containsExactlyInAnyOrder("u", "t");
        for (ImportNote note : undefined) {
            assertThat(labelOf(imported.result(), note)).isEqualTo(note.arguments().getFirst());
        }
    }

    private static final String TWO_UNDRIVEN_PORTS = """
            {"modules": {"m": {"attributes": {"top": "1"},
              "ports": {"a": {"direction": "input", "bits": [2]},
                        "y": {"direction": "output", "bits": [3, 4]},
                        "z": {"direction": "output", "bits": ["0", 5]}},
              "cells": {"n": {"hide_name": 1, "type": "$not",
                "parameters": {"A_SIGNED": 0, "A_WIDTH": 1, "Y_WIDTH": 1},
                "port_directions": {"A": "input", "Y": "output"}, "connections": {"A": [2], "Y": [3]}}},
              "netnames": {"y": {"hide_name": 0, "bits": [3, 4]}, "z": {"hide_name": 0, "bits": ["0", 5]}}}}}
            """;

    @Test
    void undrivenBitsOfTwoPortsAreTwoNotesNamingTheBitsAndGoingToThePort() {
        Imported imported = VerilogTestImports.imported(VerilogTestImports.netlistOf(TWO_UNDRIVEN_PORTS),
                VerilogLayout.TunnelRule.DEFAULT);

        List<ImportNote> undriven = notes(imported, VerilogNotes.UNDRIVEN);

        assertThat(undriven).extracting(note -> note.arguments().getFirst())
                .containsExactlyInAnyOrder("y[1]", "z[1]");
        for (ImportNote note : undriven) {
            assertThat(labelOf(imported.result(), note)).isEqualTo(note.arguments().getFirst().substring(0, 1));
        }
    }

    @Test
    void twoDriversOfOneBitAreNotedOnTheSecondPart() {
        Imported imported = VerilogTestImports.imported(VerilogTestImports.netlistOf("""
                {"modules": {"m": {"attributes": {"top": "1"},
                  "ports": {"a": {"direction": "input", "bits": [2]}, "b": {"direction": "input", "bits": [3]},
                            "y": {"direction": "output", "bits": [4]}},
                  "cells": {"n1": {"hide_name": 1, "type": "$not",
                    "parameters": {"A_SIGNED": 0, "A_WIDTH": 1, "Y_WIDTH": 1},
                    "port_directions": {"A": "input", "Y": "output"}, "connections": {"A": [2], "Y": [4]}},
                   "n2": {"hide_name": 1, "type": "$not",
                    "parameters": {"A_SIGNED": 0, "A_WIDTH": 1, "Y_WIDTH": 1},
                    "port_directions": {"A": "input", "Y": "output"}, "connections": {"A": [3], "Y": [4]}}},
                  "netnames": {"y": {"hide_name": 0, "bits": [4]}}}}}
                """), VerilogLayout.TunnelRule.DEFAULT);

        assertThat(notes(imported, VerilogNotes.TWO_DRIVERS)).singleElement().satisfies(note -> {
            assertThat(note.arguments()).containsExactly("y");
            assertThat(note.element()).isPresent();
        });
    }

    // --- resets to a value other than 0 ---

    @ParameterizedTest
    @EnumSource(VerilogLevel.class)
    void anAsynchronousResetToFiveLoadsFiveWithoutAClockEdge(VerilogLevel level) {
        Imported imported = VerilogTestImports.imported("reinicio-cinco", level);
        assertThat(imported.result().notes()).as("exact: nothing to note").isEmpty();
        ExampleSimulation simulation = simulation(imported);

        set(simulation, Map.of("clk", Value.ZERO, "rst", Value.ZERO, "d", Value.of(4, 3)));
        set(simulation, Map.of("clk", Value.ONE));
        assertThat(output(simulation, "q")).isEqualTo(3);
        set(simulation, Map.of("rst", Value.ONE));
        assertThat(output(simulation, "q")).as("loaded 5 by the reset alone").isEqualTo(5);
        set(simulation, Map.of("rst", Value.ZERO));
        assertThat(output(simulation, "q")).as("holds 5 after the reset").isEqualTo(5);
        set(simulation, Map.of("clk", Value.ZERO));
        set(simulation, Map.of("d", Value.of(4, 10)));
        set(simulation, Map.of("clk", Value.ONE));
        assertThat(output(simulation, "q")).as("loads d again").isEqualTo(10);
    }

    // --- a bit chosen by a variable index ---

    @Test
    void aVariableBitSelectIsTheBitSelectorAndASliceIsNoted() {
        Imported imported = VerilogTestImports.imported("indice-variable", VerilogLevel.BLOCKS);
        ExampleSimulation simulation = simulation(imported);

        for (int value : new int[]{0xA5, 0x3C, 0xFF}) {
            for (int index = 0; index < 8; index++) {
                set(simulation, Map.of("a", Value.of(8, value), "s", Value.of(3, index)));
                assertThat(output(simulation, "bit1")).as("a=%x s=%d", value, index)
                        .isEqualTo((value >> index) & 1);
            }
        }
        assertThat(imported.result().notes()).singleElement().satisfies(note -> {
            assertThat(note.messageKey()).isEqualTo(VerilogNotes.UNSUPPORTED_CELL);
            assertThat(note.arguments()).containsExactly("$shiftx");
        });
    }

    // --- machine outputs left undefined ---

    @Test
    void undefinedMachineOutputsAreNoted() {
        List<YosysBit> inputs = FsmFixtures.inputNets(1);
        YosysCell fsm = FsmFixtures.cell(2, 1, inputs, 1, List.of(
                FsmFixtures.row(0, "-", 1, "x"), FsmFixtures.row(1, "-", 0, "1")));

        Optional<FsmImport> imported = FsmMachines.build(fsm, FsmFixtures.module(fsm, inputs, 1), "maquina",
                "Máquina", List.of());

        assertThat(imported.orElseThrow().notes()).filteredOn(note ->
                note.messageKey().equals(FsmMachines.OUTPUT_UNDEFINED)).singleElement().satisfies(note -> {
                    assertThat(note.kind()).isEqualTo(ImportNote.Kind.APPROXIMATED);
                    assertThat(note.arguments()).containsExactly("Máquina", "y");
                });
    }

    @Test
    void definedMachineOutputsAreNotNoted() {
        List<YosysBit> inputs = FsmFixtures.inputNets(1);
        YosysCell fsm = FsmFixtures.cell(2, 1, inputs, 1, List.of(
                FsmFixtures.row(0, "-", 1, "0"), FsmFixtures.row(1, "-", 0, "1")));

        Optional<FsmImport> imported = FsmMachines.build(fsm, FsmFixtures.module(fsm, inputs, 1), "maquina",
                "Máquina", List.of());

        assertThat(imported.orElseThrow().notes()).noneMatch(note ->
                note.messageKey().equals(FsmMachines.OUTPUT_UNDEFINED));
    }
}
