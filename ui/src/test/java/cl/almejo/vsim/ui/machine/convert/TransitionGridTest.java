package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.machine.convert.FlipFlopKind;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Background;
import cl.almejo.vsim.ui.machine.MachineFixtures;
import cl.almejo.vsim.ui.paint.ColorScheme;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.Action;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Step 3's table made easier to read: bands per state, column groups, state names that fit, a row that stays. */
class TransitionGridTest {

    @BeforeEach
    void spanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private ConversionAssistant assistant() {
        ConversionAssistantModel model = new ConversionAssistantModel(MachineFixtures.detector(), "Detector 11",
                "circuito-1", "Detector 11 · circuito", name -> Optional.empty(), StandardComponentTypes.registry(),
                Background.inline());
        return new ConversionAssistant(model, definition -> { }, () -> ColorScheme.LIGHT, () -> false);
    }

    private TransitionGrid grid(ConversionAssistant assistant) {
        assistant.show(ConversionAssistant.Step.TABLE);
        return assistant.tableStep().table();
    }

    private static TransitionTableModel model(TransitionGrid grid) {
        return (TransitionTableModel) grid.getModel();
    }

    @Test
    void rowsOfTheSameStateShareABandAndNeighbourStatesAlternate() {
        TransitionTableModel model = model(grid(assistant()));

        List<Integer> bands = new ArrayList<>();
        for (int row = 0; row < model.getRowCount(); row++) {
            bands.add(model.bandOf(row));
        }

        // S0, S0, S1, S1, unused code, unused code, S2, S2
        assertThat(bands).containsExactly(0, 0, 1, 1, 0, 0, 1, 1);
    }

    @Test
    void columnsFallInGroupsStateInputsNextOutputs() {
        TransitionTableModel model = model(grid(assistant()));

        List<Integer> groups = new ArrayList<>();
        for (int column = 0; column < model.getColumnCount(); column++) {
            groups.add(model.groupOf(column));
        }

        // estado Q1 Q0 | x | próximo Q1⁺ Q0⁺ | Z
        assertThat(groups).containsExactly(0, 0, 0, 1, 2, 2, 2, 3);
    }

    @Test
    void withJkTheExcitationColumnsAreAGroupOfTheirOwn() {
        ConversionAssistant assistant = assistant();
        assistant.model().chooseFlipFlops(FlipFlopKind.JK);
        TransitionTableModel model = model(grid(assistant));

        List<Integer> groups = new ArrayList<>();
        for (int column = 0; column < model.getColumnCount(); column++) {
            groups.add(model.groupOf(column));
        }

        // estado Q1 Q0 | x | próximo Q1⁺ Q0⁺ | J1 K1 J0 K0 | Z
        assertThat(groups).containsExactly(0, 0, 0, 1, 2, 2, 2, 3, 3, 3, 3, 4);
    }

    @Test
    void stateColumnsAreAsWideAsTheLongestNameAndBitColumnsNarrower() {
        TransitionGrid grid = grid(assistant());
        int widest = grid.getFontMetrics(grid.getFont()).stringWidth("no se usa");

        assertThat(grid.getColumnModel().getColumn(0).getPreferredWidth()).isGreaterThanOrEqualTo(widest);
        assertThat(grid.getColumnModel().getColumn(4).getPreferredWidth()).isGreaterThanOrEqualTo(
                grid.getFontMetrics(grid.getFont()).stringWidth("próximo"));
        assertThat(grid.getColumnModel().getColumn(1).getPreferredWidth())
                .isLessThan(grid.getColumnModel().getColumn(0).getPreferredWidth());
    }

    @Test
    void keysMoveTheSelectedRowAndAClickedRowStays() {
        TransitionGrid grid = grid(assistant());

        grid.setRowSelectionInterval(2, 2);
        press(grid, "selectNextRow");
        assertThat(grid.getSelectedRow()).isEqualTo(3);
        press(grid, "selectPreviousRow");
        press(grid, "selectPreviousRow");
        assertThat(grid.getSelectedRow()).isEqualTo(1);
    }

    @Test
    void theRowUnderThePointerIsMarkedUntilItLeaves() {
        TransitionGrid grid = grid(assistant());

        grid.hover(5);
        assertThat(grid.hoveredRow()).isEqualTo(5);
        grid.hover(-1);
        assertThat(grid.hoveredRow()).isEqualTo(-1);
        assertThat(grid.bandColor(0)).isNotEqualTo(grid.bandColor(1));
    }

    private static void press(TransitionGrid grid, String actionName) {
        Action action = grid.getActionMap().get(actionName);
        action.actionPerformed(new ActionEvent(grid, ActionEvent.ACTION_PERFORMED, actionName));
    }
}
