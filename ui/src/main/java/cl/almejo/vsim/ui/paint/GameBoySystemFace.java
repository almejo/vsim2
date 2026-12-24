package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.core.component.standard.GameBoySystemTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem.Access;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem.Kind;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * What the «Sistema Game Boy» shows inside its body, in local pixels, upright (mockup 2026-12-21): the title; the
 * «Temporizador» panel (DIV, TIMA, TMA and TAC's rate); the five interrupt flags with their names, a lit lamp for each
 * raised one and «← IACK» beside the flag the core took last; the last access to the system's registers in the bus
 * lines' words and the buttons held. A block of fixed size, centred in the frame: the part's turn only changes where
 * the pins' names go around it.
 */
final class GameBoySystemFace {

    /** The body's size in local pixels. */
    static final double BODY_WIDTH = GameBoySystemTypes.WIDTH * PainterSupport.UNIT;
    static final double BODY_HEIGHT = GameBoySystemTypes.HEIGHT * PainterSupport.UNIT;
    /** The block the content is drawn in, centred in the frame. */
    static final double CONTENT_WIDTH = 180;
    static final double CONTENT_HEIGHT = 232;
    private static final double TITLE_ROW = 8;
    private static final float TITLE_SIZE = 11f;
    static final double TIMER_TOP = 22;
    static final double TIMER_HEIGHT = 58;
    static final double FIRST_TIMER_ROW = 30;
    static final double TIMER_ROW_STEP = 16;
    private static final double LEFT_LABEL = 10;
    private static final double LEFT_VALUE = 46;
    private static final double RIGHT_LABEL = 96;
    private static final double RIGHT_VALUE = 134;
    private static final double FLAGS_TOP = 86;
    private static final double FLAGS_HEIGHT = 102;
    private static final double FIRST_FLAG_ROW = 30;
    private static final double FLAG_STEP = 16;
    private static final double LAMP_COLUMN = 16;
    private static final double LAMP_RADIUS = 5;
    private static final double LAMP_GLOW_RADIUS = 8;
    private static final int LAMP_GLOW_ALPHA = 70;
    private static final double FLAG_NAME_COLUMN = 28;
    private static final double ACKNOWLEDGE_COLUMN = 112;
    /** Where a part that holds the interrupt enables shows them, between the names and «← IACK». */
    private static final double ENABLED_COLUMN = 88;
    private static final double ACCESS_ROW = 204;
    private static final double BUTTONS_ROW = 224;
    /** The bottom of the lowest line, the buttons'. */
    static final double CONTENT_BOTTOM = BUTTONS_ROW + PartPanels.SMALL_SIZE / 2;
    private static final double NOTES_ROW = 200;
    private static final double NOTES_STEP = 10;
    private static final double ROW_LEFT = 2;
    private static final BasicStroke LAMP_RIM = new BasicStroke(1.2f);
    private static final GameBoySystemState SAMPLE = new GameBoySystemState(newSystem().state(), 0, false, false,
            false);

    private GameBoySystemFace() {
    }

    private static GameBoySystem newSystem() {
        GameBoySystem system = new GameBoySystem();
        system.reset(false);
        return system;
    }

    /** What the palette and a part nobody simulates show: the system as it is after a reset. */
    static GameBoySystemState sample() {
        return SAMPLE;
    }

    /** The area a face is painted in. */
    record Frame(double width, double height) {
    }

    /** Paints the face in {@code frame} for {@code shown}; {@code graphics} is upright, origin at its corner. */
    static void paint(Graphics2D graphics, String title, Frame frame, GameBoySystemState shown, ColorScheme scheme) {
        Graphics2D block = (Graphics2D) graphics.create();
        try {
            block.translate((frame.width() - CONTENT_WIDTH) / 2, (frame.height() - CONTENT_HEIGHT) / 2);
            float titleSize = PartPanels.fitted(block, title, TITLE_SIZE, false, CONTENT_WIDTH);
            PartPanels.text(block, title, CONTENT_WIDTH / 2, TITLE_ROW, titleSize, scheme.text(),
                    PainterSupport.ALIGN_CENTER, false);
            paintContent(block, shown, scheme);
        } finally {
            block.dispose();
        }
    }

    /**
     * Paints what the system holds, without the title: what Propiedades shows. It takes {@link #CONTENT_WIDTH} across
     * and {@link #TIMER_TOP} … {@link #CONTENT_BOTTOM} down.
     */
    static void paintContent(Graphics2D graphics, GameBoySystemState shown, ColorScheme scheme) {
        paintAboveButtons(graphics, shown, scheme);
        buttonsLine(graphics, GameBoySystemTexts.buttons(shown.buttons()), BUTTONS_ROW, scheme);
    }

    /**
     * {@link #paintContent} for a part that holds the system beside other things: a line of held buttons too long to
     * be shrunk into {@link #CONTENT_WIDTH} is cut in several instead of running out of it.
     */
    static void paintContentInBlock(Graphics2D graphics, GameBoySystemState shown, ColorScheme scheme) {
        paintAboveButtons(graphics, shown, scheme);
        String buttons = GameBoySystemTexts.buttons(shown.buttons());
        double room = CONTENT_WIDTH - ROW_LEFT;
        List<String> lines = PartPanels.width(graphics, buttons, PartPanels.SMALLEST_SIZE, false) <= room
                ? List.of(buttons) : PartPanels.wrapped(graphics, buttons, PartPanels.SMALL_SIZE, false, room);
        for (int index = 0; index < lines.size(); index++) {
            buttonsLine(graphics, lines.get(index), BUTTONS_ROW + index * NOTES_STEP, scheme);
        }
    }

    private static void paintAboveButtons(Graphics2D graphics, GameBoySystemState shown, ColorScheme scheme) {
        timer(graphics, shown.registers(), scheme);
        flags(graphics, shown.registers(), scheme);
        lastAccessOrNotes(graphics, shown, scheme);
    }

    private static void buttonsLine(Graphics2D graphics, String text, double row, ColorScheme scheme) {
        PartPanels.text(graphics, text, ROW_LEFT, row,
                PartPanels.fitted(graphics, text, PartPanels.SMALL_SIZE, false,
                        CONTENT_WIDTH - ROW_LEFT), PartPanels.dim(scheme), PainterSupport.ALIGN_LEFT, false);
    }

    private static void timer(Graphics2D graphics, GameBoySystem.State registers, ColorScheme scheme) {
        PartPanels.panel(graphics, new Rectangle2D.Double(0, TIMER_TOP, CONTENT_WIDTH, TIMER_HEIGHT),
                Messages.text("gameBoySystem.face.timer"), scheme);
        double first = TIMER_TOP + FIRST_TIMER_ROW;
        double second = first + TIMER_ROW_STEP;
        labelled(graphics, "DIV", registers.div(), LEFT_LABEL, LEFT_VALUE, first, scheme);
        labelled(graphics, "TIMA", registers.tima(), RIGHT_LABEL, RIGHT_VALUE, first, scheme);
        labelled(graphics, "TMA", registers.tma(), LEFT_LABEL, LEFT_VALUE, second, scheme);
        PartPanels.text(graphics, GameBoySystemTexts.rate(registers.tac()), RIGHT_LABEL, second,
                PartPanels.SMALL_SIZE, scheme.text(), PainterSupport.ALIGN_LEFT, false);
    }

    private static void labelled(Graphics2D graphics, String label, int value, double labelX, double valueX,
                                 double row, ColorScheme scheme) {
        PartPanels.text(graphics, label, labelX, row, PartPanels.SMALL_SIZE,
                PartPanels.dim(scheme), PainterSupport.ALIGN_LEFT, false);
        PartPanels.text(graphics, GameBoySystemTexts.byteText(value), valueX, row,
                PartPanels.VALUE_SIZE, scheme.text(), PainterSupport.ALIGN_LEFT, true);
    }

    /**
     * A second column of lamps in the flags' panel with its «IE» heading, one per bit of {@code enabled}, over what
     * {@link #paintContent} drew.
     */
    static void paintEnabledColumn(Graphics2D graphics, int enabled, ColorScheme scheme) {
        PartPanels.text(graphics, Messages.text("dmgCpu.face.enabled"), ENABLED_COLUMN,
                FLAGS_TOP + PartPanels.TITLE_STRIP / 2, PartPanels.PANEL_TITLE_SIZE, PartPanels.dim(scheme),
                PainterSupport.ALIGN_CENTER, false);
        for (int bit = 0; bit < GameBoySystem.FLAG_COUNT; bit++) {
            lamp(graphics, ENABLED_COLUMN, FLAGS_TOP + FIRST_FLAG_ROW + bit * FLAG_STEP, (enabled >> bit & 1) != 0,
                    scheme);
        }
    }

    private static void flags(Graphics2D graphics, GameBoySystem.State registers, ColorScheme scheme) {
        PartPanels.panel(graphics, new Rectangle2D.Double(0, FLAGS_TOP, CONTENT_WIDTH, FLAGS_HEIGHT),
                Messages.text("gameBoySystem.face.flags"), scheme);
        for (int bit = 0; bit < GameBoySystem.FLAG_COUNT; bit++) {
            double row = FLAGS_TOP + FIRST_FLAG_ROW + bit * FLAG_STEP;
            boolean raised = (registers.flags() >> bit & 1) != 0;
            lamp(graphics, LAMP_COLUMN, row, raised, scheme);
            PartPanels.text(graphics, bit + " " + GameBoySystemTexts.flagName(bit), FLAG_NAME_COLUMN, row,
                    PartPanels.SMALL_SIZE, raised ? scheme.text() : PartPanels.dim(scheme),
                    PainterSupport.ALIGN_LEFT, false);
            if (registers.lastAcknowledged() == bit) {
                PartPanels.text(graphics, Messages.text("gameBoySystem.acknowledged"), ACKNOWLEDGE_COLUMN,
                        row, PartPanels.SMALL_SIZE, PartPanels.readable(
                        PartPanels.lit(scheme), scheme), PainterSupport.ALIGN_LEFT, false);
            }
        }
    }

    /** A flag's lamp: a glowing disc in the scheme's «1» colour when raised, a dark one when not. */
    static void lamp(Graphics2D graphics, double centerX, double centerY, boolean raised,
                             ColorScheme scheme) {
        if (raised) {
            graphics.setColor(PainterSupport.withAlpha(scheme.wireOne(), LAMP_GLOW_ALPHA));
            graphics.fill(disc(centerX, centerY, LAMP_GLOW_RADIUS));
        }
        graphics.setColor(raised ? scheme.wireOne() : scheme.background());
        graphics.fill(disc(centerX, centerY, LAMP_RADIUS));
        graphics.setColor(raised ? scheme.componentStroke() : PartPanels.dim(scheme));
        graphics.setStroke(LAMP_RIM);
        graphics.draw(disc(centerX, centerY, LAMP_RADIUS));
    }

    private static Ellipse2D disc(double centerX, double centerY, double radius) {
        return new Ellipse2D.Double(centerX - radius, centerY - radius, 2 * radius, 2 * radius);
    }

    private static void lastAccessOrNotes(Graphics2D graphics, GameBoySystemState shown, ColorScheme scheme) {
        List<String> notes = GameBoySystemTexts.notes(shown);
        if (notes.isEmpty()) {
            String access = GameBoySystemTexts.access(shown.registers().lastAccess());
            float size = PartPanels.fitted(graphics, access, PartPanels.SMALL_SIZE + 1, true,
                    CONTENT_WIDTH - ROW_LEFT);
            PartPanels.text(graphics, access, ROW_LEFT, ACCESS_ROW, size,
                    accessColor(shown.registers().lastAccess(), scheme), PainterSupport.ALIGN_LEFT, true);
        } else {
            noteLines(graphics, notes, scheme);
        }
    }

    /** The notes about inputs it cannot read, cut into lines that fit, in the problem colour. */
    private static void noteLines(Graphics2D graphics, List<String> notes, ColorScheme scheme) {
        List<String> lines = PartPanels.wrapped(graphics, String.join(PartPanels.NOTES_SEPARATOR, notes),
                PartPanels.LETTER_SIZE, false, CONTENT_WIDTH - ROW_LEFT);
        for (int index = 0; index < lines.size(); index++) {
            PartPanels.text(graphics, lines.get(index), ROW_LEFT, NOTES_ROW + index * NOTES_STEP,
                    PartPanels.LETTER_SIZE, PartPanels.stopped(scheme), PainterSupport.ALIGN_LEFT,
                    false);
        }
    }

    /** The colour of the last access: the memories' blue for a read, their orange for a write, plain for none. */
    private static Color accessColor(Access access, ColorScheme scheme) {
        if (access.kind() == Kind.NONE) {
            return PartPanels.dim(scheme);
        }
        return PartPanels.readable(access.kind() == Kind.READ ? PartPanels.read(scheme)
                : PartPanels.write(scheme), scheme);
    }
}
