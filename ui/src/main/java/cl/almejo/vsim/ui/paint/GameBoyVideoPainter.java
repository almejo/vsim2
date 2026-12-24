package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyVideoPartState;
import cl.almejo.vsim.core.component.standard.GameBoyVideoTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideo;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoEvent;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Graphics2D;
import java.util.Map;
import java.util.Optional;

/**
 * The «Video Game Boy» (mockup 2026-12-21): a body with its title, the pins named with their width (the clock with
 * its triangle, «pantalla» over the screen's pins) and, centred inside, the face {@link GameBoyVideoFace} draws.
 * Whatever its turn, the title and the face read upright; turned a quarter, the names of the side pins go along the
 * top and bottom edges.
 */
public final class GameBoyVideoPainter implements ComponentPainter {

    private static final double TITLE_ROW = 13;
    /** A part turned a quarter has its pins' names along the top: the title goes under them. */
    private static final double STACKED_TITLE_ROW = GameBoyCoreFace.LABEL_STRIP + 8;
    private static final float TITLE_SIZE = 11f;
    /** Where the face sits below the title's row. */
    private static final double FACE_BELOW_TITLE = 14;
    /** What the palette and a part nobody simulates show: the video as it starts. */
    static final GameBoyVideoPartState SAMPLE = new GameBoyVideoPartState(GameBoyVideoEvent.NONE, 0,
            new GameBoyVideo().state());

    @Override
    public Optional<IconDrawing> iconDrawing() {
        return Optional.of(GameBoyIcons.VIDEO);
    }

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme) {
        GameBoyVideoPartState shown = state instanceof GameBoyVideoPartState video ? video : SAMPLE;
        PartBody.paint(graphics, type, false, scheme, face -> paintFace(face, type, shown, scheme));
    }

    /** The title, the face centred under it and «pantalla» over the screen's pins, in the body's upright frame. */
    private static void paintFace(PartBody.Face face, ComponentType type, GameBoyVideoPartState shown,
                                  ColorScheme scheme) {
        double frameWidth = face.frame().width();
        double titleRow = face.sideways() ? STACKED_TITLE_ROW : TITLE_ROW;
        PartPanels.text(face.graphics(), Messages.componentName(type.id()), frameWidth / 2, titleRow,
                TITLE_SIZE, scheme.text(), PainterSupport.ALIGN_CENTER, false);
        Graphics2D content = (Graphics2D) face.graphics().create();
        content.translate((frameWidth - GameBoyVideoFace.WIDTH) / 2, titleRow + FACE_BELOW_TITLE);
        GameBoyVideoFace.paint(content, shown, scheme);
        content.dispose();
        ScreenPinsName.paint(face, type, GameBoyVideoTypes.SCREEN_GROUP_ROW, scheme);
    }
}
