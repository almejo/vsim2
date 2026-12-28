package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.computer.riscv.Rv32Disassembler;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.Test;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Where each face that has labelled value cells puts the label and the value inside its cell: every caller of
 * {@link PartPanels#valueCell} keeps its own insets.
 */
class ValueCellPositionsTest {

    private static final ColorScheme SCHEME = ColorScheme.LIGHT;
    /** Higher than any cell, lower than any panel. */
    private static final double TALLEST_CELL = 21;
    private static final double TOLERANCE = 0.5;

    @Test
    void theRegistersOfThe6502AreSevenPixelsInFromBothSides() {
        GlyphRecordingGraphics graphics = painted(painter -> Cpu6502InspectorFace.paint(painter,
                Cpu6502Samples.stopped(), SCHEME));

        for (String register : List.of("A", "X", "Y", "PC", "S")) {
            assertInsets(graphics, register, 7, 7);
        }
    }

    @Test
    void theStackPageOfThe6502EndsWhereItsValueStarts() {
        GlyphRecordingGraphics graphics = painted(painter -> Cpu6502InspectorFace.paint(painter,
                Cpu6502Samples.stopped(), SCHEME));
        List<GlyphRecordingGraphics.GlyphRun> runs = runsIn(graphics, cellOf(graphics, "S"));
        GlyphRecordingGraphics.GlyphRun value = runs.get(1);
        GlyphRecordingGraphics.GlyphRun page = runs.get(2);

        assertThat(page.text()).isEqualTo("01");
        assertThat(right(graphics, page)).isCloseTo(value.anchor().getX(), within(TOLERANCE));
    }

    @Test
    void theRegistersOfTheGameBoyCoreAreFiveAndSevenPixelsIn() {
        GlyphRecordingGraphics graphics = painted(painter -> GameBoyCoreInspectorFace.paint(painter,
                GameBoyCoreSamples.stopped(), SCHEME));

        for (String register : List.of("A", "F", "B", "C", "D", "E", "H", "L", "PC", "SP")) {
            assertInsets(graphics, register, 5, 7);
        }
    }

    @Test
    void theRegistersOfTheRiscvAreFivePixelsInFromBothSides() {
        GlyphRecordingGraphics graphics = painted(painter -> RiscvCoreInspectorFace.paint(painter,
                RiscvCoreSamples.unanswered(), SCHEME));

        for (int register : List.of(0, 1, 2, 31)) {
            assertInsets(graphics, Rv32Disassembler.register(register), 5, 5);
        }
    }

    @Test
    void theStateCellsOfTheRiscvAreFiveAndSixPixelsIn() {
        GlyphRecordingGraphics graphics = painted(painter -> RiscvCoreInspectorFace.paint(painter,
                RiscvCoreSamples.unanswered(), SCHEME));

        assertInsets(graphics, Messages.text("riscvCore.face.pc"), 5, 6);
        assertInsets(graphics, Messages.text("riscvCore.face.mode"), 5, 6);
    }

    private static GlyphRecordingGraphics painted(Consumer<Graphics2D> face) {
        GlyphRecordingGraphics graphics = GlyphRecordingGraphics.onImage(800, 800);
        face.accept(graphics);
        return graphics;
    }

    /** The cell whose label, at its left, is {@code label}. */
    private static Rectangle2D cellOf(GlyphRecordingGraphics graphics, String label) {
        return graphics.roundedFills().stream()
                .filter(fill -> fill.getHeight() <= TALLEST_CELL)
                .filter(fill -> graphics.glyphRuns().stream()
                        .anyMatch(run -> run.text().equals(label) && fill.contains(run.anchor())))
                .findFirst().orElseThrow(() -> new AssertionError("no cell labelled " + label));
    }

    /** The texts in {@code cell}: its label first, then from the rightmost to the left. */
    private static List<GlyphRecordingGraphics.GlyphRun> runsIn(GlyphRecordingGraphics graphics, Rectangle2D cell) {
        List<GlyphRecordingGraphics.GlyphRun> inside = graphics.glyphRuns().stream()
                .filter(run -> cell.contains(run.anchor())).toList();
        Comparator<GlyphRecordingGraphics.GlyphRun> leftwards = Comparator
                .comparingDouble((GlyphRecordingGraphics.GlyphRun run) -> run.anchor().getX()).reversed();
        List<GlyphRecordingGraphics.GlyphRun> ordered = new java.util.ArrayList<>(inside.subList(0, 1));
        ordered.addAll(inside.stream().skip(1).sorted(leftwards).toList());
        return ordered;
    }

    private static double right(GlyphRecordingGraphics graphics, GlyphRecordingGraphics.GlyphRun run) {
        return run.anchor().getX() + PartPanels.width(graphics, run.text(), PartPanels.VALUE_SIZE, true);
    }

    private static void assertInsets(GlyphRecordingGraphics graphics, String label, double labelInset,
                                     double valueInset) {
        Rectangle2D cell = cellOf(graphics, label);
        List<GlyphRecordingGraphics.GlyphRun> runs = runsIn(graphics, cell);

        assertThat(runs.getFirst().text()).isEqualTo(label);
        assertThat(runs.getFirst().anchor().getX() - cell.getX()).as("label of %s", label)
                .isCloseTo(labelInset, within(TOLERANCE));
        assertThat(cell.getMaxX() - right(graphics, runs.get(1))).as("value of %s", label)
                .isCloseTo(valueInset, within(TOLERANCE));
    }
}
