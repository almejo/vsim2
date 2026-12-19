package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState.Register;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.ui.gameboy.GameBoyCoreTexts;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

import static cl.almejo.vsim.ui.paint.GameBoyCorePanels.SMALL_SIZE;
import static cl.almejo.vsim.ui.paint.GameBoyCorePanels.VALUE_SIZE;

/**
 * The three panels under the instruction: «Registros» (AF, BC, DE and HL, each pair one row with its two halves lit on
 * their own and the 16-bit value beside it), «Banderas» (Z, N, H and C as lamps with their 1 or 0) and «Punteros» (PC
 * and SP). A register the last cycle changed is lit; a stopped core lights nothing.
 */
final class GameBoyCoreRegisters {

    /** The panels' top, the registers' size and the one of the right column, in local pixels. */
    static final double TOP = 110;
    private static final double REGISTERS_WIDTH = 190;
    private static final double REGISTERS_HEIGHT = 126;
    private static final double COLUMN_GAP = 10;
    private static final double RIGHT_WIDTH = 140;
    private static final double FLAGS_HEIGHT = 58;
    private static final double POINTERS_TOP = 66;
    private static final double POINTERS_HEIGHT = 60;
    private static final double ROW_TOP = 24;
    private static final double ROW_STEP = 25;
    private static final double CELL_HEIGHT = 20;
    private static final double HALF_WIDTH = 46;
    private static final double PAIR_NAME_LEFT = 12;
    private static final double CELL_LEFT = 44;
    private static final double LONG_VALUE_GAP = 8;
    private static final double LETTER_INSET = 5;
    private static final double VALUE_INSET = 7;
    private static final double LAMP_FIRST = 24;
    private static final double LAMP_STEP = 33;
    private static final double LAMP_ROW = 34;
    private static final double LAMP_LETTER_ROW = 49;
    private static final double POINTER_ROW = 24;
    private static final double POINTER_MARGIN = 8;
    private static final int BYTE_DIGITS = 2;
    private static final int WORD_DIGITS = 4;
    private static final int FLAG_BITS = 4;
    private static final int FIRST_FLAG_BIT = 7;
    private static final String FLAG_LETTERS = "ZNHC";
    /** The pairs of the registers panel: the registers of the left and of the right half. */
    private static final List<List<Register>> PAIRS = List.of(List.of(Register.A, Register.F),
            List.of(Register.B, Register.C), List.of(Register.D, Register.E), List.of(Register.H, Register.L));

    private GameBoyCoreRegisters() {
    }

    /** Paints the three panels of a body whose instruction panel starts at {@code left} and is {@code width} wide. */
    static void paint(Graphics2D graphics, double left, double width, GameBoyCoreState shown, ColorScheme scheme) {
        boolean running = shown.state().problem() == null;
        registers(graphics, left, shown, running, scheme);
        double rightLeft = left + REGISTERS_WIDTH + COLUMN_GAP;
        flags(graphics, rightLeft, Math.min(RIGHT_WIDTH, left + width - rightLeft), shown, running, scheme);
        pointers(graphics, rightLeft, Math.min(RIGHT_WIDTH, left + width - rightLeft), shown, running, scheme);
    }

    private static void registers(Graphics2D graphics, double left, GameBoyCoreState shown, boolean running,
                                  ColorScheme scheme) {
        GameBoyCorePanels.panel(graphics, new Rectangle2D.Double(left, TOP, REGISTERS_WIDTH, REGISTERS_HEIGHT),
                Messages.text("gameBoyCore.face.registers"), scheme);
        for (int row = 0; row < PAIRS.size(); row++) {
            double top = TOP + ROW_TOP + row * ROW_STEP;
            Register high = PAIRS.get(row).get(0);
            Register low = PAIRS.get(row).get(1);
            GameBoyCorePanels.text(graphics, high.name() + low.name(), left + PAIR_NAME_LEFT,
                    top + CELL_HEIGHT / 2, SMALL_SIZE + 1, GameBoyCorePanels.dim(scheme),
                    PainterSupport.ALIGN_LEFT, true);
            half(graphics, left + CELL_LEFT, top, high, shown, running, scheme);
            half(graphics, left + CELL_LEFT + HALF_WIDTH, top, low, shown, running, scheme);
            graphics.setColor(GameBoyCorePanels.dim(scheme));
            graphics.draw(new Line2D.Double(left + CELL_LEFT + HALF_WIDTH, top + 3, left + CELL_LEFT + HALF_WIDTH,
                    top + CELL_HEIGHT - 3));
            int pair = value(shown.state(), high) << 8 | value(shown.state(), low);
            GameBoyCorePanels.quietText(graphics, "0x" + GameBoyCoreTexts.hex(pair, WORD_DIGITS),
                    left + CELL_LEFT + 2 * HALF_WIDTH + LONG_VALUE_GAP, top + CELL_HEIGHT / 2, SMALL_SIZE + 1,
                    GameBoyCorePanels.dim(scheme), PainterSupport.ALIGN_LEFT);
        }
    }

