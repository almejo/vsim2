package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;

import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Arrays;
import java.util.Optional;

/**
 * The face «Compacta» (mockup 2026-12-23): the four summaries, each in its row under the block's name; a click on one
 * shows that block in Propiedades. It has no «Sonido continuo» switch.
 */
final class DmgCpuCompactFace implements DmgCpuForm {

    private static final double WIDTH = 214;
    /** Down to the bottom of the fourth row. */
    private static final double HEIGHT = 184;
    private static final double DOWN = 6;
    private static final double BUTTONS_TOP = 18;
    private static final double BUTTONS_HEIGHT = 20;
    private static final double FIRST_ROW_TOP = 68;
    private static final double ROW_STEP = 29;
    private static final double ROW_HEIGHT = 26;
    private static final double TEXT_LEFT = 7;
    private static final double NAME_ROW = 8;
    private static final double SUMMARY_ROW = 18;
    private static final float NAME_SIZE = 7.5f;
    /** The volume in the middle of its row, under the buttons. */
    private static final Point2D VOLUME_SHIFT = new Point2D.Double(-131, 23);

    private static Rectangle2D rowBox(DmgCpuBlock block) {
        return new Rectangle2D.Double(0, FIRST_ROW_TOP + block.ordinal() * ROW_STEP, WIDTH, ROW_HEIGHT);
    }

    @Override
    public double width() {
        return WIDTH;
    }

    @Override
    public double height() {
        return HEIGHT;
    }

    @Override
    public double down() {
        return DOWN;
    }

    @Override
    public Rectangle2D buttons() {
        return new Rectangle2D.Double(0, BUTTONS_TOP, WIDTH, BUTTONS_HEIGHT);
    }

    @Override
    public Point2D volumeShift() {
        return VOLUME_SHIFT;
    }

    @Override
    public void paintBody(Graphics2D graphics, DmgCpuState shown, DmgCpuBlock open, Listening listening,
                          ColorScheme scheme) {
        for (DmgCpuBlock block : DmgCpuBlock.values()) {
            Rectangle2D box = rowBox(block);
            DmgCpuSummaries.box(graphics, box, false, scheme);
            PartPanels.text(graphics, block.title(), TEXT_LEFT, box.getY() + NAME_ROW, NAME_SIZE,
                    PartPanels.dim(scheme), PainterSupport.ALIGN_LEFT, false);
            DmgCpuSummaries.of(block, shown, listening, scheme).paint(graphics, TEXT_LEFT,
                    box.getY() + SUMMARY_ROW, WIDTH - 2 * TEXT_LEFT, PainterSupport.ALIGN_LEFT);
        }
    }

    @Override
    public Optional<DmgCpuBlock> summaryAt(Point2D inContent) {
        return Arrays.stream(DmgCpuBlock.values()).filter(block -> rowBox(block).contains(inContent)).findFirst();
    }
}
