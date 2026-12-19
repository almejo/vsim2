package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Core;
import cl.almejo.vsim.core.computer.sm83.Sm83Disassembler;
import cl.almejo.vsim.core.computer.sm83.Sm83Options;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.ui.gameboy.GameBoyCoreTexts;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

import static cl.almejo.vsim.ui.paint.GameBoyCorePanels.SMALL_SIZE;

/**
 * What the «Núcleo Game Boy (SM83)» shows inside its body, in local pixels from the body's corner
 * (the approved drawing,
 * mockup 2026-12-19): the title; the «Instrucción» panel (its address, its name, one dot per cycle with the current one
 * lit and, after a small «BUS» tag, what the bus did in this cycle) and, unless compact, the registers, the flags and
 * the pointers. A stopped core says «Detenida» and why in the instruction panel and lights nothing. The inspector
 * paints the same face, scaled.
 */
final class GameBoyCoreFace {

    /** The body's width in local pixels (58 grid units); the panels are centred in it. */
    static final double BODY_WIDTH = 464;
    /** The height of the body with the registers and without them. */
    static final double FULL_HEIGHT = 264;
    static final double COMPACT_HEIGHT = 128;
    private static final double SIDE_ROOM = 62;
    private static final double TITLE_ROW = 13;
    private static final double INSTRUCTION_TOP = 26;
    private static final double INSTRUCTION_HEIGHT = 74;
    private static final double ADDRESS_LEFT = 10;
    private static final double NAME_LEFT = 56;
    private static final double LINE_ROW = 40;
    private static final double REASON_ROW = 62;
    private static final double BUS_ROW = 63;
    private static final double BUS_TAG_LEFT = 8;
    private static final double BUS_TAG_WIDTH = 30;
    private static final double BUS_TAG_HEIGHT = 14;
    private static final double BUS_TEXT_LEFT = 46;
    private static final double DOT_RADIUS = 4.5;
    private static final double DOT_STEP = 14;
    private static final double DOT_RIGHT = 12;
    private static final double DOT_ROW = 33;
    private static final float TITLE_SIZE = 11f;
    private static final float ADDRESS_SIZE = 12f;
    private static final float NAME_SIZE = 13f;
    private static final float BUS_SIZE = 10.5f;
    private static final float NOTE_SIZE = 7f;
    private static final int FIRST_ADDRESS_DIGITS = 4;
    private static final BasicStroke DOT_STROKE = new BasicStroke(1f);
    private static final BasicStroke TAG_STROKE = new BasicStroke(1f);
    private static final GameBoyCoreState SAMPLE = new GameBoyCoreState(
            new Sm83Core(Sm83Options.defaults()).state(), 0, false, false, false);

    private GameBoyCoreFace() {
    }

    /** What the palette and a part nobody simulates show: the core as it is after a reset. */
    static GameBoyCoreState sample() {
        return SAMPLE;
    }

    /** Paints the face of a body {@code height} tall (full or compact) for {@code shown}. */
    static void paint(Graphics2D graphics, String title, double height, boolean showBus, GameBoyCoreState shown,
                      ColorScheme scheme) {
        GameBoyCorePanels.text(graphics, title, BODY_WIDTH / 2, TITLE_ROW, TITLE_SIZE, scheme.text(),
                PainterSupport.ALIGN_CENTER, false);
        Rectangle2D panel = new Rectangle2D.Double(SIDE_ROOM, INSTRUCTION_TOP, BODY_WIDTH - 2 * SIDE_ROOM,
                INSTRUCTION_HEIGHT);
        GameBoyCorePanels.panel(graphics, panel, Messages.text("gameBoyCore.face.instruction"), scheme);
        warnings(graphics, panel, shown, scheme);
        if (shown.state().problem() != null) {
            stopped(graphics, panel, shown.state(), scheme);
        } else {
            instruction(graphics, panel, shown, showBus, scheme);
        }
        if (height > COMPACT_HEIGHT) {
            GameBoyCoreRegisters.paint(graphics, panel.getX(), panel.getWidth(), shown, scheme);
        }
    }

    /** Only the title and the instruction's name, centred: the part turned a quarter, where panels would not read. */
    static void paintFolded(Graphics2D graphics, String title, double height, GameBoyCoreState shown,
                            ColorScheme scheme) {
        GameBoyCorePanels.text(graphics, title, BODY_WIDTH / 2, height / 2 - 8, TITLE_SIZE, scheme.text(),
                PainterSupport.ALIGN_CENTER, false);
        boolean stopped = shown.state().problem() != null;
        GameBoyCorePanels.text(graphics, stopped ? Messages.text("gameBoyCore.face.stopped") : nameOf(shown.state()),
                BODY_WIDTH / 2, height / 2 + 8, NAME_SIZE,
                stopped ? GameBoyCorePanels.readable(GameBoyCorePanels.stopped(scheme), scheme) : scheme.text(),
                PainterSupport.ALIGN_CENTER, true);
    }

    /** The name of the instruction in progress; «—» before the first cycle. */
    static String nameOf(Sm83State state) {
        return state.cyclesOfInstruction() == 0 ? "—" : Sm83Disassembler.name(state);
    }

