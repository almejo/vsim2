package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.RiscvCoreState;
import cl.almejo.vsim.core.computer.riscv.Rv32MachineState;
import cl.almejo.vsim.core.computer.riscv.Rv32Problem;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;

/**
 * What Propiedades draws of a «CPU RISC-V»: the panels the part draws, always in full, without the chip around them,
 * and the colours they use, so the legend can explain each one. Colours come from the scheme each time they are asked
 * for, never kept.
 */
public final class RiscvCoreInspectorFace {

    /** What a colour of the face means; each has a line in the inspector's legend. */
    public enum Meaning {
        CHANGED, READ, WRITE, REQUEST, STOPPED
    }

    /** The air around the panels, so their frames are never cut. */
    private static final double MARGIN = 2;
    private static final double WIDTH = RiscvCoreFace.BODY_WIDTH - 2 * RiscvCoreFace.PANELS_LEFT + 2 * MARGIN;
    /** The panels of a full wide face end a little under the «Estado» panel. */
    private static final double HEIGHT = RiscvCoreFace.FULL_HEIGHT - RiscvCoreFace.INSTRUCTION_TOP;

    private RiscvCoreInspectorFace() {
    }

    /** The colour the face uses for {@code meaning} in {@code scheme}. */
    public static Color color(Meaning meaning, ColorScheme scheme) {
        return switch (meaning) {
            case CHANGED -> PartPanels.lit(scheme);
            case READ -> PartPanels.read(scheme);
            case WRITE -> PartPanels.write(scheme);
            case REQUEST -> scheme.wireOne();
            case STOPPED -> PartPanels.stopped(scheme);
        };
    }

    /** The face's size in pixels at scale 1: the panels of a full face and a little air around them. */
    public static Dimension size() {
        return new Dimension((int) Math.ceil(WIDTH), (int) Math.ceil(HEIGHT));
    }

    /** Paints the panels of the full face, at the graphics' scale, the bus lines always shown. */
    public static void paint(Graphics2D graphics, VisibleState state, ColorScheme scheme) {
        Graphics2D panels = (Graphics2D) graphics.create();
        try {
            panels.translate(MARGIN - RiscvCoreFace.PANELS_LEFT, MARGIN - RiscvCoreFace.INSTRUCTION_TOP);
            RiscvCoreFace.paintPanels(panels, new RiscvCoreFace.Frame(RiscvCoreFace.BODY_WIDTH,
                    RiscvCoreFace.FULL_HEIGHT, true, true, false), shownOf(state), scheme);
        } finally {
            panels.dispose();
        }
    }

    /** The one-line summary of the state, for the accessible name. */
    public static String summary(VisibleState state) {
        RiscvCoreState shown = shownOf(state);
        if (shown.state().isStopped()) {
            Rv32Problem problem = shown.state().problem().orElseThrow();
            return RiscvCoreTexts.headline(problem) + ", " + RiscvCoreTexts.reason(problem);
        }
        return Messages.format("riscvCore.inspector.state", RiscvCoreTexts.hex(shown.state().pc()),
                RiscvCoreTexts.name(shown.state()),
                Messages.text(shown.state().machine().mode() == Rv32MachineState.Mode.MACHINE
                        ? "riscvCore.face.machine" : "riscvCore.face.user"),
                RiscvCoreTexts.access(shown.last()));
    }

    private static RiscvCoreState shownOf(VisibleState state) {
        return state instanceof RiscvCoreState core ? core : RiscvCoreFace.sample();
    }
}
