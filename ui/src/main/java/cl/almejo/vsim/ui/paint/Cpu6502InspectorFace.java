package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.Cpu6502State;
import cl.almejo.vsim.core.computer.w65c02.W65c02State;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

/**
 * What Propiedades draws of a «CPU 6502 (W65C02S)»: the very panels the part draws, always in full, without the chip
 * around them; and the colours they use, so the legend can explain each one. Colours come from the scheme each time.
 */
public final class Cpu6502InspectorFace {

    /** What a colour of the face means; each has a line in the inspector's legend. */
    public enum Meaning { CHANGED, READ, WRITE, UNUSED, FLAG, STOPPED }

    /** The air around the panels, so their frames are never cut. */
    private static final double MARGIN = 2;
    private static final Cpu6502Face.Frame FRAME = new Cpu6502Face.Frame(
            Cpu6502Face.PANELS_WIDTH + 2 * Cpu6502Face.PANELS_LEFT, true, true, false);

    private Cpu6502InspectorFace() {
    }

    /** The colour the face uses for {@code meaning} in {@code scheme}. */
    public static Color color(Meaning meaning, ColorScheme scheme) {
        return switch (meaning) {
            case CHANGED -> PartPanels.lit(scheme);
            case READ -> PartPanels.read(scheme);
            case WRITE -> PartPanels.write(scheme);
            case UNUSED -> PartPanels.dim(scheme);
            case FLAG -> scheme.wireOne();
            case STOPPED -> PartPanels.stopped(scheme);
        };
    }

    /** The panels' size in pixels at scale 1, with a little air around them. */
    public static Dimension size() {
        double height = Cpu6502Face.INSTRUCTION_HEIGHT + Cpu6502Registers.REGISTERS_HEIGHT
                + Cpu6502Registers.FLAGS_HEIGHT + 2 * Cpu6502Face.PANEL_GAP;
        return new Dimension((int) Math.ceil(Cpu6502Face.PANELS_WIDTH + 2 * MARGIN),
                (int) Math.ceil(height + 2 * MARGIN));
    }

    /** Paints every panel at the graphics' scale. */
    public static void paint(Graphics2D graphics, VisibleState state, ColorScheme scheme) {
        Rectangle2D first = FRAME.instruction();
        Graphics2D panels = (Graphics2D) graphics.create();
        try {
            panels.translate(MARGIN - first.getX(), MARGIN - first.getY());
            Cpu6502Face.paintPanels(panels, FRAME, shown(state), scheme);
        } finally {
            panels.dispose();
        }
    }

    /** The state in one line, for the accessible name: the instruction, the registers and what the bus did. */
    public static String summary(VisibleState state) {
        Cpu6502State shown = shown(state);
        if (shown.state().mode() == W65c02State.Mode.STOPPED_BY_PROBLEM) {
            return Messages.text("cpu6502.face.stopped") + ", " + Cpu6502Texts.reason(shown.state());
        }
        W65c02State.Registers registers = shown.state().registers();
        return Messages.format("cpu6502.inspector.state", Cpu6502Texts.word(registers.pc()),
                Cpu6502Texts.name(shown.state()), Cpu6502Texts.byteOf(registers.a()),
                Cpu6502Texts.byteOf(registers.x()), Cpu6502Texts.byteOf(registers.y()),
                Cpu6502Texts.byteOf(registers.s()), Cpu6502Texts.access(shown.state().lastAccess()));
    }

    private static Cpu6502State shown(VisibleState state) {
        return state instanceof Cpu6502State cpu ? cpu : Cpu6502Face.sample();
    }
}
