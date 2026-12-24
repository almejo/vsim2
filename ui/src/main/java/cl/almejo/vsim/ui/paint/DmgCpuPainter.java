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
 * The «DMG-CPU» (spec 2026-12-23-dmg-cpu §6): a body with its pins named and, inside, the face {@link DmgCpuFace}
 * draws, with the CPU buttons, the listening controls and a row per block that a click opens. A part with a problem
 * that the loose parts would outline in red (a stopped core, an input the system or the sound cannot read) has the red
 * outline. «Completa» and «Compacta» are still a plain box.
 */
public final class DmgCpuPainter implements CpuButtonsPainter, SoundControlsPainter, FaceChoicePainter {

    /**
     * The unit «pantalla» goes by, above D (unit 5). Turned a quarter it is read along the edge, where unit 3 would
     * put its start outside the body.
     */
    private static final int SCREEN_GROUP_ROW = 3;
    private static final int SIDEWAYS_SCREEN_GROUP_ROW = 4;
    private static final String ICON_NAME = "DMG";

    private final ComponentPainter plain = new GenericBoxPainter();

    @Override
    public Optional<IconDrawing> iconDrawing() {
        return Optional.of(ChipIcon.named(ICON_NAME));
    }

    private static boolean withTabs(ComponentType type, Map<String, Object> parameters) {
        return DmgCpuTypes.FORM_TABS.equals(type.resolveParameters(parameters).get(DmgCpuTypes.FORM));
    }

    @Override
    public Optional<Rectangle2D> buttonsRow(ComponentType type, Map<String, Object> parameters, double faceWidth,
                                            double faceHeight) {
        return withTabs(type, parameters) && CpuButtonsFace.shown(type.resolveParameters(parameters))
                ? Optional.of(DmgCpuFace.buttonsRow(faceWidth, faceHeight)) : Optional.empty();
    }

    @Override
    public boolean stopped(VisibleState state) {
        return state instanceof DmgCpuState chip && chip.core().state().problem() != null;
    }

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme, CpuButtonsFace.Look look) {
        if (!withTabs(type, parameters)) {
            plain.paint(graphics, type, parameters, state, scheme);
            return;
        }
        DmgCpuState shown = state instanceof DmgCpuState chip ? chip : DmgCpuFace.sample();
        PartBody.paint(graphics, type, DmgCpuFace.hasProblem(shown), scheme,
                face -> paintFace(face, type, parameters, shown, scheme, look));
    }

    private void paintFace(PartBody.Face face, ComponentType type, Map<String, Object> parameters, DmgCpuState shown,
                           ColorScheme scheme, CpuButtonsFace.Look look) {
        Map<String, Object> resolved = type.resolveParameters(parameters);
        DmgCpuFace.paint(face.graphics(), Messages.componentName(type.id()), face.frame(), shown,
                DmgCpuFace.Block.of(resolved.get(DmgCpuTypes.OPEN_BLOCK)), Listening.of(parameters), scheme);
        buttonsRow(type, resolved, face.frame().width(), face.frame().height())
                .ifPresent(row -> CpuButtonsFace.paint(face.graphics(), row, look, scheme));
        ScreenPinsName.paint(face, type, face.sideways() ? SIDEWAYS_SCREEN_GROUP_ROW : SCREEN_GROUP_ROW, scheme);
    }

    /** {@code bodyPixels} in the pixels of the face's content block. */
    private static Point2D inContent(ComponentType type, Orientation orientation, Point2D bodyPixels) {
        UprightFace face = UprightFace.of(type, orientation);
        Point2D origin = DmgCpuFace.origin(face.width(), face.height());
        return face.toContent(bodyPixels, AffineTransform.getTranslateInstance(origin.getX(), origin.getY()));
    }

    @Override
    public Optional<GameBoySoundFace.Control> soundControlAt(ComponentType type, Map<String, Object> parameters,
                                                             Orientation orientation, Point2D bodyPixels) {
        if (!withTabs(type, parameters)) {
            return Optional.empty();
        }
        Object open = type.resolveParameters(parameters).get(DmgCpuTypes.OPEN_BLOCK);
        return DmgCpuFace.soundControlAt(inContent(type, orientation, bodyPixels), DmgCpuFace.Block.of(open));
    }

    @Override
    public Optional<Choice> choiceAt(ComponentType type, Map<String, Object> parameters, Orientation orientation,
                                     Point2D bodyPixels) {
        if (!withTabs(type, parameters)) {
            return Optional.empty();
        }
        return DmgCpuFace.rowAt(inContent(type, orientation, bodyPixels))
                .map(block -> new Choice(DmgCpuTypes.OPEN_BLOCK, block.value()));
    }
}
