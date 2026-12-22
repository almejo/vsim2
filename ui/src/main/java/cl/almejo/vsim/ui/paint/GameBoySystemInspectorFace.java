package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem.State;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;

/**
 * The face of the «Sistema Game Boy» for «Propiedades»: the very panels the part draws (so what the inspector shows
 * is what the part shows) without the body and the pins, and the colours they use, so the legend can explain each
 * one. Colours come from the scheme each time they are asked for, never kept.
 */
public final class GameBoySystemInspectorFace {

    /** What a colour of the face means; each has a line in the inspector's legend. */
    public enum Meaning {
        FLAG, ACKNOWLEDGED, READ, WRITE, PROBLEM
    }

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

    /** The face's size in pixels at scale 1: the part's body. */
    public static Dimension size() {
        return new Dimension((int) GameBoySystemFace.BODY_WIDTH, (int) GameBoySystemFace.BODY_HEIGHT);
    }

    /**
     * How much the face is scaled in a panel {@code availableWidth} pixels wide when the interface is at
     * {@code interfaceScale} (1 at 100 %): the interface's own scale, or less when the panel is too narrow for the
     * whole face, so that it is never cut.
     */
    public static double scaleFor(int availableWidth, double interfaceScale) {
        return Math.min(interfaceScale, availableWidth / GameBoySystemFace.BODY_WIDTH);
    }

    /** What a part nobody simulates shows: the system as it is after a reset. */
    public static VisibleState sampleState() {
        return GameBoySystemFace.sample();
    }

    /** Paints the face with {@code title} on top, at the graphics' scale. */
    public static void paint(Graphics2D graphics, String title, VisibleState state, ColorScheme scheme) {
        GameBoySystemState shown = state instanceof GameBoySystemState system ? system : GameBoySystemFace.sample();
        GameBoySystemFace.paint(graphics, title, new GameBoySystemFace.Frame(GameBoySystemFace.BODY_WIDTH,
                GameBoySystemFace.BODY_HEIGHT), shown, scheme);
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
