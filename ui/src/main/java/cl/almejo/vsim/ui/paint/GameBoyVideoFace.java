package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoyVideoPartState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyDma;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideo;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoEvent;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoOutput;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

/**
 * What the «Video Game Boy» shows inside its body (mockup 2026-12-21), in local pixels of a box {@link #WIDTH} ×
 * {@link #HEIGHT}, upright: «pantalla encendida / apagada», LY in large digits, the mode by its name, a bar of the 154
 * lines with LY marked and the lines between frames shaded, the last access and, dim, what follows, the DMA's
 * progress or «DMA libre», and two lamps for the frame and line requests. Colours come from the scheme each time.
 * The inspector paints the same face, scaled.
 */
public final class GameBoyVideoFace {

    /** The face's box, centred in the body by the painter. */
    public static final double WIDTH = 180;
    public static final double HEIGHT = 186;

    private static final double SCREEN_ROW = 8;
    private static final double LINE_ROW = 30;
    private static final double MODE_ROW = 51;
    private static final double BAR_TOP = 62;
    private static final double BAR_HEIGHT = 9;
    private static final double MARK_WIDTH = 3;
    private static final double MARK_OVERHANG = 4;
    private static final double LAST_ROW = 90;
    private static final double NEXT_ROW = 104;
    private static final double DMA_ROW = 126;
    private static final double DMA_BAR_TOP = 134;
    private static final double LAMPS_ROW = 168;
    private static final double LAMP_STEP = 86;
    private static final double LAMP_LABEL_GAP = 12;
    private static final double LAMP_LEFT = 8;
    private static final float STATUS_SIZE = 8f;
    private static final float LINE_SIZE = 20f;
    private static final float MODE_SIZE = 9.5f;
    private static final float LAST_SIZE = 9.5f;
    private static final float NEXT_SIZE = 8f;
    private static final int VISIBLE_ALPHA = 40;
    private static final int BLANK_ALPHA = 110;

    private GameBoyVideoFace() {
    }

    /** What a colour of the face means; each has a line in the inspector's legend. */
    public enum Meaning {
        LINE_MARK, READ, WRITE, BLOCKED, REQUEST
    }

    /** The colour the face uses for {@code meaning} in {@code scheme}. */
    public static Color color(Meaning meaning, ColorScheme scheme) {
        return switch (meaning) {
            case LINE_MARK -> GameBoyCorePanels.lit(scheme);
            case READ -> GameBoyCorePanels.read(scheme);
            case WRITE -> GameBoyCorePanels.write(scheme);
            case BLOCKED -> GameBoyCorePanels.stopped(scheme);
            case REQUEST -> scheme.wireOne();
        };
    }

    /** Paints the face for {@code shown} with its top left corner at the graphics' origin. */
    public static void paint(Graphics2D graphics, GameBoyVideoPartState shown, ColorScheme scheme) {
        GameBoyVideoState state = shown.video();
        Color dim = GameBoyCorePanels.dim(scheme);
        GameBoyCorePanels.text(graphics, GameBoyVideoTexts.screen(state), 0, SCREEN_ROW, STATUS_SIZE, dim,
                PainterSupport.ALIGN_LEFT, false);
        GameBoyCorePanels.text(graphics, GameBoyVideoTexts.line(state), 0, LINE_ROW, LINE_SIZE, scheme.text(),
                PainterSupport.ALIGN_LEFT, true);
        GameBoyCorePanels.text(graphics, GameBoyVideoTexts.mode(state), 0, MODE_ROW, MODE_SIZE, scheme.text(),
                PainterSupport.ALIGN_LEFT, false);
        lines(graphics, state, scheme);
        GameBoyCorePanels.text(graphics, GameBoyVideoTexts.last(shown.last()), 0, LAST_ROW,
                GameBoyCorePanels.fitted(graphics, GameBoyVideoTexts.last(shown.last()), LAST_SIZE, true, WIDTH),
                lastColor(shown.last(), scheme), PainterSupport.ALIGN_LEFT, true);
        GameBoyVideoTexts.next(state).ifPresent(next -> GameBoyCorePanels.text(graphics, next, 0, NEXT_ROW,
                NEXT_SIZE, dim, PainterSupport.ALIGN_LEFT, true));
        dma(graphics, state, scheme);
        lamp(graphics, 0, (shown.interrupts() & GameBoyVideoOutput.FRAME_INTERRUPT) != 0,
                Messages.text("gameBoyVideo.face.frameRequest"), scheme);
        lamp(graphics, LAMP_STEP, (shown.interrupts() & GameBoyVideoOutput.LINE_INTERRUPT) != 0,
                Messages.text("gameBoyVideo.face.lineRequest"), scheme);
    }

