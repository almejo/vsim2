package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;

import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Optional;

/**
 * One of the three faces of the «DMG-CPU» («Cara»): a block of its own size, upright, centred in the body whatever the
 * part's turn, with the name, the CPU buttons, the speaker and the volume and, under them, what that face shows. It
 * says where its controls are, in the block's pixels, so that they are clicked where they are drawn.
 */
interface DmgCpuForm {

    double TITLE_ROW = 7;
    float TITLE_SIZE = 11f;
    /** The row of the CPU buttons of «Con pestañas» and «Completa»: beside the speaker, under the name. */
    double CONTROLS_TOP = 20;
    double BUTTONS_WIDTH = 176;
    double BUTTONS_HEIGHT = 20;
    /** The block sits a little under the middle: the names of the top pins take the body's first line. */
    double PIN_NAMES_CLEARANCE = 3;

    /** The face of the value of «Cara». */
    static DmgCpuForm of(Object form) {
        if (DmgCpuTypes.FORM_FULL.equals(form)) {
            return new DmgCpuFullFace();
        }
        return DmgCpuTypes.FORM_COMPACT.equals(form) ? new DmgCpuCompactFace() : new DmgCpuFace();
    }

    double width();

    double height();

    /** How far under the body's middle the block sits: the names of the top pins take the body's first lines. */
    default double down() {
        return PIN_NAMES_CLEARANCE;
    }

    /** The row of the CPU buttons, in the block's pixels. */
    default Rectangle2D buttons() {
        return new Rectangle2D.Double(0, CONTROLS_TOP, BUTTONS_WIDTH, BUTTONS_HEIGHT);
    }

    /** How far the speaker, the bar and the number are moved from where the «Sonido» face draws them. */
    Point2D volumeShift();

    /** Paints what goes under the name and the controls; {@code open} is the open row of «Con pestañas». */
    void paintBody(Graphics2D graphics, DmgCpuState shown, DmgCpuBlock open, Listening listening, ColorScheme scheme);

    /** Where the block starts on a face of {@code faceWidth} × {@code faceHeight} pixels. */
    default Point2D origin(double faceWidth, double faceHeight) {
        return new Point2D.Double((faceWidth - width()) / 2, (faceHeight - height()) / 2 + down());
    }

    /** Paints the face in {@code frame}; {@code graphics} is upright, origin at its corner. */
    default void paint(Graphics2D graphics, String title, PartPinNames.FaceBox frame, DmgCpuState shown,
                       DmgCpuBlock open, Listening listening, ColorScheme scheme) {
        Graphics2D content = (Graphics2D) graphics.create();
        try {
            Point2D origin = origin(frame.width(), frame.height());
            content.translate(origin.getX(), origin.getY());
            PartPanels.text(content, title, width() / 2, TITLE_ROW, TITLE_SIZE, scheme.text(),
                    PainterSupport.ALIGN_CENTER, false);
            Graphics2D controls = (Graphics2D) content.create();
            controls.translate(volumeShift().getX(), volumeShift().getY());
            GameBoySoundFace.listeningControls(controls, listening, scheme);
            controls.dispose();
            paintBody(content, shown, open, listening, scheme);
        } finally {
            content.dispose();
        }
    }

    /** The speaker, a step of the volume or, where the face has it, the «Sonido continuo» switch. */
    default Optional<GameBoySoundFace.Control> soundControlAt(Point2D inContent, DmgCpuBlock open) {
        return GameBoySoundFace.speakerOrStepAt(new Point2D.Double(inContent.getX() - volumeShift().getX(),
                inContent.getY() - volumeShift().getY()));
    }

    /** The row a click opens: only «Con pestañas» has rows. */
    default Optional<DmgCpuBlock> rowAt(Point2D inContent) {
        return Optional.empty();
    }

    /** The summary a click shows in Propiedades: only «Compacta» has them. */
    default Optional<DmgCpuBlock> summaryAt(Point2D inContent) {
        return Optional.empty();
    }

    /**
     * The «Sonido continuo» switch of a sound block {@code width} pixels across whose top left corner is at
     * {@code corner} of the face, when {@code inContent} is on it.
     */
    static Optional<GameBoySoundFace.Control> switchAt(Point2D inContent, Point2D corner, double width) {
        Point2D inBlock = new Point2D.Double(inContent.getX() - corner.getX(), inContent.getY() - corner.getY());
        return GameBoySoundFace.blockSwitch(width).contains(inBlock)
                ? Optional.of(GameBoySoundFace.Control.CONTINUOUS) : Optional.empty();
    }
}
