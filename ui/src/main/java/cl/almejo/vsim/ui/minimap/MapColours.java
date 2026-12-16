package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterSupport;
import cl.almejo.vsim.ui.theme.ReadableColors;

import java.awt.Color;
import java.util.Objects;

/**
 * The colours one map is drawn with, taken from the board's {@link ColorScheme} at paint time ({@link #of}) and never
 * kept elsewhere: {@link MapPicture} compares them with the ones its cached image was built with and rebuilds when a
 * theme or scheme change makes them differ. No signal colours: the map does not change while the circuit runs.
 */
public record MapColours(Color background, Color frameFill, Color frameOutline, Color frameTitle, Color wire,
                         Color part, Color note, Color viewBox, Color problem) {

    /* How strongly the soft layers show over the background: a frame's fill, a wire, a note (spec §2 «faint»). */
    private static final int FRAME_FILL_ALPHA = 40;
    private static final int WIRE_ALPHA = 120;
    private static final int NOTE_ALPHA = 70;

    public MapColours {
        Objects.requireNonNull(background, "background");
        Objects.requireNonNull(frameFill, "frameFill");
        Objects.requireNonNull(frameOutline, "frameOutline");
        Objects.requireNonNull(frameTitle, "frameTitle");
        Objects.requireNonNull(wire, "wire");
        Objects.requireNonNull(part, "part");
        Objects.requireNonNull(note, "note");
        Objects.requireNonNull(viewBox, "viewBox");
        Objects.requireNonNull(problem, "problem");
    }

    /**
     * The map's colours on {@code scheme}'s board: parts in the outline colour, wires and notes as its fainter shades,
     * frames with their border and title, the view box in the selection colour and problems in the error red.
     */
    public static MapColours of(ColorScheme scheme) {
        Color board = scheme.background();
        Color outline = scheme.componentStroke();
        return new MapColours(board, fainter(scheme.frameBorder(), FRAME_FILL_ALPHA, board),
                ReadableColors.over(scheme.frameBorder(), board), scheme.frameTitle(),
                fainter(outline, WIRE_ALPHA, board), outline, fainter(outline, NOTE_ALPHA, board), scheme.selection(),
                scheme.wireConflict());
    }

    /**
     * {@code colour} at {@code alpha} already mixed into the opaque {@code board}: the picture draws only opaque
     * colours, because Java2D blends every translucent line through a slow path (3 000 wires took 15 ms instead of
     * under 3).
     */
    static Color fainter(Color colour, int alpha, Color board) {
        return ReadableColors.over(PainterSupport.withAlpha(colour, alpha), board);
    }
}
