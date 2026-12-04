package cl.almejo.vsim.core.io.verilog;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FsmTableTest {

    @Test
    void detectorStateTableIsCodesZeroTwoOne() {
        FsmTable table = FsmTable.of(FsmFixtures.fsm(FsmFixtures.module("detector-101.bloques.json")));

        assertThat(table.stateBits()).isEqualTo(2);
        assertThat(table.codes()).containsExactly(0L, 2L, 1L);
        assertThat(table.resetIndex()).isZero();
        assertThat(table.inputWidth()).isEqualTo(1);
        assertThat(table.outputWidth()).isEqualTo(1);
    }

    @Test
    void detectorTransitionsAreReadFromTheLastRowOfTheString() {
        FsmTable table = FsmTable.of(FsmFixtures.fsm(FsmFixtures.module("detector-101.bloques.json")));

        // Index 1 is code 2 (S2): with x = 1 it goes to index 2 (code 1, S1) and gives z = 1.
        assertThat(table.transitions()).hasSize(6).containsExactly(
                new FsmTable.Transition(0, "0", 0, "0"),
                new FsmTable.Transition(0, "1", 2, "0"),
                new FsmTable.Transition(1, "0", 0, "0"),
                new FsmTable.Transition(1, "1", 2, "1"),
                new FsmTable.Transition(2, "0", 1, "0"),
                new FsmTable.Transition(2, "1", 2, "0"));
    }

    @Test
    void inputBitsAreIndexedLeastSignificantFirst() {
        // CTRL_IN is [CLK (net 4), rst_n (net 3)]: in the table string rst_n comes first.
        FsmTable table = FsmTable.of(FsmFixtures.fsm(FsmFixtures.module("maquina-sincrona.bloques.json")));

        // From B (index 2, code 1) with CLK = 1 and rst_n = 1 to C (index 1, code 2).
        assertThat(table.transitions()).contains(new FsmTable.Transition(2, "11", 1, "0"));
        // From any state with rst_n = 0 to A: inputs "-0" (CLK any, rst_n 0).
        assertThat(table.transitions()).contains(new FsmTable.Transition(2, "-0", 0, "0"));
    }

    @Test
    void outputBitsAreIndexedLeastSignificantFirst() {
        // CTRL_OUT is [verde, amarillo, rojo]; VERDE (index 0) gives verde = 1 and goes to AMARILLO (index 2).
        FsmTable table = FsmTable.of(FsmFixtures.fsm(FsmFixtures.module("semaforo.bloques.json")));

        assertThat(table.transitions()).contains(new FsmTable.Transition(0, "", 2, "100"));
    }
}
