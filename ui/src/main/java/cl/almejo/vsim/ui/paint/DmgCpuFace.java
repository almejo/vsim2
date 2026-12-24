package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;

import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Arrays;
import java.util.Optional;

/**
 * The face «Con pestañas» of the «DMG-CPU» (mockup 2026-12-23), in a block of {@link #WIDTH} × {@link #HEIGHT} pixels:
 * the title, the CPU buttons beside the speaker and the volume, a row per block with its one-line summary
 * ({@link DmgCpuSummaries}) and, under them, the open block ({@link DmgCpuBlocks}). The size never changes with the
 * open row.
 */
final class DmgCpuFace implements DmgCpuForm {

    static final double WIDTH = 340;
    static final double HEIGHT = 370;
    private static final double CONTROLS_TOP = 20;
    private static final double BUTTONS_WIDTH = 176;
    private static final double BUTTONS_HEIGHT = 20;
    /** The speaker, the bar and the number of the «Sonido» face, moved to the right of the buttons. */
    private static final Point2D VOLUME_SHIFT = new Point2D.Double(40, 1);
    private static final double FIRST_ROW_TOP = 48;
    private static final double ROW_STEP = 22;
    private static final double ROW_HEIGHT = 20;
    private static final double MARK_LEFT = 8;
    private static final double MARK_SIZE = 5;
    private static final double NAME_LEFT = 20;
    private static final double SUMMARY_RIGHT = 332;
    private static final double SUMMARY_GAP = 8;
    private static final float NAME_SIZE = 9f;
    private static final double BLOCK_TOP = 144;

    /** What the palette and a part nobody simulates show: the four machines as they are after a reset. */
    static DmgCpuState sample() {
        return new DmgCpuState(GameBoyCoreFace.sample(), GameBoyVideoPainter.SAMPLE, GameBoySystemFace.sample(),
                GameBoySoundFace.sample());
    }

    /** Whether the chip has one of the problems a loose part is outlined in red for. */
    static boolean hasProblem(DmgCpuState shown) {
        return shown.core().state().problem() != null || !GameBoySystemTexts.notes(shown.system()).isEmpty()
                || !GameBoySoundTexts.notes(shown.sound()).isEmpty();
    }

    @Override
    public double width() {
        return WIDTH;
    }

    @Override
    public double height() {
        return HEIGHT;
    }

    /** The block sits a little under the middle: the names of the top pins take the body's first line. */
    @Override
    public double down() {
        return 3;
    }

    @Override
    public Rectangle2D buttons() {
        return new Rectangle2D.Double(0, CONTROLS_TOP, BUTTONS_WIDTH, BUTTONS_HEIGHT);
    }

    @Override
    public Point2D volumeShift() {
        return VOLUME_SHIFT;
    }

    private static Rectangle2D rowBox(DmgCpuBlock block) {
        return new Rectangle2D.Double(0, FIRST_ROW_TOP + block.ordinal() * ROW_STEP, WIDTH, ROW_HEIGHT);
    }

    @Override
    public Optional<DmgCpuBlock> rowAt(Point2D inContent) {
        return Arrays.stream(DmgCpuBlock.values()).filter(block -> rowBox(block).contains(inContent)).findFirst();
    }

    @Override
    public Optional<GameBoySoundFace.Control> soundControlAt(Point2D inContent, DmgCpuBlock open) {
        Optional<GameBoySoundFace.Control> control = DmgCpuForm.super.soundControlAt(inContent, open);
        if (control.isPresent() || open != DmgCpuBlock.SOUND) {
            return control;
        }
        return DmgCpuForm.switchAt(inContent, new Point2D.Double(0, BLOCK_TOP), WIDTH);
    }

    @Override
    public void paintBody(Graphics2D graphics, DmgCpuState shown, DmgCpuBlock open, Listening listening,
                          ColorScheme scheme) {
        for (DmgCpuBlock block : DmgCpuBlock.values()) {
            row(graphics, block, block == open, DmgCpuSummaries.of(block, shown, listening, scheme), scheme);
        }
        Graphics2D content = (Graphics2D) graphics.create();
        content.translate(0, BLOCK_TOP);
        DmgCpuBlocks.paint(content, open, shown, listening, WIDTH, scheme);
        content.dispose();
    }

    private static void row(Graphics2D graphics, DmgCpuBlock block, boolean open, DmgCpuSummaries.Summary summary,
                            ColorScheme scheme) {
        Rectangle2D box = rowBox(block);
        DmgCpuSummaries.box(graphics, box, open, scheme);
        mark(graphics, box.getCenterY(), open, scheme);
        PartPanels.text(graphics, block.title(), NAME_LEFT, box.getCenterY(), NAME_SIZE, scheme.text(),
                PainterSupport.ALIGN_LEFT, false);
        double room = SUMMARY_RIGHT - NAME_LEFT - SUMMARY_GAP
                - PartPanels.width(graphics, block.title(), NAME_SIZE, false);
        summary.paint(graphics, SUMMARY_RIGHT, box.getCenterY(), room, PainterSupport.ALIGN_RIGHT);
    }

    /** A small triangle before the row's name: down when the block is open, to the right when not. */
    private static void mark(Graphics2D graphics, double middle, boolean open, ColorScheme scheme) {
        double half = MARK_SIZE / 2;
        Path2D triangle = new Path2D.Double();
        if (open) {
            triangle.moveTo(MARK_LEFT, middle - half / 2);
            triangle.lineTo(MARK_LEFT + MARK_SIZE, middle - half / 2);
            triangle.lineTo(MARK_LEFT + half, middle + half);
        } else {
            triangle.moveTo(MARK_LEFT, middle - half);
            triangle.lineTo(MARK_LEFT + half + 1, middle);
            triangle.lineTo(MARK_LEFT, middle + half);
        }
        triangle.closePath();
        graphics.setColor(PartPanels.dim(scheme));
        graphics.fill(triangle);
    }
}
