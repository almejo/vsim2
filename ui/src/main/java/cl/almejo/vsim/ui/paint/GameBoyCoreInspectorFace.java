package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.ui.gameboy.GameBoyCoreTexts;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;

/**
 * The face of the «Núcleo Game Boy (SM83)» for «Propiedades»: the very panels the part draws (so what the inspector
 * shows is what the part shows) without the body and the pins, always in full, and the colours they use, so the legend
 * can explain each one. Colours come from the scheme each time they are asked for, never kept.
 */
public final class GameBoyCoreInspectorFace {

    /** What a colour of the face means; each has a line in the inspector's legend. */
    public enum Meaning {
        CHANGED, READ, WRITE, FLAG, STOPPED
    }

    private GameBoyCoreInspectorFace() {
    }

    /** The colour the face uses for {@code meaning} in {@code scheme}. */
    public static Color color(Meaning meaning, ColorScheme scheme) {
        return switch (meaning) {
            case CHANGED -> GameBoyCorePanels.lit(scheme);
            case READ -> GameBoyCorePanels.read(scheme);
            case WRITE -> GameBoyCorePanels.write(scheme);
            case FLAG -> scheme.wireOne();
            case STOPPED -> GameBoyCorePanels.stopped(scheme);
        };
    }

    /** The face's size in pixels at scale 1: the part's full body. */
    public static Dimension size() {
        return new Dimension((int) GameBoyCoreFace.BODY_WIDTH, (int) GameBoyCoreFace.FULL_HEIGHT);
    }

    /** Paints the full face with {@code title} on top, at the graphics' scale, the bus lines always shown. */
    public static void paint(Graphics2D graphics, String title, VisibleState state, ColorScheme scheme) {
        GameBoyCoreState shown = state instanceof GameBoyCoreState core ? core : GameBoyCoreFace.sample();
        GameBoyCoreFace.paint(graphics, title, new GameBoyCoreFace.Frame(GameBoyCoreFace.BODY_WIDTH,
                GameBoyCoreFace.FULL_HEIGHT, true, true), shown, scheme);
    }

    /**
     * The one-line summary of the state (for the accessible name): the instruction and what the bus does, or, when the
     * core stopped, that it did and why (it read nothing, so no byte is said).
     */
    public static String summary(VisibleState state) {
        GameBoyCoreState shown = state instanceof GameBoyCoreState core ? core : GameBoyCoreFace.sample();
        if (shown.state().problem() != null) {
            return Messages.text("gameBoyCore.face.stopped") + ", " + GameBoyCoreTexts.reason(shown.state().problem());
        }
        return GameBoyCoreFace.nameOf(shown.state()) + ", " + GameBoyCoreFace.busText(shown);
    }
}
