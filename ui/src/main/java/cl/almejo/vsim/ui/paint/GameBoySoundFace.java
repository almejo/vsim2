package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState.GameBoySoundState;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoyScope;
import cl.almejo.vsim.core.computer.gameboy.GameBoySound;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundFrame;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import java.util.Optional;

/**
 * What the «Sonido Game Boy» shows inside its body, in local pixels, upright (mockup 2026-12-23): the title; whether
 * the chip is on and the frame sequencer's step; the speaker button and the seven-step volume bar of what the computer
 * plays; and four rows, one per channel, with its note, volume and where it goes, and its scope. A silenced channel's
 * scope is dimmed and says so; a silenced part says «silenciada». Under the scopes, aligned with them, the
 * «Sonido continuo» switch and what it sounds at ({@link SteadySoundShown}). The speaker, the bar and the switch are
 * the controls a click works ({@link #controlAt}). A block of fixed size, centred in the frame (smaller when the part
 * is turned on its side).
 */
public final class GameBoySoundFace {

    /** A control of the face a click works. */
    public record Control(Kind kind, int step) {

        /** The speaker button: silences the part or lets it sound. */
        public static final Control SPEAKER = new Control(Kind.SPEAKER, 0);
        /** The «Sonido continuo» switch. */
        public static final Control CONTINUOUS = new Control(Kind.CONTINUOUS, 0);

        /** What a control is. */
        public enum Kind { SPEAKER, STEP, CONTINUOUS }

        /** A step, 1 to {@link #STEPS}, of the volume bar. */
        public static Control step(int step) {
            return new Control(Kind.STEP, step);
        }

        /** The listening volume (0–100 %) of a step. */
        public int percent() {
            return (int) Math.round(step * (double) GameBoySoundTypes.MAXIMUM_VOLUME / STEPS);
        }
    }

    /** The steps of the volume bar. */
    public static final int STEPS = 7;
    static final double BODY_WIDTH = GameBoySoundTypes.WIDTH * PainterSupport.UNIT;
    static final double BODY_HEIGHT = GameBoySoundTypes.HEIGHT * PainterSupport.UNIT;
    /** The block the content is drawn in. */
    static final double CONTENT_WIDTH = 300;
    static final double CONTENT_HEIGHT = 232;
    /** The scopes show this many of the 512 samples (about 8.7 ms, a few periods of a note), from a rising crossing. */
    public static final int SHOWN_SAMPLES = 384;
    private static final double TITLE_ROW = 8;
    private static final float TITLE_SIZE = 11f;
    static final double STATUS_ROW = 28;
    // the speaker, the bar and the number span the scopes' column, from its left edge to its right one
    private static final double SPEAKER_LEFT = 176;
    private static final double SPEAKER_TOP = 19;
    private static final double SPEAKER_SIZE = 18;
    private static final double BAR_LEFT = 200;
    private static final double BAR_STEP = 11;
    private static final double BAR_WIDTH = 8;
    private static final double BAR_BOTTOM = 37;
    private static final double BAR_SHORTEST = 4;
    private static final double BAR_TALLEST = 16;
    private static final double VOLUME_NUMBER_RIGHT = 300;
    private static final double CONTROLS_GAP = 6;
    /** «silenciada» ends just before the speaker; the status text gives it this much room then. */
    private static final double SILENCED_RIGHT = SPEAKER_LEFT - CONTROLS_GAP;
    private static final double SILENCED_ROOM = 52;
    static final double FIRST_CHANNEL_TOP = 44;
    private static final double CHANNEL_STEP = 40;
    /** The bottom of the whole-part row, below the four channels'. */
    static final double CONTENT_BOTTOM = FIRST_CHANNEL_TOP + 5 * CHANNEL_STEP - 4;
    private static final double CHANNEL_HEIGHT = 36;
    private static final double SWITCH_TOP = FIRST_CHANNEL_TOP + 4 * CHANNEL_STEP + 2;
    private static final double SWITCH_HEIGHT = 26;
    private static final double TOGGLE_WIDTH = 20;
    private static final double TOGGLE_HEIGHT = 11;
    private static final double TOGGLE_MARGIN = 5;
    private static final double SWITCH_TEXT_LEFT = TOGGLE_MARGIN * 2 + TOGGLE_WIDTH;
    private static final double SWITCH_FIRST_ROW = 10;
    private static final double SWITCH_SECOND_ROW = 21;
    private static final double NAME_ROW = 8;
    private static final double LINE_ROW = 24;
    private static final double TEXT_WIDTH = 168;
    private static final double SCOPE_LEFT = 176;
    private static final double SCOPE_WIDTH = CONTENT_WIDTH - SCOPE_LEFT;
    private static final double SCOPE_MARGIN = 3;
    private static final double ROW_LEFT = 2;
    private static final float HALF_LEVEL = 7.5f;
    private static final int DIM_ALPHA = 90;
    private static final int SCOPE_FILL_ALPHA = 20;
    private static final BasicStroke THIN = new BasicStroke(1f);
    private static final BasicStroke TRACE = new BasicStroke(1.4f);
    private static final GameBoySoundState SAMPLE = new GameBoySoundState(new GameBoySound().state(), false, false,
            false, false);

