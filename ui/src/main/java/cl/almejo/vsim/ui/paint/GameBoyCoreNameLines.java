package cl.almejo.vsim.ui.paint;

import java.util.ArrayList;
import java.util.List;

/**
 * The lines the pins' names of one edge are packed in: a name goes on the first line where it touches no name already
 * there (a gap of {@code gap} counts as touching), else on the last one. It knows widths only, not graphics, so it is
 * tested on its own.
 */
final class GameBoyCoreNameLines {

    /** The stretch of the edge a name takes, from {@code start} to {@code end}. */
    record Span(double start, double end) {

        boolean touches(Span other, double gap) {
            return start < other.end + gap && end + gap > other.start;
        }
    }

    private final List<List<Span>> taken = new ArrayList<>();
    private final double gap;

    /** Lines for the names of one edge: {@code lines} of them, names kept {@code gap} apart. */
    GameBoyCoreNameLines(int lines, double gap) {
        this.gap = gap;
        for (int line = 0; line < lines; line++) {
            taken.add(new ArrayList<>());
        }
    }

    /** The line (0 is the first) {@code span} goes on, which now holds it. */
    int place(Span span) {
        int line = 0;
        while (line < taken.size() - 1 && touchesLine(taken.get(line), span)) {
            line++;
        }
        taken.get(line).add(span);
        return line;
    }

    private boolean touchesLine(List<Span> spans, Span span) {
        return spans.stream().anyMatch(other -> span.touches(other, gap));
    }
}
