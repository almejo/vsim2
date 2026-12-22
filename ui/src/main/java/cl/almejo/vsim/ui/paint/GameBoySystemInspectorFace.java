package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem.State;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;

/**
 * What Propiedades draws of a «Sistema Game Boy»: the chip's contents, the very panels and lines the part draws,
 * without the chip around them (no body, no pins, no title), the way it draws the video's (the user, 2026-12-22); and
 * the colours they use, so the legend can explain each one. Colours come from the scheme each time they are asked
 * for, never kept.
 */
public final class GameBoySystemInspectorFace {

    /** What a colour of the face means; each has a line in the inspector's legend. */
    public enum Meaning {
        FLAG, ACKNOWLEDGED, READ, WRITE, PROBLEM
    }

    /** The air around the content, so the panels' frames are never cut. */
    private static final double MARGIN = 2;
    private static final double WIDTH = GameBoySystemFace.CONTENT_WIDTH + 2 * MARGIN;
    private static final double HEIGHT = GameBoySystemFace.CONTENT_BOTTOM - GameBoySystemFace.TIMER_TOP + 2 * MARGIN;

    private GameBoySystemInspectorFace() {
    }

    /** The colour the face uses for {@code meaning} in {@code scheme}. */
    public static Color color(Meaning meaning, ColorScheme scheme) {
        return switch (meaning) {
            case FLAG -> scheme.wireOne();
            case ACKNOWLEDGED -> GameBoyCorePanels.lit(scheme);
            case READ -> GameBoyCorePanels.read(scheme);
            case WRITE -> GameBoyCorePanels.write(scheme);
            case PROBLEM -> GameBoyCorePanels.stopped(scheme);
        };
    }

    /** The face's size in pixels at scale 1: the content and a little air around it. */
    public static Dimension size() {
        return new Dimension((int) Math.ceil(WIDTH), (int) Math.ceil(HEIGHT));
    }

    /**
     * How much the face is scaled in a panel {@code availableWidth} pixels wide when the interface is at
     * {@code interfaceScale} (1 at 100 %): the interface's own scale, or less when the panel is too narrow for the
     * whole face, so that it is never cut.
     */
    public static double scaleFor(int availableWidth, double interfaceScale) {
        return Math.min(interfaceScale, availableWidth / WIDTH);
    }

    /** What a part nobody simulates shows: the system as it is after a reset. */
    public static VisibleState sampleState() {
        return GameBoySystemFace.sample();
    }

    /** Paints the content, at the graphics' scale. */
    public static void paint(Graphics2D graphics, VisibleState state, ColorScheme scheme) {
        GameBoySystemState shown = state instanceof GameBoySystemState system ? system : GameBoySystemFace.sample();
        Graphics2D content = (Graphics2D) graphics.create();
        try {
            content.translate(MARGIN, MARGIN - GameBoySystemFace.TIMER_TOP);
            GameBoySystemFace.paintContent(content, shown, scheme);
        } finally {
            content.dispose();
        }
    }

    /**
     * The one-line summary of the state (for the accessible name): the raised flags, DIV, TIMA, TMA, TAC's rate and
     * the last access.
     */
    public static String summary(VisibleState state) {
        GameBoySystemState shown = state instanceof GameBoySystemState system ? system : GameBoySystemFace.sample();
        State registers = shown.registers();
        return Messages.format("gameBoySystem.inspector.state", GameBoySystemTexts.raisedFlags(registers.flags()),
                GameBoySystemTexts.byteText(registers.div()), GameBoySystemTexts.byteText(registers.tima()),
                GameBoySystemTexts.byteText(registers.tma()), GameBoySystemTexts.rate(registers.tac()),
                GameBoySystemTexts.access(registers.lastAccess()));
    }
}