    private GameBoySoundFace() {
    }

    /** What the palette and a part nobody simulates show: the chip as it is after a reset. */
    static GameBoySoundState sample() {
        return SAMPLE;
    }

    /** The area a face is painted in. */
    record Frame(double width, double height) {
    }

    /** How the content block sits in {@code frame}: centred, and smaller if the frame is too small for it. */
    private static AffineTransform contentIn(Frame frame) {
        double scale = Math.min(1, Math.min(frame.width() / CONTENT_WIDTH, frame.height() / CONTENT_HEIGHT));
        AffineTransform placement = AffineTransform.getTranslateInstance(
                (frame.width() - CONTENT_WIDTH * scale) / 2, (frame.height() - CONTENT_HEIGHT * scale) / 2);
        placement.scale(scale, scale);
        return placement;
    }

    /** Paints the face in {@code frame} for {@code shown}; {@code graphics} is upright, origin at its corner. */
    static void paint(Graphics2D graphics, String title, Frame frame, GameBoySoundState shown, Listening listening,
                      ColorScheme scheme) {
        Graphics2D block = (Graphics2D) graphics.create();
        try {
            block.transform(contentIn(frame));
            float titleSize = GameBoyCorePanels.fitted(block, title, TITLE_SIZE, false, CONTENT_WIDTH);
            GameBoyCorePanels.text(block, title, CONTENT_WIDTH / 2, TITLE_ROW, titleSize, scheme.text(),
                    PainterSupport.ALIGN_CENTER, false);
            status(block, shown, listening, scheme);
            channels(block, shown.sound(), listening, scheme);
            continuousRow(block, listening, scheme);
        } finally {
            block.dispose();
        }
    }

    private static void channels(Graphics2D graphics, GameBoySound.State sound, Listening listening,
                                 ColorScheme scheme) {
        for (int channel = 0; channel < GameBoySoundFrame.CHANNELS; channel++) {
            channelRow(graphics, sound, channel, listening, scheme);
        }
    }

    /**
     * What Propiedades draws: the four channels' rows and, under them, the whole part's (left and right); without the
     * title or the controls. It takes {@link #CONTENT_WIDTH} across and {@link #FIRST_CHANNEL_TOP} …
     * {@link #CONTENT_BOTTOM} down.
     */
    static void paintContent(Graphics2D graphics, GameBoySoundState shown, Listening listening, ColorScheme scheme) {
        channels(graphics, shown.sound(), listening, scheme);
        wholePart(graphics, shown.sound(), listening, scheme);
    }

    /** The row of the whole part: the mix of what goes to the left (in the «1» colour) and to the right. */
    private static void wholePart(Graphics2D graphics, GameBoySound.State sound, Listening listening,
                                  ColorScheme scheme) {
        double top = FIRST_CHANNEL_TOP + GameBoySoundFrame.CHANNELS * CHANNEL_STEP;
        String name = Messages.text("gameBoySound.face.wholePart");
        GameBoyCorePanels.text(graphics, name, ROW_LEFT, top + NAME_ROW, GameBoyCorePanels.SMALL_SIZE,
                scheme.text(), PainterSupport.ALIGN_LEFT, false);
        GameBoyCorePanels.text(graphics, Messages.text("gameBoySound.face.leftRight"), ROW_LEFT, top + LINE_ROW,
                GameBoyCorePanels.SMALL_SIZE, GameBoyCorePanels.dim(scheme), PainterSupport.ALIGN_LEFT, false);
        Rectangle2D box = new Rectangle2D.Double(SCOPE_LEFT, top, SCOPE_WIDTH, CHANNEL_HEIGHT);
        frame(graphics, box, scheme);
        if (listening.muted()) {
            silencedMark(graphics, box, scheme);
        }
        Color trace = listening.muted() ? PainterSupport.withAlpha(scheme.text(), DIM_ALPHA) : scheme.wireOne();
        graphics.setColor(trace);
        graphics.setStroke(TRACE);
        graphics.draw(path(box, GameBoyScope.mixed(sound, true)));
        graphics.setColor(listening.muted() ? trace : scheme.memoryRead());
        graphics.draw(path(box, GameBoyScope.mixed(sound, false)));
    }

