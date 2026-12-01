package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.core.logic.Minimization;
import cl.almejo.vsim.core.logic.Minimizer;
import cl.almejo.vsim.core.logic.Term;
import cl.almejo.vsim.core.logic.TruthTableSpec;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

import static org.assertj.core.api.Assertions.assertThat;

/** The maps of one equation of another assistant («Convertir a circuito», step 4), linked through a hover. */
class KarnaughMapsTest {

    @BeforeEach
    void spanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static Minimization minimized(List<String> inputs, IntPredicate one) {
        List<LogicValue> column = new ArrayList<>();
        for (int row = 0; row < 1 << inputs.size(); row++) {
            column.add(one.test(row) ? LogicValue.ONE : LogicValue.ZERO);
        }
        TruthTableSpec spec = new TruthTableSpec("Tabla", inputs, List.of("G", "F"),
                List.of(column, column.stream().map(value -> LogicValue.ZERO).toList()));
        return Minimizer.minimize(spec, Minimization.Form.SUM_OF_PRODUCTS);
    }

    private static Point centerOf(KarnaughMapView view, int group) {
        Rectangle2D piece = view.geometry().pieces(view.drawnGroups().get(group).rectangles(), 4).getFirst()
                .createIntersection(view.geometry().grid());
        return new Point((int) piece.getCenterX(), (int) piece.getCenterY());
    }

    private static void moveTo(KarnaughMapView view, Point point) {
        view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_MOVED, 0, 0, point.x, point.y, 0, false));
    }

    @Test
    void upToFourVariablesItIsOneMapAndHoveringAGroupExplainsIt() {
        // G = B + A'C' (rows 0, 2, 3, 6, 7)
        Minimization minimization = minimized(List.of("A", "B", "C"), row -> List.of(0, 2, 3, 6, 7).contains(row));
        HoverState hover = new HoverState();
        hover.setGroup(-1);
        KarnaughMaps maps = new KarnaughMaps(minimization, 0, hover, () -> false);

        assertThat(maps.mapCount()).isEqualTo(1);
        assertThat(maps.titles()).isEmpty();
        assertThat(maps.why()).isEmpty();
        KarnaughMapView view = maps.view(0);
        view.setSize(400, 400);
        assertThat(view.drawnGroups()).hasSize(2);

        moveTo(view, centerOf(view, 1));

        assertThat(hover.group()).isEqualTo(1);
        assertThat(maps.explainedGroup()).isEqualTo(1);
        assertThat(maps.why()).isNotEmpty();
        assertThat(maps.why().getLast()).startsWith("Queda ");
    }

    @Test
    void fiveVariablesAreTwoMapsAndAGroupInBothReadsAsOne() {
        // G = Q1'Q0 (on both maps) + Q2·Q1·N·P (only on Q2 = 1)
        Minimization minimization = minimized(List.of("Q2", "Q1", "Q0", "N", "P"),
                row -> (row >> 2 & 0b11) == 0b01 || row == 0b11011 || row == 0b11111);
        HoverState hover = new HoverState();
        hover.setGroup(-1);
        KarnaughMaps maps = new KarnaughMaps(minimization, 0, hover, () -> false);
        List<Term> terms = minimization.outputs().getFirst().terms();
        int both = terms.indexOf(new Term(0b01100, 0b00100));
        int one = terms.indexOf(new Term(0b11011, 0b11011));
        assertThat(both).isNotNegative();
        assertThat(one).isNotNegative();

        assertThat(maps.mapCount()).isEqualTo(2);
        assertThat(maps.titles()).containsExactly("Q2 = 0", "Q2 = 1");
        KarnaughMapView low = maps.view(0);
        KarnaughMapView high = maps.view(1);
        assertThat(low.karnaughLayout().inputCount()).isEqualTo(4);
        assertThat(high.tableRow(0, 0)).isEqualTo(16);
        assertThat(low.drawnGroups().get(both).cells()).hasSize(4)
                .isEqualTo(high.drawnGroups().get(both).cells());
        assertThat(low.drawnGroups().get(one).cells()).isEmpty();
        assertThat(high.drawnGroups().get(one).cells()).hasSize(2);
        assertThat(low.groupColor(both)).isEqualTo(high.groupColor(both));

        high.setSize(400, 400);
        moveTo(high, centerOf(high, both));

        assertThat(hover.group()).isEqualTo(both);
        assertThat(low.explainedGroup()).hasValue(both);
        assertThat(high.explainedGroup()).hasValue(both);
        assertThat(hover.row()).isGreaterThanOrEqualTo(16);
        assertThat(high.highlightedCell()).isPresent();
        assertThat(low.highlightedCell()).isEmpty();
        assertThat(maps.why()).isNotEmpty();
    }

    @Test
    void theMapsShowTheTermsTheyAreGivenNotOtherOnes() {
        // G = AB, given as ABC' + ABC: two groups of one cell, not the minimizer's one group of two
        Minimization minimization = minimized(List.of("A", "B", "C"), row -> row >= 6);
        Minimization.OutputExpression given = new Minimization.OutputExpression(0,
                List.of(new Term(0b111, 0b110), new Term(0b111, 0b111)));
        Minimization shown = new Minimization(minimization.spec(), minimization.form(),
                List.of(given, minimization.outputs().get(1)));

        KarnaughMaps maps = new KarnaughMaps(shown, 0, new HoverState(), () -> false);

        assertThat(maps.view(0).drawnGroups()).hasSize(2);
        assertThat(maps.view(0).drawnGroups()).allSatisfy(group -> assertThat(group.cells()).hasSize(1));
    }
}