    /** The bar of the 154 lines: the visible ones light, the ten between frames shaded, LY marked when on. */
    private static void lines(Graphics2D graphics, GameBoyVideoState state, ColorScheme scheme) {
        double visible = WIDTH * GameBoyVideo.VISIBLE_LINES / GameBoyVideo.LINES;
        graphics.setColor(PainterSupport.withAlpha(scheme.text(), VISIBLE_ALPHA));
        graphics.fill(new Rectangle2D.Double(0, BAR_TOP, visible, BAR_HEIGHT));
        graphics.setColor(PainterSupport.withAlpha(scheme.text(), BLANK_ALPHA));
        graphics.fill(new Rectangle2D.Double(visible, BAR_TOP, WIDTH - visible, BAR_HEIGHT));
        if (state.screenOn()) {
            double markX = WIDTH * state.line() / GameBoyVideo.LINES;
            graphics.setColor(color(Meaning.LINE_MARK, scheme));
            graphics.fill(new Rectangle2D.Double(markX - 1, BAR_TOP - MARK_OVERHANG, MARK_WIDTH,
                    BAR_HEIGHT + 2 * MARK_OVERHANG));
        }
    }

    /** «DMA n/160» with its bar, or «DMA libre» dim. */
    private static void dma(Graphics2D graphics, GameBoyVideoState state, ColorScheme scheme) {
        boolean active = state.dma().isActive();
        GameBoyCorePanels.text(graphics, GameBoyVideoTexts.dma(state), 0, DMA_ROW, LAST_SIZE,
                active ? scheme.text() : GameBoyCorePanels.dim(scheme), PainterSupport.ALIGN_LEFT, active);
        if (!active) {
            return;
        }
        graphics.setColor(PainterSupport.withAlpha(scheme.text(), VISIBLE_ALPHA));
        graphics.fill(new Rectangle2D.Double(0, DMA_BAR_TOP, WIDTH, BAR_HEIGHT));
        graphics.setColor(color(Meaning.READ, scheme));
        double copied = WIDTH * state.dma().copied() / GameBoyDma.LENGTH;
        graphics.fill(new Rectangle2D.Double(0, DMA_BAR_TOP, copied, BAR_HEIGHT));
    }

    private static void lamp(Graphics2D graphics, double left, boolean lit, String label, ColorScheme scheme) {
        GameBoyCorePanels.lamp(graphics, left + LAMP_LEFT, LAMPS_ROW, lit, false, scheme);
        GameBoyCorePanels.text(graphics, label, left + LAMP_LEFT + LAMP_LABEL_GAP, LAMPS_ROW, STATUS_SIZE,
                GameBoyCorePanels.dim(scheme), PainterSupport.ALIGN_LEFT, false);
    }

    /** The colour of the last access: reads (and the DMA, which reads the bus) blue, writes orange, blocked red. */
    private static Color lastColor(GameBoyVideoEvent event, ColorScheme scheme) {
        Color color = switch (event.kind()) {
            case READ, DMA_COPY -> color(Meaning.READ, scheme);
            case WRITE -> color(Meaning.WRITE, scheme);
            case BLOCKED_READ, BLOCKED_WRITE -> color(Meaning.BLOCKED, scheme);
            case NONE, PIXELS, FRAME -> scheme.text();
        };
        return GameBoyCorePanels.readable(color, scheme);
    }
}