    private static void instruction(Graphics2D graphics, Rectangle2D panel, GameBoyCoreState shown, boolean showBus,
                                    ColorScheme scheme) {
        Sm83State state = shown.state();
        double left = panel.getX();
        double top = panel.getY();
        int address = state.cyclesOfInstruction() == 0 ? state.pc() : state.instructionAddress();
        GameBoyCorePanels.text(graphics, GameBoyCoreTexts.hex(address, FIRST_ADDRESS_DIGITS), left + ADDRESS_LEFT,
                top + LINE_ROW, ADDRESS_SIZE, GameBoyCorePanels.dim(scheme), PainterSupport.ALIGN_LEFT, true);
        GameBoyCorePanels.text(graphics, nameOf(state), left + NAME_LEFT, top + LINE_ROW, NAME_SIZE, scheme.text(),
                PainterSupport.ALIGN_LEFT, true);
        dots(graphics, panel, state, scheme);
        if (showBus) {
            busLine(graphics, panel, shown, scheme);
        }
    }

    /**
     * One dot per cycle of the instruction, from the right edge: done ones filled dim, the current lit,
     * the rest hollow.
     */
    private static void dots(Graphics2D graphics, Rectangle2D panel, Sm83State state, ColorScheme scheme) {
        int total = state.cyclesOfInstruction();
        for (int cycle = 1; cycle <= total; cycle++) {
            double centerX = panel.getMaxX() - DOT_RIGHT - (total - cycle) * DOT_STEP;
            Ellipse2D dot = new Ellipse2D.Double(centerX - DOT_RADIUS, panel.getY() + DOT_ROW - DOT_RADIUS,
                    2 * DOT_RADIUS, 2 * DOT_RADIUS);
            Color color = cycle == state.cycleInInstruction() ? GameBoyCorePanels.lit(scheme)
                    : GameBoyCorePanels.dim(scheme);
            graphics.setColor(color);
            if (cycle <= state.cycleInInstruction()) {
                graphics.fill(dot);
            }
            graphics.setStroke(DOT_STROKE);
            graphics.draw(dot);
        }
    }

    /**
     * «BUS» in a small tag, then «lee 0006 → 48» in the read colour, «escribe FFFC ← 0A» in the write
     * one, or nothing.
     */
    private static void busLine(Graphics2D graphics, Rectangle2D panel, GameBoyCoreState shown, ColorScheme scheme) {
        double top = panel.getY() + BUS_ROW;
        graphics.setColor(GameBoyCorePanels.dim(scheme));
        graphics.setStroke(TAG_STROKE);
        graphics.draw(new RoundRectangle2D.Double(panel.getX() + BUS_TAG_LEFT, top - BUS_TAG_HEIGHT / 2 + 1,
                BUS_TAG_WIDTH, BUS_TAG_HEIGHT, 3, 3));
        GameBoyCorePanels.text(graphics, Messages.text("gameBoyCore.face.bus"),
                panel.getX() + BUS_TAG_LEFT + BUS_TAG_WIDTH / 2, top + 1, NOTE_SIZE, GameBoyCorePanels.dim(scheme),
                PainterSupport.ALIGN_CENTER, false);
        Sm83Access access = shown.access();
        Color color = switch (access.kind()) {
            case READ -> GameBoyCorePanels.readable(GameBoyCorePanels.read(scheme), scheme);
            case WRITE -> GameBoyCorePanels.readable(GameBoyCorePanels.write(scheme), scheme);
            case NONE -> GameBoyCorePanels.dim(scheme);
        };
        GameBoyCorePanels.text(graphics, busText(shown), panel.getX() + BUS_TEXT_LEFT, top + 1, BUS_SIZE, color,
                PainterSupport.ALIGN_LEFT, true);
    }

    /** What the bus line says: the access, or that the core waits for an interrupt (it makes no access then). */
    static String busText(GameBoyCoreState shown) {
        return switch (shown.state().mode()) {
            case HALTED -> Messages.text("gameBoyCore.bus.halted");
            case STOPPED -> Messages.text("gameBoyCore.bus.stopped");
            default -> GameBoyCoreTexts.access(shown.access());
        };
    }

    private static void stopped(Graphics2D graphics, Rectangle2D panel, Sm83State state, ColorScheme scheme) {
        Color red = GameBoyCorePanels.readable(GameBoyCorePanels.stopped(scheme), scheme);
        GameBoyCorePanels.text(graphics, Messages.text("gameBoyCore.face.stopped"), panel.getX() + ADDRESS_LEFT,
                panel.getY() + LINE_ROW, ADDRESS_SIZE + 2, red, PainterSupport.ALIGN_LEFT, true);
        GameBoyCorePanels.text(graphics, GameBoyCoreTexts.reason(state.problem()), panel.getX() + ADDRESS_LEFT,
                panel.getY() + REASON_ROW, BUS_SIZE, red, PainterSupport.ALIGN_LEFT, false);
    }

    /** A line at the strip's right end for each input the core read as something else than a 0 or a 1. */
    private static void warnings(Graphics2D graphics, Rectangle2D panel, GameBoyCoreState shown, ColorScheme scheme) {
        List<String> notes = new ArrayList<>();
        if (shown.clockUndefined()) {
            notes.add(Messages.text("gameBoyCore.face.clockUndefined"));
        }
        if (shown.resetUndefined()) {
            notes.add(Messages.text("gameBoyCore.face.resetUndefined"));
        }
        if (shown.interruptsUndefined()) {
            notes.add(Messages.text("gameBoyCore.face.interruptsUndefined"));
        }
        if (!notes.isEmpty()) {
            GameBoyCorePanels.text(graphics, String.join(" · ", notes), panel.getMaxX() - 8,
                    panel.getY() + 9, SMALL_SIZE - 1,
                    GameBoyCorePanels.readable(scheme.warning(), scheme), PainterSupport.ALIGN_RIGHT, false);
        }
    }
}
