package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySoundState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySound;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundFrame;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Dimension;
import java.awt.Graphics2D;

/**
 * What Propiedades draws of a «Sonido Game Boy»: the four channels' rows and the whole part's, the very scopes the
 * part draws, without the chip around them (no body, no pins, no title). Colours come from the scheme each time they
 * are asked for, never kept.
 */
public final class GameBoySoundInspectorFace {

    /** The air around the content, so the frames are never cut. */
    private static final double MARGIN = 2;
    private static final double WIDTH = GameBoySoundFace.CONTENT_WIDTH + 2 * MARGIN;
    private static final double HEIGHT = GameBoySoundFace.CONTENT_BOTTOM - GameBoySoundFace.FIRST_CHANNEL_TOP
            + 2 * MARGIN;

    private GameBoySoundInspectorFace() {
    }

    /** The face's size in pixels at scale 1: the content and a little air around it. */
    public static Dimension size() {
        return new Dimension((int) Math.ceil(WIDTH), (int) Math.ceil(HEIGHT));
    }

    /** What a part nobody simulates shows: the chip as it is after a reset. */
    public static VisibleState sampleState() {
        return GameBoySoundFace.sample();
    }

    /** Paints the content for a part listened to as {@code listening}, at the graphics' scale. */
    public static void paint(Graphics2D graphics, VisibleState state, Listening listening, ColorScheme scheme) {
        GameBoySoundState shown = state instanceof GameBoySoundState sound ? sound : GameBoySoundFace.sample();
        Graphics2D content = (Graphics2D) graphics.create();
        try {
            content.translate(MARGIN, MARGIN - GameBoySoundFace.FIRST_CHANNEL_TOP);
            GameBoySoundFace.paintContent(content, shown, listening, scheme);
        } finally {
            content.dispose();
        }
    }

    /** The one-line summary of the state (for the accessible name): on or off, the step and each channel's note. */
    public static String summary(VisibleState state) {
        GameBoySoundState shown = state instanceof GameBoySoundState sound ? sound : GameBoySoundFace.sample();
        GameBoySound.State sound = shown.sound();
        StringBuilder notes = new StringBuilder();
        for (int channel = 0; channel < GameBoySoundFrame.CHANNELS; channel++) {
            notes.append(channel == 0 ? "" : ", ").append(channel + 1).append(' ')
                    .append(GameBoySoundTexts.note(sound, channel));
        }
        return Messages.format("gameBoySound.inspector.state", GameBoySoundTexts.power(sound),
                GameBoySoundTexts.step(sound), notes.toString());
    }
}
