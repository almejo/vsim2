package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.verilog.LayeredPlacement.Edge;
import cl.almejo.vsim.core.io.verilog.LayeredPlacement.Role;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LayeredPlacementTest {

    /**
     * A counter: input 0 (en) and a constant 1 feed an adder (2), the adder and en a mux (3), the mux a register (4)
     * whose output goes back to the adder and the mux and out to an output (5).
     */
    @Test
    void theRegisterCutsTheLoopAndComesAfterItsLogic() {
        List<Role> roles = List.of(Role.INPUT, Role.CONSTANT, Role.OTHER, Role.OTHER, Role.SEQUENTIAL, Role.OUTPUT);
        List<Edge> edges = List.of(new Edge(1, 2), new Edge(2, 3), new Edge(0, 3), new Edge(3, 4), new Edge(4, 2),
                new Edge(4, 3), new Edge(4, 5));
        assertThat(LayeredPlacement.columns(roles, edges))
                .containsExactly(List.of(0), List.of(1), List.of(2), List.of(3), List.of(4), List.of(5));
    }

    @Test
    void aConstantGoesRightBeforeItsReaderNotWithTheInputs() {
        List<Role> roles = List.of(Role.INPUT, Role.OTHER, Role.OTHER, Role.CONSTANT, Role.OUTPUT);
        List<Edge> edges = List.of(new Edge(0, 1), new Edge(1, 2), new Edge(3, 2), new Edge(2, 4));
        List<List<Integer>> columns = LayeredPlacement.columns(roles, edges);
        assertThat(columns.getFirst()).containsExactly(0);
        assertThat(columns.get(1)).containsExactlyInAnyOrder(1, 3);
        assertThat(columns.get(2)).containsExactly(2);
        assertThat(columns.getLast()).containsExactly(4);
    }

    /** A constant read only by an output pin stands before the outputs' column, never past it. */
    @Test
    void aConstantFeedingAnOutputStandsBeforeTheOutputs() {
        List<Role> roles = List.of(Role.INPUT, Role.OTHER, Role.CONSTANT, Role.OUTPUT, Role.OUTPUT);
        List<Edge> edges = List.of(new Edge(0, 1), new Edge(1, 3), new Edge(2, 4));
        List<List<Integer>> columns = LayeredPlacement.columns(roles, edges);
        assertThat(columns.getLast()).containsExactlyInAnyOrder(3, 4);
        assertThat(columns.subList(1, columns.size() - 1)).anySatisfy(column -> assertThat(column).contains(2));
    }

    /** With nothing but a constant and an output, the constant still gets a column of its own before it. */
    @Test
    void aConstantAloneBeforeAnOutputGetsItsOwnColumn() {
        List<Role> roles = List.of(Role.INPUT, Role.CONSTANT, Role.OUTPUT);
        List<Edge> edges = List.of(new Edge(1, 2));
        assertThat(LayeredPlacement.columns(roles, edges))
                .containsExactly(List.of(0), List.of(1), List.of(2));
    }

    @Test
    void theOrderFollowsTheNeighbours() {
        // inputs 0 and 1 cross over to 3 and 2: the second column is ordered 3, 2
        List<Role> roles = List.of(Role.INPUT, Role.INPUT, Role.OTHER, Role.OTHER);
        List<Edge> edges = List.of(new Edge(0, 3), new Edge(1, 2));
        assertThat(LayeredPlacement.columns(roles, edges).get(1)).containsExactly(3, 2);
    }

    @Test
    void aCombinationalLoopStillGetsColumns() {
        List<Role> roles = List.of(Role.INPUT, Role.OTHER, Role.OTHER, Role.OUTPUT);
        List<Edge> edges = List.of(new Edge(0, 1), new Edge(1, 2), new Edge(2, 1), new Edge(2, 3));
        assertThat(LayeredPlacement.columns(roles, edges).stream().mapToInt(List::size).sum()).isEqualTo(4);
    }

    @Test
    void poolingKeepsTheOrderNearestTheWishes() {
        assertThat(ColumnsAndRows.pooledNonDecreasing(new double[] {0, 5, 3, 10}))
                .containsExactly(0, 4, 4, 10);
        assertThat(ColumnsAndRows.pooledNonDecreasing(new double[] {2, 1, 0})).containsExactly(1, 1, 1);
    }
}
