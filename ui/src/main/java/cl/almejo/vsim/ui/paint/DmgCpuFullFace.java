package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;

import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Optional;

/**
 * The face «Completa» (mockup 2026-12-23): the four blocks at once, each under its name, the core and the sound in a
 * wide column and the system and the video, without their side panels, in a narrow one.
 */
final class DmgCpuFullFace implements DmgCpuForm {

    private static final double WIDE = 340;
    private static final double NARROW = 180;
    private static final double RIGHT_LEFT = 354;
    private static final double TOP = 64;
    private static final double BOTTOM_TOP = 306;
    /** Down to the bottom of the «Sonido continuo» switch, the lowest thing. */
    private static final double HEIGHT = 532;
    private static final double DOWN = 3;
    /** How far a block's name sits over it. */
    private static final double NAME_RISE = 9;
    private static final float NAME_SIZE = 9f;
    private static final double BUTTONS_TOP = 20;
    private static final double BUTTONS_WIDTH = 176;
    private static final double BUTTONS_HEIGHT = 20;
    /** The volume ends at the face's right edge. */
    private static final Point2D VOLUME_SHIFT = new Point2D.Double(234, 1);

    /** A block's top left corner and width. */
    private record Place(double x, double y, double width) {
    }

    private static Place place(DmgCpuBlock block) {
        return switch (block) {
            case CORE -> new Place(0, TOP, WIDE);
            case SYSTEM -> new Place(RIGHT_LEFT, TOP, NARROW);
            case SOUND -> new Place(0, BOTTOM_TOP, WIDE);
            case VIDEO -> new Place(RIGHT_LEFT, BOTTOM_TOP, NARROW);
        };
    }

    @Override
    public double width() {
        return RIGHT_LEFT + NARROW;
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
        return new Rectangle2D.Double(0, BUTTONS_TOP, BUTTONS_WIDTH, BUTTONS_HEIGHT);
    }

    @Override
    public Point2D volumeShift() {
        return VOLUME_SHIFT;
    }

    @Override
    public void paintBody(Graphics2D graphics, DmgCpuState shown, DmgCpuBlock open, Listening listening,
                          ColorScheme scheme) {
        for (DmgCpuBlock block : DmgCpuBlock.values()) {
            Place place = place(block);
            PartPanels.text(graphics, block.title(), place.x(), place.y() - NAME_RISE, NAME_SIZE, scheme.text(),
                    PainterSupport.ALIGN_LEFT, false);
            Graphics2D content = (Graphics2D) graphics.create();
            content.translate(place.x(), place.y());
            DmgCpuBlocks.paint(content, block, shown, listening, place.width(), scheme);
            content.dispose();
        }
    }

    @Override
    public Optional<GameBoySoundFace.Control> soundControlAt(Point2D inContent, DmgCpuBlock open) {
        Place sound = place(DmgCpuBlock.SOUND);
        return DmgCpuForm.super.soundControlAt(inContent, open)
                .or(() -> DmgCpuForm.switchAt(inContent, new Point2D.Double(sound.x(), sound.y()), sound.width()));
    }
}