    private static Path2D path(Rectangle2D box, float[] samples) {
        double innerWidth = box.getWidth() - 2 * SCOPE_MARGIN;
        double innerHeight = box.getHeight() - 2 * SCOPE_MARGIN;
        Path2D trace = new Path2D.Double();
        int start = GameBoyScope.triggerStart(samples, SHOWN_SAMPLES);
        for (int index = 0; index < SHOWN_SAMPLES; index++) {
            double x = box.getX() + SCOPE_MARGIN + innerWidth * index / (SHOWN_SAMPLES - 1);
            double y = box.getCenterY() - innerHeight / 2 * samples[start + index];
            if (index == 0) {
                trace.moveTo(x, y);
            } else {
                trace.lineTo(x, y);
            }
        }
        return trace;
    }

    private static void frame(Graphics2D graphics, Rectangle2D box, ColorScheme scheme) {
        graphics.setColor(PainterSupport.withAlpha(scheme.text(), SCOPE_FILL_ALPHA));
        graphics.fill(box);
        graphics.setColor(PainterSupport.withAlpha(scheme.text(), DIM_ALPHA));
        graphics.setStroke(THIN);
        graphics.draw(box);
    }

    private static void silencedMark(Graphics2D graphics, Rectangle2D box, ColorScheme scheme) {
        GameBoyCorePanels.text(graphics, Messages.text("gameBoySound.face.silenced"), box.getCenterX(),
                box.getCenterY(), GameBoyCorePanels.SMALL_SIZE, GameBoyCorePanels.dim(scheme),
                PainterSupport.ALIGN_CENTER, false);
    }

    private static void status(Graphics2D graphics, GameBoySoundState shown, Listening listening,
                               ColorScheme scheme) {
        List<String> notes = GameBoySoundTexts.notes(shown);
        double room = (listening.muted() ? SILENCED_RIGHT - SILENCED_ROOM : SILENCED_RIGHT) - ROW_LEFT;
        if (notes.isEmpty()) {
            String text = GameBoySoundTexts.power(shown.sound()) + " · " + GameBoySoundTexts.step(shown.sound());
            GameBoyCorePanels.text(graphics, text, ROW_LEFT, STATUS_ROW, GameBoyCorePanels.fitted(graphics, text,
                    GameBoyCorePanels.SMALL_SIZE, false, room), shown.sound().power()
                    ? scheme.text() : GameBoyCorePanels.dim(scheme), PainterSupport.ALIGN_LEFT, false);
        } else {
            String text = String.join(" · ", notes);
            GameBoyCorePanels.text(graphics, text, ROW_LEFT, STATUS_ROW, GameBoyCorePanels.fitted(graphics, text,
                    GameBoyCorePanels.LETTER_SIZE, false, room), GameBoyCorePanels.stopped(scheme),
                    PainterSupport.ALIGN_LEFT, false);
        }
        listeningControls(graphics, listening, scheme);
    }

