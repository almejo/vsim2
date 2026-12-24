package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Arrays;
import java.util.Optional;

/**
 * The face «Con pestañas» of the «DMG-CPU» (mockup 2026-12-23), upright, in a block of {@link #WIDTH} ×
 * {@link #HEIGHT} pixels centred in the body whatever its turn: the title, the CPU buttons beside the speaker and the
 * volume, a row per block with its one-line summary ({@link DmgCpuSummaries}) and, under them, the open block
 * ({@link DmgCpuBlocks}). The size never changes with the open row. «Completa» and «Compacta» can be made of the same
 * blocks and summaries.
 */
final class DmgCpuFace {

    static final double WIDTH = 340;
    static final double HEIGHT = 370;
    /** The block sits a little under the middle: the names of the top pins take the body's first line. */
    private static final double DOWN = 3;
    private static final double TITLE_ROW = 7;
    private static final float TITLE_SIZE = 11f;
    private static final double CONTROLS_TOP = 20;
    private static final double BUTTONS_WIDTH = 176;
    private static final double BUTTONS_HEIGHT = 20;
    /** The speaker, the bar and the number of the «Sonido» face, moved to the right of the buttons. */
    private static final double VOLUME_RIGHT_SHIFT = 40;
    private static final double VOLUME_DOWN_SHIFT = 1;
    private static final double FIRST_ROW_TOP = 48;
    private static final double ROW_STEP = 22;
    private static final double ROW_HEIGHT = 20;
    private static final double ROW_ARC = 4;
    private static final double MARK_LEFT = 8;
    private static final double MARK_SIZE = 5;
    private static final double NAME_LEFT = 20;
    private static final double SUMMARY_RIGHT = 332;
    private static final double SUMMARY_GAP = 8;
    private static final float NAME_SIZE = 9f;
    private static final float SUMMARY_SIZE = 8.5f;
    private static final double BLOCK_TOP = 144;
    private static final int OPEN_ALPHA = 56;
    private static final int ROW_ALPHA = 20;
    private static final int LINE_ALPHA = 80;
    private static final BasicStroke THIN = new BasicStroke(1f);

    /** The four blocks, in the order of the rows; {@link #value()} is what the open row parameter holds. */
    enum Block {
        CORE(DmgCpuTypes.BLOCK_CORE, "choice.open-block.core"),
        VIDEO(DmgCpuTypes.BLOCK_VIDEO, "choice.open-block.video"),
        SOUND(DmgCpuTypes.BLOCK_SOUND, "choice.open-block.sound"),
        SYSTEM(DmgCpuTypes.BLOCK_SYSTEM, "choice.open-block.system");

        private final String value;
        private final String titleKey;

        Block(String value, String titleKey) {
            this.value = value;
            this.titleKey = titleKey;
        }

        String value() {
            return value;
        }

        static Block of(Object parameterValue) {
            return Arrays.stream(values()).filter(block -> block.value.equals(parameterValue)).findFirst()
                    .orElse(CORE);
        }

        /** The row's name: «Núcleo», «Video», «Sonido» or «Sistema». */
        String title() {
            return Messages.text(titleKey);
        }
    }

    private DmgCpuFace() {
    }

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

    /** Where the content block starts on a face of {@code faceWidth} × {@code faceHeight} pixels. */
    static Point2D origin(double faceWidth, double faceHeight) {
        return new Point2D.Double((faceWidth - WIDTH) / 2, (faceHeight - HEIGHT) / 2 + DOWN);
    }

    /** The row of the CPU buttons, in the face's pixels. */
    static Rectangle2D buttonsRow(double faceWidth, double faceHeight) {
        Point2D origin = origin(faceWidth, faceHeight);
        return new Rectangle2D.Double(origin.getX(), origin.getY() + CONTROLS_TOP, BUTTONS_WIDTH, BUTTONS_HEIGHT);
    }

    private static Rectangle2D rowBox(Block block) {
        return new Rectangle2D.Double(0, FIRST_ROW_TOP + block.ordinal() * ROW_STEP, WIDTH, ROW_HEIGHT);
    }

