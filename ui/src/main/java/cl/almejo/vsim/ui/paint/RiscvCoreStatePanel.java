package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.RiscvCoreState;
import cl.almejo.vsim.core.computer.riscv.Rv32MachineState;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * The «Estado» panel: the program counter, the mode, and as lamps whether interrupts are allowed (INT) and which of the
 * three are requested (EXT, TMR, SFT). RISC-V has no flags.
 */
final class RiscvCoreStatePanel {

    private static final double HEIGHT = 72;
    private static final double NARROW_HEIGHT = 122;
    private static final double SIDE = 8;
    private static final double CELL_TOP = 28;
    private static final double NARROW_CELL_TOP = 26;
    private static final double CELL_HEIGHT = 20;
    private static final double COUNTER_WIDTH = 108;
    private static final double MODE_WIDTH = 100;
    private static final double LAMP_ROW = 34;
    private static final double LAMP_NAME_ROW = 58;
    private static final double LAMP_STEP = 36;
    private static final double LAMP_AFTER_CELLS = 26;
    private static final double NARROW_CELL_STEP = 24;
    private static final double NARROW_LAMP_ROW = 88;
    private static final double NARROW_LAMP_NAME_ROW = 108;
    private static final double LETTER_INSET = 5;
    private static final double VALUE_INSET = 6;
    private static final double CELL_GAP = 6;

    /** One lamp: the key of its name, whether it is on and whether the last clock changed it. */
    private record Lamp(String nameKey, boolean on, boolean changed) {
    }

    private RiscvCoreStatePanel() {
    }

    static void paint(Graphics2D graphics, double left, double top, double width, boolean narrow, RiscvCoreState shown,
                      ColorScheme scheme) {
        Rectangle2D area = new Rectangle2D.Double(left, top, width, narrow ? NARROW_HEIGHT : HEIGHT);
        PartPanels.panel(graphics, area, Messages.text("riscvCore.face.state"), scheme);
        boolean running = !shown.state().isStopped();
        boolean counterLit = running && shown.last().counterChanged();
        double cellsWidth = narrow ? width - 2 * SIDE : COUNTER_WIDTH;
        cell(graphics, new Rectangle2D.Double(left + SIDE, top + (narrow ? NARROW_CELL_TOP : CELL_TOP), cellsWidth,
                CELL_HEIGHT), Messages.text("riscvCore.face.pc"), RiscvCoreTexts.hex(shown.state().pc()), counterLit,
                scheme);
        Rv32MachineState machine = shown.state().machine();
        double modeLeft = narrow ? left + SIDE : left + SIDE + COUNTER_WIDTH + CELL_GAP;
        double modeTop = top + (narrow ? NARROW_CELL_TOP + NARROW_CELL_STEP : CELL_TOP);
        cell(graphics, new Rectangle2D.Double(modeLeft, modeTop, narrow ? cellsWidth : MODE_WIDTH, CELL_HEIGHT),
                Messages.text("riscvCore.face.mode"),
                Messages.text(machine.mode() == Rv32MachineState.Mode.MACHINE ? "riscvCore.face.machine"
                        : "riscvCore.face.user"), false, scheme);
        double lampLeft = narrow ? left + LAMP_AFTER_CELLS
                : modeLeft + MODE_WIDTH + LAMP_AFTER_CELLS;
        List<Lamp> lamps = lamps(shown, running);
        double step = narrow ? (width - 2 * LAMP_AFTER_CELLS) / (lamps.size() - 1) : LAMP_STEP;
        double lampTop = top + (narrow ? NARROW_LAMP_ROW : LAMP_ROW);
        double nameTop = top + (narrow ? NARROW_LAMP_NAME_ROW : LAMP_NAME_ROW);
        for (int index = 0; index < lamps.size(); index++) {
            Lamp lamp = lamps.get(index);
            double centerX = lampLeft + index * step;
            PartPanels.lamp(graphics, centerX, lampTop, lamp.on(), lamp.changed(), scheme);
            PartPanels.text(graphics, Messages.text(lamp.nameKey()), centerX, nameTop, PartPanels.LETTER_SIZE,
                    lamp.on() ? scheme.text() : PartPanels.dim(scheme), PainterSupport.ALIGN_CENTER, false);
        }
    }

    private static List<Lamp> lamps(RiscvCoreState shown, boolean running) {
        Rv32MachineState machine = shown.state().machine();
        Rv32MachineState.Interrupts interrupts = machine.interrupts();
        return List.of(new Lamp("riscvCore.face.int", machine.interruptsAllowed(),
                        running && shown.last().permissionChanged()),
                new Lamp("riscvCore.face.ext", interrupts.externalRequested(), false),
                new Lamp("riscvCore.face.tmr", interrupts.timerRequested(), false),
                new Lamp("riscvCore.face.sft", interrupts.softwareRequested(), false));
    }

    private static void cell(Graphics2D graphics, Rectangle2D area, String label, String value, boolean lit,
                             ColorScheme scheme) {
        PartPanels.cell(graphics, area, lit, scheme);
        PartPanels.text(graphics, label, area.getX() + LETTER_INSET, area.getCenterY(), PartPanels.SMALL_SIZE,
                lit ? PartPanels.textOn(true, scheme) : PartPanels.dim(scheme), PainterSupport.ALIGN_LEFT, false);
        PartPanels.text(graphics, value, area.getMaxX() - VALUE_INSET, area.getCenterY(), PartPanels.VALUE_SIZE,
                PartPanels.textOn(lit, scheme), PainterSupport.ALIGN_RIGHT, true);
    }
}
