package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.Cpu6502State;
import cl.almejo.vsim.core.component.VisibleState.Cpu6502State.Register;
import cl.almejo.vsim.core.computer.w65c02.W65c02Flags;
import cl.almejo.vsim.core.computer.w65c02.W65c02State;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * The two panels under the instruction of a «CPU 6502 (W65C02S)»: «Registros» (A, X and Y over PC and S, S with the 01
 * of the stack's page dim before it) and «Banderas» (N, V, D, I, Z and C as lamps, and P whole in the title's strip; B
 * has no lamp because the chip does not keep it). What the last cycle changed is lit; a stopped CPU lights nothing.
 */
final class Cpu6502Registers {

    static final double REGISTERS_HEIGHT = 78;
    static final double FLAGS_HEIGHT = 64;
    private static final double SIDE = 8;
    private static final double CELL_GAP = 4;
    private static final double FIRST_ROW = 24;
    private static final double SECOND_ROW = 51;
    private static final double CELL_HEIGHT = 21;
    private static final double INSET = 7;
    private static final double LAMP_ROW = 35;
    private static final double LETTER_ROW = 54;
    private static final double STRIP_ROW = PartPanels.TITLE_STRIP / 2;
    /** Bit 5 and B, always 1 when P is seen from outside. */
    private static final int ALWAYS_SHOWN = W65c02Flags.ALWAYS_ONE | W65c02Flags.BREAK;
    private static final String STACK_PAGE = "01";
    private static final List<Register> BYTES = List.of(Register.A, Register.X, Register.Y);
    private static final List<Register> POINTERS = List.of(Register.PC, Register.S);
    private static final List<Register> FLAGS = List.of(Register.FLAG_N, Register.FLAG_V, Register.FLAG_D,
            Register.FLAG_I, Register.FLAG_Z, Register.FLAG_C);
    private static final int FLAG_NAME_START = "FLAG_".length();

    private Cpu6502Registers() {
    }

    /** Paints both panels under {@code instruction}, as wide as it. */
    static void paint(Graphics2D graphics, Rectangle2D instruction, Cpu6502State shown, ColorScheme scheme) {
        double top = instruction.getMaxY() + Cpu6502Face.PANEL_GAP;
        Rectangle2D registers = new Rectangle2D.Double(instruction.getX(), top, instruction.getWidth(),
                REGISTERS_HEIGHT);
        PartPanels.panel(graphics, registers, Messages.text("cpu6502.face.registers"), scheme);
        cells(graphics, registers, FIRST_ROW, BYTES, shown, scheme);
        cells(graphics, registers, SECOND_ROW, POINTERS, shown, scheme);
        flags(graphics, new Rectangle2D.Double(instruction.getX(), registers.getMaxY() + Cpu6502Face.PANEL_GAP,
                instruction.getWidth(), FLAGS_HEIGHT), shown, scheme);
    }

    private static boolean lit(Cpu6502State shown, Register register) {
        return shown.changed(register) && shown.state().mode() != W65c02State.Mode.STOPPED_BY_PROBLEM;
    }

    /** A row of cells of the same width, one per register. */
    private static void cells(Graphics2D graphics, Rectangle2D panel, double row, List<Register> registers,
                              Cpu6502State shown, ColorScheme scheme) {
        int count = registers.size();
        double width = (panel.getWidth() - 2 * SIDE - CELL_GAP * (count - 1)) / count;
        for (int index = 0; index < count; index++) {
            cell(graphics, new Rectangle2D.Double(panel.getX() + SIDE + index * (width + CELL_GAP),
                    panel.getY() + row, width, CELL_HEIGHT), registers.get(index), shown, scheme);
        }
    }

    private static void cell(Graphics2D graphics, Rectangle2D area, Register register, Cpu6502State shown,
                             ColorScheme scheme) {
        boolean lit = lit(shown, register);
        PartPanels.cell(graphics, area, lit, scheme);
        PartPanels.text(graphics, register.name(), area.getX() + INSET, area.getCenterY(), PartPanels.SMALL_SIZE,
                lit ? PartPanels.textOn(true, scheme) : PartPanels.dim(scheme), PainterSupport.ALIGN_LEFT, false);
        int value = shown.value(register);
        String text = register == Register.PC ? Cpu6502Texts.word(value) : Cpu6502Texts.byteOf(value);
        double right = area.getMaxX() - INSET;
        PartPanels.text(graphics, text, right, area.getCenterY(), PartPanels.VALUE_SIZE,
                PartPanels.textOn(lit, scheme), PainterSupport.ALIGN_RIGHT, true);
        if (register == Register.S) {
            PartPanels.text(graphics, STACK_PAGE,
                    right - PartPanels.width(graphics, text, PartPanels.VALUE_SIZE, true), area.getCenterY(),
                    PartPanels.VALUE_SIZE, lit ? PartPanels.textOn(true, scheme) : PartPanels.dim(scheme),
                    PainterSupport.ALIGN_RIGHT, true);
        }
    }

    private static void flags(Graphics2D graphics, Rectangle2D area, Cpu6502State shown, ColorScheme scheme) {
        PartPanels.panel(graphics, area, Messages.text("cpu6502.face.flags"), scheme);
        PartPanels.text(graphics, "P " + Cpu6502Texts.byteOf(shown.state().registers().status() | ALWAYS_SHOWN),
                area.getMaxX() - SIDE, area.getY() + STRIP_ROW, PartPanels.SMALL_SIZE, PartPanels.dim(scheme),
                PainterSupport.ALIGN_RIGHT, true);
        double step = area.getWidth() / FLAGS.size();
        for (int index = 0; index < FLAGS.size(); index++) {
            Register flag = FLAGS.get(index);
            double centerX = area.getX() + (index + 0.5) * step;
            boolean set = shown.value(flag) != 0;
            PartPanels.lamp(graphics, centerX, area.getY() + LAMP_ROW, set, lit(shown, flag), scheme);
            PartPanels.text(graphics, flag.name().substring(FLAG_NAME_START), centerX, area.getY() + LETTER_ROW,
                    PartPanels.PAIR_SIZE, set ? scheme.text() : PartPanels.dim(scheme), PainterSupport.ALIGN_CENTER,
                    false);
        }
    }
}