    private static void listeningControls(Graphics2D graphics, Listening listening, ColorScheme scheme) {
        Color color = listening.muted() ? GameBoyCorePanels.dim(scheme) : scheme.text();
        graphics.setColor(color);
        graphics.setStroke(THIN);
        Rectangle2D speaker = speakerBox();
        double middle = speaker.getCenterY();
        Path2D horn = new Path2D.Double();
        horn.moveTo(speaker.getX(), middle - 3);
        horn.lineTo(speaker.getX() + 4, middle - 3);
        horn.lineTo(speaker.getX() + 9, speaker.getY() + 2);
        horn.lineTo(speaker.getX() + 9, speaker.getMaxY() - 2);
        horn.lineTo(speaker.getX() + 4, middle + 3);
        horn.lineTo(speaker.getX(), middle + 3);
        horn.closePath();
        graphics.fill(horn);
        if (listening.muted()) {
            graphics.setColor(GameBoyCorePanels.readable(GameBoyCorePanels.stopped(scheme), scheme));
            graphics.draw(new Line2D.Double(speaker.getX() + 11, middle - 4, speaker.getMaxX() - 1, middle + 4));
            graphics.draw(new Line2D.Double(speaker.getX() + 11, middle + 4, speaker.getMaxX() - 1, middle - 4));
        } else {
            graphics.draw(new Line2D.Double(speaker.getX() + 12, middle - 3, speaker.getX() + 12, middle + 3));
            graphics.draw(new Line2D.Double(speaker.getX() + 15, middle - 6, speaker.getX() + 15, middle + 6));
        }
        int lit = (int) Math.round(listening.volume() * (double) STEPS / GameBoySoundTypes.MAXIMUM_VOLUME);
        for (int step = 1; step <= STEPS; step++) {
            Rectangle2D bar = stepBox(step);
            boolean on = step <= lit && !listening.muted();
            graphics.setColor(on ? scheme.wireOne() : PainterSupport.withAlpha(scheme.text(), DIM_ALPHA));
            if (on) {
                graphics.fill(bar);
            } else {
                graphics.draw(bar);
            }
        }
        GameBoyCorePanels.text(graphics, String.valueOf(listening.volume()), VOLUME_NUMBER_RIGHT, STATUS_ROW,
                GameBoyCorePanels.SMALL_SIZE, color, PainterSupport.ALIGN_RIGHT, true);
        if (listening.muted()) {
            GameBoyCorePanels.text(graphics, Messages.text("gameBoySound.face.partSilenced"), SILENCED_RIGHT,
                    STATUS_ROW, GameBoyCorePanels.SMALL_SIZE, GameBoyCorePanels.readable(
                    GameBoyCorePanels.stopped(scheme), scheme), PainterSupport.ALIGN_RIGHT, false);
        }
    }

    /** The «Sonido continuo» row: the switch and, when on, the share it sounds at (and where it came down from). */
    private static void continuousRow(Graphics2D graphics, Listening listening, ColorScheme scheme) {
        Rectangle2D box = switchBox();
        boolean on = listening.continuous();
        Color accent = scheme.wireOne();
        graphics.setStroke(THIN);
        graphics.setColor(on ? PainterSupport.withAlpha(accent, SCOPE_FILL_ALPHA) : scheme.background());
        graphics.fill(box);
        graphics.setColor(on ? accent : PainterSupport.withAlpha(scheme.text(), DIM_ALPHA));
        graphics.draw(box);
        RoundRectangle2D toggle = new RoundRectangle2D.Double(box.getX() + TOGGLE_MARGIN,
                box.getY() + SWITCH_FIRST_ROW - TOGGLE_HEIGHT / 2, TOGGLE_WIDTH, TOGGLE_HEIGHT, TOGGLE_HEIGHT,
                TOGGLE_HEIGHT);
        if (on) {
            graphics.fill(toggle);
        } else {
            graphics.draw(toggle);
        }
        double knobX = on ? toggle.getMaxX() - TOGGLE_HEIGHT + 2 : toggle.getX() + 2;
        graphics.setColor(on ? scheme.background() : PainterSupport.withAlpha(scheme.text(), DIM_ALPHA));
        graphics.fill(new Ellipse2D.Double(knobX, toggle.getY() + 2, TOGGLE_HEIGHT - 4,
                TOGGLE_HEIGHT - 4));
        String first = GameBoySoundTexts.continuous(on);
        double room = box.getWidth() - SWITCH_TEXT_LEFT - TOGGLE_MARGIN;
        GameBoyCorePanels.text(graphics, first, box.getX() + SWITCH_TEXT_LEFT, box.getY() + SWITCH_FIRST_ROW,
                GameBoyCorePanels.fitted(graphics, first, GameBoyCorePanels.SMALL_SIZE, false, room),
                on ? scheme.text() : GameBoyCorePanels.dim(scheme), PainterSupport.ALIGN_LEFT, false);
        Optional<String> second = on ? GameBoySoundTexts.continuousDrop() : Optional.empty();
        Color dropColor = GameBoyCorePanels.readable(scheme.warning(), scheme);
        second.ifPresent(text -> GameBoyCorePanels.text(graphics, text, box.getX() + SWITCH_TEXT_LEFT,
                box.getY() + SWITCH_SECOND_ROW, GameBoyCorePanels.fitted(graphics, text,
                        GameBoyCorePanels.SMALL_SIZE, false, room), dropColor, PainterSupport.ALIGN_LEFT, false));
    }

    private static Rectangle2D switchBox() {
        return new Rectangle2D.Double(SCOPE_LEFT, SWITCH_TOP, SCOPE_WIDTH, SWITCH_HEIGHT);
    }

