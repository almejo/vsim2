package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoySoundMixer.Listening;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Map;
import java.util.Optional;

/**
 * The «DMG-CPU» (spec 2026-12-23-dmg-cpu §6): a body with its pins named and, inside, the face «Cara» asks for
 * ({@link DmgCpuForm}), with the CPU buttons and the listening controls. A part with a problem that the loose parts
 * would outline in red (a stopped core, an input the system or the sound cannot read) has the red outline.
 */
public final class DmgCpuPainter implements CpuButtonsPainter, SoundControlsPainter, FaceChoicePainter {

    /**
     * The unit «pantalla» goes by, above D (unit 5). Turned a quarter it is read along the edge and ends over D: from
     * a unit nearer the corner it would reach the body's outline.
     */
    private static final int SCREEN_GROUP_ROW = 3;
    private static final int SIDEWAYS_SCREEN_GROUP_ROW = 5;
    private static final String ICON_NAME = "DMG";

    @Override
    public Optional<IconDrawing> iconDrawing() {
        return Optional.of(ChipIcon.named(ICON_NAME));
    }

    private static DmgCpuForm form(ComponentType type, Map<String, Object> parameters) {
        return DmgCpuForm.of(type.resolveParameters(parameters).get(DmgCpuTypes.FORM));
    }

    private static DmgCpuBlock openBlock(ComponentType type, Map<String, Object> parameters) {
        return DmgCpuBlock.of(type.resolveParameters(parameters).get(DmgCpuTypes.OPEN_BLOCK));
    }

    @Override
    public Optional<Rectangle2D> buttonsRow(ComponentType type, Map<String, Object> parameters, double faceWidth,
                                            double faceHeight) {
        if (!CpuButtonsFace.shown(type.resolveParameters(parameters))) {
            return Optional.empty();
        }
        DmgCpuForm form = form(type, parameters);
        Point2D origin = form.origin(faceWidth, faceHeight);
        Rectangle2D buttons = form.buttons();
        return Optional.of(new Rectangle2D.Double(origin.getX() + buttons.getX(), origin.getY() + buttons.getY(),
                buttons.getWidth(), buttons.getHeight()));
    }

    @Override
    public boolean stopped(VisibleState state) {
        return state instanceof DmgCpuState chip && chip.core().state().problem() != null;
    }

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme, CpuButtonsFace.Look look) {
        DmgCpuState shown = state instanceof DmgCpuState chip ? chip : DmgCpuFace.sample();
        PartBody.paint(graphics, type, DmgCpuFace.hasProblem(shown), scheme,
                face -> paintFace(face, type, parameters, shown, scheme, look));
    }

    private void paintFace(PartBody.Face face, ComponentType type, Map<String, Object> parameters, DmgCpuState shown,
                           ColorScheme scheme, CpuButtonsFace.Look look) {
        form(type, parameters).paint(face.graphics(), Messages.componentName(type.id()), face.frame(), shown,
                openBlock(type, parameters), Listening.of(parameters), scheme);
        buttonsRow(type, parameters, face.frame().width(), face.frame().height())
                .ifPresent(row -> CpuButtonsFace.paint(face.graphics(), row, look, scheme));
        ScreenPinsName.paint(face, type, face.sideways() ? SIDEWAYS_SCREEN_GROUP_ROW : SCREEN_GROUP_ROW, scheme);
    }

    /** {@code bodyPixels} in the pixels of the block of {@code form}. */
    private static Point2D inContent(DmgCpuForm form, ComponentType type, Orientation orientation,
                                     Point2D bodyPixels) {
        UprightFace face = UprightFace.of(type, orientation);
        Point2D origin = form.origin(face.width(), face.height());
        return face.toContent(bodyPixels, AffineTransform.getTranslateInstance(origin.getX(), origin.getY()));
    }

    @Override
    public Optional<GameBoySoundFace.Control> soundControlAt(ComponentType type, Map<String, Object> parameters,
                                                             Orientation orientation, Point2D bodyPixels) {
        DmgCpuForm form = form(type, parameters);
        return form.soundControlAt(inContent(form, type, orientation, bodyPixels), openBlock(type, parameters));
    }

    @Override
    public Optional<Choice> choiceAt(ComponentType type, Map<String, Object> parameters, Orientation orientation,
                                     Point2D bodyPixels) {
        DmgCpuForm form = form(type, parameters);
        return form.rowAt(inContent(form, type, orientation, bodyPixels))
                .map(block -> new Choice(DmgCpuTypes.OPEN_BLOCK, block.value()));
    }

    @Override
    public Optional<String> propertiesSectionAt(ComponentType type, Map<String, Object> parameters,
                                                Orientation orientation, Point2D bodyPixels) {
        DmgCpuForm form = form(type, parameters);
        return form.summaryAt(inContent(form, type, orientation, bodyPixels)).map(DmgCpuBlock::value);
    }
}