    /** One 8-bit half: its letter small at the left and its value at the right, lit when it changed. */
    private static void half(Graphics2D graphics, double left, double top, Register register,
                             GameBoyCoreState shown, boolean running, ColorScheme scheme) {
        boolean lit = running && shown.changed(register);
        Rectangle2D cell = new Rectangle2D.Double(left, top, HALF_WIDTH, CELL_HEIGHT);
        GameBoyCorePanels.cell(graphics, cell, lit, scheme);
        GameBoyCorePanels.text(graphics, register.name(), left + LETTER_INSET, top + CELL_HEIGHT / 2,
                SMALL_SIZE - 1, lit ? GameBoyCorePanels.textOn(true, scheme) : GameBoyCorePanels.dim(scheme),
                PainterSupport.ALIGN_LEFT, false);
        GameBoyCorePanels.text(graphics, GameBoyCoreTexts.hex(value(shown.state(), register), BYTE_DIGITS),
                left + HALF_WIDTH - VALUE_INSET, top + CELL_HEIGHT / 2, VALUE_SIZE,
                GameBoyCorePanels.textOn(lit, scheme), PainterSupport.ALIGN_RIGHT, true);
    }

    private static void flags(Graphics2D graphics, double left, double width, GameBoyCoreState shown,
                              boolean running, ColorScheme scheme) {
        GameBoyCorePanels.panel(graphics, new Rectangle2D.Double(left, TOP, width, FLAGS_HEIGHT),
                Messages.text("gameBoyCore.face.flags"), scheme);
        Register[] flagRegisters = {Register.FLAG_Z, Register.FLAG_N, Register.FLAG_H, Register.FLAG_C};
        for (int flag = 0; flag < FLAG_BITS; flag++) {
            double centerX = left + LAMP_FIRST + flag * LAMP_STEP * width / RIGHT_WIDTH;
            boolean set = (shown.state().f() >>> (FIRST_FLAG_BIT - flag) & 1) != 0;
            GameBoyCorePanels.lamp(graphics, centerX, TOP + LAMP_ROW, set,
                    running && shown.changed(flagRegisters[flag]), scheme);
            GameBoyCorePanels.text(graphics, String.valueOf(FLAG_LETTERS.charAt(flag)), centerX,
                    TOP + LAMP_LETTER_ROW, SMALL_SIZE + 1, set ? scheme.text() : GameBoyCorePanels.dim(scheme),
                    PainterSupport.ALIGN_CENTER, false);
        }
    }

    private static void pointers(Graphics2D graphics, double left, double width, GameBoyCoreState shown,
                                 boolean running, ColorScheme scheme) {
        double top = TOP + POINTERS_TOP;
        GameBoyCorePanels.panel(graphics, new Rectangle2D.Double(left, top, width, POINTERS_HEIGHT),
                Messages.text("gameBoyCore.face.pointers"), scheme);
        double cellWidth = (width - 3 * POINTER_MARGIN) / 2;
        pointer(graphics, new Rectangle2D.Double(left + POINTER_MARGIN, top + POINTER_ROW,
                cellWidth, CELL_HEIGHT), Register.PC, shown, running, scheme);
        pointer(graphics, new Rectangle2D.Double(left + 2 * POINTER_MARGIN + cellWidth,
                top + POINTER_ROW, cellWidth, CELL_HEIGHT), Register.SP, shown, running, scheme);
    }

    private static void pointer(Graphics2D graphics, Rectangle2D area, Register register, GameBoyCoreState shown,
                                boolean running, ColorScheme scheme) {
        boolean lit = running && shown.changed(register);
        GameBoyCorePanels.cell(graphics, area, lit, scheme);
        GameBoyCorePanels.text(graphics, register.name(), area.getX() + LETTER_INSET, area.getCenterY(),
                SMALL_SIZE, lit ? GameBoyCorePanels.textOn(true, scheme) : GameBoyCorePanels.dim(scheme),
                PainterSupport.ALIGN_LEFT, false);
        GameBoyCorePanels.text(graphics, GameBoyCoreTexts.hex(value(shown.state(), register), WORD_DIGITS),
                area.getMaxX() - VALUE_INSET, area.getCenterY(), VALUE_SIZE, GameBoyCorePanels.textOn(lit, scheme),
                PainterSupport.ALIGN_RIGHT, true);
    }

    /** The value of {@code register} in {@code state}. */
    static int value(Sm83State state, Register register) {
        return switch (register) {
            case A -> state.a();
            case F -> state.f();
            case B -> state.b();
            case C -> state.c();
            case D -> state.d();
            case E -> state.e();
            case H -> state.h();
            case L -> state.l();
            case PC -> state.pc();
            case SP -> state.sp();
            case FLAG_Z -> state.f() >>> 7 & 1;
            case FLAG_N -> state.f() >>> 6 & 1;
            case FLAG_H -> state.f() >>> 5 & 1;
            case FLAG_C -> state.f() >>> 4 & 1;
        };
    }
}