    private static Rectangle2D speakerBox() {
        return new Rectangle2D.Double(SPEAKER_LEFT, SPEAKER_TOP, SPEAKER_SIZE, SPEAKER_SIZE);
    }

    private static Rectangle2D stepBox(int step) {
        double height = BAR_SHORTEST + (BAR_TALLEST - BAR_SHORTEST) * (step - 1) / (STEPS - 1);
        return new Rectangle2D.Double(BAR_LEFT + (step - 1) * BAR_STEP, BAR_BOTTOM - height, BAR_WIDTH, height);
    }

    private static void channelRow(Graphics2D graphics, GameBoySound.State sound, int channel, Listening listening,
                                   ColorScheme scheme) {
        double top = FIRST_CHANNEL_TOP + channel * CHANNEL_STEP;
        boolean silenced = listening.muted() || listening.isChannelMuted(channel);
        boolean sounding = sound.power() && sound.isOn(channel);
        Color text = sounding ? scheme.text() : GameBoyCorePanels.dim(scheme);
        String name = GameBoySoundTexts.channelName(channel);
        GameBoyCorePanels.text(graphics, name, ROW_LEFT, top + NAME_ROW, GameBoyCorePanels.fitted(graphics, name,
                GameBoyCorePanels.SMALL_SIZE, false, TEXT_WIDTH), text, PainterSupport.ALIGN_LEFT, false);
        String line = GameBoySoundTexts.channelLine(sound, channel);
        GameBoyCorePanels.text(graphics, line, ROW_LEFT, top + LINE_ROW, GameBoyCorePanels.fitted(graphics, line,
                GameBoyCorePanels.SMALL_SIZE, true, TEXT_WIDTH), text, PainterSupport.ALIGN_LEFT, true);
        scope(graphics, new Rectangle2D.Double(SCOPE_LEFT, top, SCOPE_WIDTH, CHANNEL_HEIGHT), sound, channel,
                silenced, sounding, scheme);
    }

    private static void scope(Graphics2D graphics, Rectangle2D box, GameBoySound.State sound, int channel,
                              boolean silenced, boolean sounding, ColorScheme scheme) {
        frame(graphics, box, scheme);
        if (silenced) {
            silencedMark(graphics, box, scheme);
        }
        byte[] samples = sound.scopeOf(channel);
        float[] levels = new float[samples.length];
        for (int index = 0; index < levels.length; index++) {
            levels[index] = samples[index] / HALF_LEVEL - 1;
        }
        graphics.setColor(silenced || !sounding ? PainterSupport.withAlpha(scheme.text(), DIM_ALPHA)
                : scheme.wireOne());
        graphics.setStroke(TRACE);
        graphics.draw(path(box, levels));
    }

    /**
     * The control of a part of {@code type} turned as {@code orientation} that is under {@code bodyPixels} (the part's
     * own pixels, before its turn), or empty. The speaker and each step of the bar, with a little room around them.
     */
    public static Optional<Control> controlAt(ComponentType type, Orientation orientation, Point2D bodyPixels) {
        double width = type.size().width() * PainterSupport.UNIT;
        double height = type.size().height() * PainterSupport.UNIT;
        boolean sideways = orientation.rotation().quarterTurns() % 2 != 0;
        Frame frame = new Frame(sideways ? height : width, sideways ? width : height);
        AffineTransform faceToBody = PartTransform.uprightAbout(orientation, width / 2, height / 2);
        faceToBody.translate((width - frame.width()) / 2, (height - frame.height()) / 2);
        faceToBody.concatenate(contentIn(frame));
        Point2D inContent;
        try {
            inContent = faceToBody.inverseTransform(bodyPixels, null);
        } catch (NoninvertibleTransformException exception) {
            throw new IllegalStateException("a turn, a mirror and a scale are always invertible", exception);
        }
        if (speakerBox().contains(inContent)) {
            return Optional.of(Control.SPEAKER);
        }
        if (switchBox().contains(inContent)) {
            return Optional.of(Control.CONTINUOUS);
        }
        for (int step = 1; step <= STEPS; step++) {
            Rectangle2D bar = stepBox(step);
            double left = bar.getX() - (BAR_STEP - BAR_WIDTH) / 2;
            if (new Rectangle2D.Double(left, SPEAKER_TOP, BAR_STEP, SPEAKER_SIZE).contains(inContent)) {
                return Optional.of(Control.step(step));
            }
        }
        return Optional.empty();
    }
}
