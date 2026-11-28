package cl.almejo.vsim.ui.truthtable;

import cl.almejo.vsim.core.truthtable.Column;
import cl.almejo.vsim.core.truthtable.Row;
import cl.almejo.vsim.core.truthtable.TruthTable;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;

/** The truth table window's content, built without its window (the tutorial paints it into a picture). */
class TruthTablePanelTest {

    private final TruthTable table = new TruthTable(
            List.of(new Column("A", "c1", 1)),
            List.of(new Column("Y", "c2", 1)),
            List.of(new Row(List.of(Value.ZERO), List.of(Value.ZERO), true),
                    new Row(List.of(Value.ONE), List.of(Value.ONE), true)),
            false);

    @BeforeEach
    void spanish() {
        Messages.initialize(Messages.SPANISH);
    }

    @Test
    void theContentShowsATableWithoutAWindow() {
        TruthTablePanel panel = new TruthTablePanel(new TruthTableContents.NoControls(), () -> { }, () -> { });

        panel.showTable(table);
        panel.showCurrentRow(OptionalInt.of(1));
        panel.allowTryingRows(true);
        panel.offerWizard(Optional.empty());

        assertThat(panel.shown()).isSameAs(table);
        assertThat(panel.grid().getRowCount()).isEqualTo(2);
        assertThat(((TruthTableModel) panel.grid().getModel()).isCurrent(1)).isTrue();
        assertThat(panel.getPreferredSize().width).isPositive();
    }

    @Test
    void theCloseButtonRunsTheGivenClose() {
        boolean[] closed = new boolean[1];
        TruthTablePanel panel = new TruthTablePanel(new TruthTableContents.NoControls(), () -> { },
                () -> closed[0] = true);

        panel.closeButton().doClick();

        assertThat(closed[0]).isTrue();
    }
}
