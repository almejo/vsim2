package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.RiscvCoreState;
import cl.almejo.vsim.core.computer.riscv.Rv32Disassembler;
import cl.almejo.vsim.core.computer.riscv.Rv32Registers;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

/**
 * The «Registros» panel: the 32 registers by the names gcc gives them, four columns of eight in a wide face and two of
 * sixteen in a stacked one. The one the last clock wrote is lit.
 */
final class RiscvCoreRegisters {

    private static final int WIDE_COLUMNS = 4;
    private static final int STACKED_COLUMNS = 2;
    private static final double SIDE = 8;
    private static final double COLUMN_GAP = 4;
    private static final double ROW_TOP = 23;
    private static final double ROW_STEP = 21;
    private static final double STACKED_ROW_STEP = 20;
    private static final double CELL_HEIGHT = 18;
    private static final double LETTER_INSET = 5;
    private static final double VALUE_INSET = 5;
    private static final double BOTTOM = 2;

    private RiscvCoreRegisters() {
    }

    /** The area of the panel whose top left is {@code left}, {@code top}. */
    static Rectangle2D area(double left, double top, double width, boolean wide) {
        int rows = Rv32Registers.COUNT / columns(wide);
        return new Rectangle2D.Double(left, top, width, ROW_TOP + rows * step(wide) + BOTTOM);
    }

    private static int columns(boolean wide) {
        return wide ? WIDE_COLUMNS : STACKED_COLUMNS;
    }

    private static double step(boolean wide) {
        return wide ? ROW_STEP : STACKED_ROW_STEP;
    }

    static void paint(Graphics2D graphics, Rectangle2D area, RiscvCoreState shown, ColorScheme scheme) {
        PartPanels.panel(graphics, area, Messages.text("riscvCore.face.registers"), scheme);
        boolean wide = area.getHeight() < ROW_TOP + Rv32Registers.COUNT / STACKED_COLUMNS * STACKED_ROW_STEP;
        int columns = columns(wide);
        int perColumn = Rv32Registers.COUNT / columns;
        double cellWidth = (area.getWidth() - 2 * SIDE - (columns - 1) * COLUMN_GAP) / columns;
        boolean running = shown.state().problem().isEmpty();
        for (int register = 0; register < Rv32Registers.COUNT; register++) {
            Rectangle2D cell = new Rectangle2D.Double(
                    area.getX() + SIDE + register / perColumn * (cellWidth + COLUMN_GAP),
                    area.getY() + ROW_TOP + register % perColumn * step(wide), cellWidth, CELL_HEIGHT);
            boolean lit = running && register != 0 && shown.state().progress().changedRegister() == register;
            PartPanels.cell(graphics, cell, lit, scheme);
            PartPanels.text(graphics, Rv32Disassembler.register(register), cell.getX() + LETTER_INSET,
                    cell.getCenterY(), PartPanels.SMALL_SIZE, lit ? PartPanels.textOn(true, scheme)
                            : PartPanels.dim(scheme), PainterSupport.ALIGN_LEFT, false);
            PartPanels.text(graphics, RiscvCoreTexts.hex(shown.state().registers().get(register)),
                    cell.getMaxX() - VALUE_INSET, cell.getCenterY(), PartPanels.VALUE_SIZE,
                    PartPanels.textOn(lit, scheme), PainterSupport.ALIGN_RIGHT, true);
        }
    }
}
