package cl.almejo.vsim.ui.paint;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.ui.paint.GameBoyCoreNameLines.Span;
import org.junit.jupiter.api.Test;

/** Where the pins' names of an edge are packed: the first line where one touches no other, else the last. */
class GameBoyCoreNameLinesTest {

    private static final double GAP = 2;

    @Test
    void namesThatDoNotTouchShareTheFirstLine() {
        GameBoyCoreNameLines lines = new GameBoyCoreNameLines(2, GAP);

        assertThat(lines.place(new Span(0, 20))).isZero();
        assertThat(lines.place(new Span(30, 50))).isZero();
    }

    @Test
    void aNameCloserThanTheGapGoesToTheNextLine() {
        GameBoyCoreNameLines lines = new GameBoyCoreNameLines(2, GAP);
        lines.place(new Span(0, 20));

        assertThat(lines.place(new Span(21, 40))).isOne();
        assertThat(lines.place(new Span(10, 30))).isOne();
    }

    @Test
    void whenEveryLineIsTakenItGoesOnTheLastOne() {
        GameBoyCoreNameLines lines = new GameBoyCoreNameLines(2, GAP);
        lines.place(new Span(0, 20));
        lines.place(new Span(10, 30));

        assertThat(lines.place(new Span(15, 25))).isOne();
    }

    @Test
    void aNameExactlyTheGapAwayStaysOnTheLine() {
        GameBoyCoreNameLines lines = new GameBoyCoreNameLines(2, GAP);
        lines.place(new Span(0, 20));

        assertThat(lines.place(new Span(22, 40))).isZero();
    }
}