    /** The row under {@code inContent}. */
    static Optional<Block> rowAt(Point2D inContent) {
        return Arrays.stream(Block.values()).filter(block -> rowBox(block).contains(inContent)).findFirst();
    }

    /** The speaker or a step of the volume, and with «Sonido» open its switch. */
    static Optional<GameBoySoundFace.Control> soundControlAt(Point2D inContent, Block open) {
        Point2D inVolume = new Point2D.Double(inContent.getX() - VOLUME_RIGHT_SHIFT,
                inContent.getY() - VOLUME_DOWN_SHIFT);
        Optional<GameBoySoundFace.Control> control = GameBoySoundFace.speakerOrStepAt(inVolume);
        if (control.isPresent() || open != Block.SOUND) {
            return control;
        }
        Point2D inBlock = new Point2D.Double(inContent.getX(), inContent.getY() - BLOCK_TOP);
        return GameBoySoundFace.blockSwitch(WIDTH).contains(inBlock)
                ? Optional.of(GameBoySoundFace.Control.CONTINUOUS) : Optional.empty();
    }

    /** Paints the face in {@code frame}; {@code graphics} is upright, origin at its corner. */
    static void paint(Graphics2D graphics, String title, PartPinNames.FaceBox frame, DmgCpuState shown, Block open,
                      Listening listening, ColorScheme scheme) {
        Graphics2D content = (Graphics2D) graphics.create();
        try {
            Point2D origin = origin(frame.width(), frame.height());
            content.translate(origin.getX(), origin.getY());
            PartPanels.text(content, title, WIDTH / 2, TITLE_ROW, TITLE_SIZE, scheme.text(),
                    PainterSupport.ALIGN_CENTER, false);
            volume(content, listening, scheme);
            for (Block block : Block.values()) {
                row(content, block, block == open, DmgCpuSummaries.of(block, shown, listening, scheme), scheme);
            }
            content.translate(0, BLOCK_TOP);
            DmgCpuBlocks.paint(content, open, shown, listening, WIDTH, scheme);
        } finally {
            content.dispose();
        }
    }

    private static void volume(Graphics2D graphics, Listening listening, ColorScheme scheme) {
        Graphics2D controls = (Graphics2D) graphics.create();
        controls.translate(VOLUME_RIGHT_SHIFT, VOLUME_DOWN_SHIFT);
        GameBoySoundFace.listeningControls(controls, listening, scheme);
        controls.dispose();
    }

    private static void row(Graphics2D graphics, Block block, boolean open, DmgCpuSummaries.Summary summary,
                            ColorScheme scheme) {
        Rectangle2D box = rowBox(block);
        RoundRectangle2D shape = new RoundRectangle2D.Double(box.getX(), box.getY(), box.getWidth(), box.getHeight(),
                ROW_ARC, ROW_ARC);
        graphics.setColor(open ? PainterSupport.withAlpha(scheme.selection(), OPEN_ALPHA)
                : PainterSupport.withAlpha(scheme.text(), ROW_ALPHA));
        graphics.fill(shape);
        graphics.setColor(open ? scheme.selection() : PainterSupport.withAlpha(scheme.text(), LINE_ALPHA));
        graphics.setStroke(THIN);
        graphics.draw(shape);
        mark(graphics, box.getCenterY(), open, scheme);
        PartPanels.text(graphics, block.title(), NAME_LEFT, box.getCenterY(), NAME_SIZE, scheme.text(),
                PainterSupport.ALIGN_LEFT, false);
        double room = SUMMARY_RIGHT - NAME_LEFT - SUMMARY_GAP
                - PartPanels.width(graphics, block.title(), NAME_SIZE, false);
        PartPanels.text(graphics, summary.text(), SUMMARY_RIGHT, box.getCenterY(),
                PartPanels.fitted(graphics, summary.text(), SUMMARY_SIZE, true, room), summary.color(),
                PainterSupport.ALIGN_RIGHT, true);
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
