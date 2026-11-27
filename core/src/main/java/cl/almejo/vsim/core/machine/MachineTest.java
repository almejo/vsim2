package cl.almejo.vsim.core.machine;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A saved test of a machine («Modo prueba»): the name the student gives it and its columns, one per clock edge, run
 * from the initial state ({@link MachineTestRun}). The {@code id} is a slug ({@code p1}, {@code p2}…) that stays when
 * the test is renamed. A test lives only in the circuit file, never in «Mis componentes» (the user's rule,
 * 2026-11-17; {@link MachineDefinitions#forLibrary}). {@code resetRow} says the table shows the {@code RST} row
 * even while no column resets (the user added it); a test with a reset shows it anyway ({@link #showsReset}).
 * {@code compareWith} is the id of the circuit's component the test runs beside the machine («Comparar con»,
 * {@link ComponentComparison}); empty when it compares with nothing. The component may be gone: the test keeps the id.
 */
public record MachineTest(String id, String name, List<TestColumn> columns, boolean resetRow,
                          Optional<String> compareWith) {

    /** A test without the {@code RST} row, comparing with nothing. */
    public MachineTest(String id, String name, List<TestColumn> columns) {
        this(id, name, columns, false);
    }

    /** A test comparing with nothing. */
    public MachineTest(String id, String name, List<TestColumn> columns, boolean resetRow) {
        this(id, name, columns, resetRow, Optional.empty());
    }

    public MachineTest {
        StateMachine.requireId(id, "test");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(compareWith, "compareWith");
        columns = List.copyOf(columns);
        if (columns.isEmpty() || columns.size() > MachineTests.MAXIMUM_COLUMNS) {
            throw new IllegalArgumentException("a test has 1 to " + MachineTests.MAXIMUM_COLUMNS + " columns, not "
                    + columns.size());
        }
    }

    /** A new test with {@code columns} columns, every input 0 and nothing expected: «Prueba 1» before any change. */
    public static MachineTest empty(String id, String name, int columns) {
        return new MachineTest(id, name, Collections.nCopies(columns, TestColumn.EMPTY));
    }

    public MachineTest withName(String newName) {
        return new MachineTest(id, newName, columns, resetRow, compareWith);
    }

    public MachineTest withColumns(List<TestColumn> newColumns) {
        return new MachineTest(id, name, newColumns, resetRow, compareWith);
    }

    public MachineTest withResetRow(boolean shown) {
        return new MachineTest(id, name, columns, shown, compareWith);
    }

    /** This test comparing with the component {@code definitionId} of the circuit (empty: with nothing). */
    public MachineTest withCompareWith(Optional<String> definitionId) {
        return new MachineTest(id, name, columns, resetRow, definitionId);
    }

    /** Whether the table shows the {@code RST} row: the user added it, or some column resets. */
    public boolean showsReset() {
        return resetRow || columns.stream().anyMatch(TestColumn::reset);
    }

    /** This test under another id: a duplicate in the same machine. */
    public MachineTest withId(String newId) {
        return new MachineTest(newId, name, columns, resetRow, compareWith);
    }
}
