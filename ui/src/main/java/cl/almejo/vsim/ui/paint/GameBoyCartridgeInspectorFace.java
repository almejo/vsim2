package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCartridgeState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge.Shown;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.geom.RoundRectangle2D;

/**
 * What Propiedades draws of a «Cartucho Game Boy»: the label's contents, the very lines the part draws, without the
 * cartridge around them; and the colours they use, so the legend can explain each one. Colours come from the scheme
 * each time they are asked for, never kept.
 */
public final class GameBoyCartridgeInspectorFace {

    /** What a colour of the face means; each has a line in the inspector's legend. */
    public enum Meaning {
        BANK, WRITE, FILE, PROBLEM
    }

    private static final double MARGIN = 2;
    private static final double ARC = 8;
    private static final double WIDTH = GameBoyCartridgeFace.CONTENT_WIDTH + 2 * MARGIN;
    private static final double HEIGHT = GameBoyCartridgeFace.CONTENT_HEIGHT + 2 * MARGIN;

    private GameBoyCartridgeInspectorFace() {
    }

    /** The colour the face uses for {@code meaning} in {@code scheme}. */
    public static Color color(Meaning meaning, ColorScheme scheme) {
        return switch (meaning) {
            case BANK -> GameBoyCorePanels.lit(scheme);
            case WRITE -> GameBoyCorePanels.write(scheme);
            case FILE -> GameBoyCorePanels.read(scheme);
            case PROBLEM -> GameBoyCorePanels.stopped(scheme);
        };
    }

    /** The face's size in pixels at scale 1: the content and a little air around it. */
    public static Dimension size() {
        return new Dimension((int) Math.ceil(WIDTH), (int) Math.ceil(HEIGHT));
    }

    /** What a part nobody simulates shows: an empty cartridge. */
    public static VisibleState sampleState() {
        return GameBoyCartridgeFace.sample();
    }

    /** Paints the content in a quiet frame, at the graphics' scale; {@code fileName} is the linked file's name. */
    public static void paint(Graphics2D graphics, VisibleState state, String fileName, ColorScheme scheme) {
        GameBoyCartridgeState shown = stateOf(state);
        Graphics2D content = (Graphics2D) graphics.create();
        try {
            content.translate(MARGIN, MARGIN);
            content.setColor(PainterSupport.withAlpha(scheme.text(), 20));
            content.fill(new RoundRectangle2D.Double(0, 0, GameBoyCartridgeFace.CONTENT_WIDTH,
                    GameBoyCartridgeFace.CONTENT_HEIGHT, ARC, ARC));
            GameBoyCartridgeFace.paintContent(content, shown, Messages.text("gameBoyCartridge.inspector.noTitle"),
                    fileName, scheme);
        } finally {
            content.dispose();
        }
    }

    private static GameBoyCartridgeState stateOf(VisibleState state) {
        return state instanceof GameBoyCartridgeState cartridge ? cartridge : GameBoyCartridgeFace.sample();
    }

    /** The shown banks of {@code state}, or those of an empty cartridge. */
    public static Shown shownOf(VisibleState state) {
        return stateOf(state).shown();
    }

    /**
     * The one-line summary of the state (for the accessible name): the title, the controller and sizes, the banks, the
     * RAM, the last write and the file.
     */
    public static String summary(VisibleState state, String fileName) {
        Shown shown = shownOf(state);
        return Messages.format("gameBoyCartridge.inspector.state",
                GameBoyCartridgeTexts.title(shown, Messages.text("gameBoyCartridge.inspector.noTitle")),
                GameBoyCartridgeTexts.summary(shown), GameBoyCartridgeTexts.bank(shown, shown.switchableRomBank()),
                GameBoyCartridgeTexts.ram(shown), GameBoyCartridgeTexts.lastWrite(shown.registers()),
                GameBoyCartridgeTexts.fileLine(fileName));
    }
}
