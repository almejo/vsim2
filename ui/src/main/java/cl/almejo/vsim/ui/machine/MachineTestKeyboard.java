package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.shortcuts.StandardKeys;

import javax.swing.JComponent;
import javax.swing.KeyStroke;

/**
 * The test table's keys, as the Karnaugh practice binds them ({@code PracticeKeyboard}): ← and → choose the column
 * (the diagram follows), ↑ and ↓ move between the editable rows, Mayús with an arrow stretches a block, 0 and 1 fill
 * the block, Espacio changes each of its cells as a click would, and Supr or Retroceso set its «esperado» cells to
 * «no importa», and Insert adds a column at the end (the «+» after the last column, for those who do not point).
 * Each edit is one step of the draft.
 */
final class MachineTestKeyboard {

    private final MachineTestTableGrid grid;
    private final MachineTestTable table;

    MachineTestKeyboard(MachineTestTableGrid grid, MachineTestTable table) {
        this.grid = grid;
        this.table = table;
    }

    void bindKeys() {
        bind("testLeft", () -> grid.moveTo(grid.model().chosenColumn() - 1, false), StandardKeys.LEFT);
        bind("testRight", () -> grid.moveTo(grid.model().chosenColumn() + 1, false), StandardKeys.RIGHT);
        bind("testUp", () -> grid.moveRow(-1, false), StandardKeys.UP);
        bind("testDown", () -> grid.moveRow(1, false), StandardKeys.DOWN);
        bind("testStretchLeft", () -> grid.moveTo(grid.model().chosenColumn() - 1, true), StandardKeys.SHIFT_LEFT);
        bind("testStretchRight", () -> grid.moveTo(grid.model().chosenColumn() + 1, true), StandardKeys.SHIFT_RIGHT);
        bind("testStretchUp", () -> grid.moveRow(-1, true), StandardKeys.SHIFT_UP);
        bind("testStretchDown", () -> grid.moveRow(1, true), StandardKeys.SHIFT_DOWN);
        bind("testZero", () -> table.fill(grid.block(), false), StandardKeys.ZERO);
        bind("testZero", () -> table.fill(grid.block(), false), StandardKeys.ZERO_ON_KEYPAD);
        bind("testOne", () -> table.fill(grid.block(), true), StandardKeys.ONE);
        bind("testOne", () -> table.fill(grid.block(), true), StandardKeys.ONE_ON_KEYPAD);
        bind("testAdvance", () -> table.advance(grid.block()), StandardKeys.SPACE);
        bind("testNothingExpected", () -> table.clearExpected(grid.block()), StandardKeys.DELETE);
        bind("testNothingExpected", () -> table.clearExpected(grid.block()), StandardKeys.BACK_SPACE);
        bind("testAddColumn", table::addColumn, StandardKeys.INSERT);
    }

    private void bind(String name, Runnable action, KeyStroke stroke) {
        grid.getInputMap(JComponent.WHEN_FOCUSED).put(stroke, name);
        grid.getActionMap().put(name, Actions.unnamed(action));
    }
}
