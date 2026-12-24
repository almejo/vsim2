package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.RiscvCoreState;
import cl.almejo.vsim.core.component.standard.RiscvCoreTypes;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.Map;
import java.util.Optional;

/**
 * The «CPU RISC-V (RV32IMAC)» (mockup approved 2026-12-23): a body with its pins named with their width (the clock
 * with its triangle) and, inside, the face {@link RiscvCoreFace} draws, upright whatever the part's turn. A stopped
 * processor has a red outline. With «Mostrar botones» it has the CPU buttons ({@link CpuButtonsFace}).
 */
public final class RiscvCorePainter implements CpuButtonsPainter {

    private static final IconDrawing ICON = ChipIcon.named("RV", "32");

    @Override
    public Optional<IconDrawing> iconDrawing() {
        return Optional.of(ICON);
    }

    @Override
    public Optional<Rectangle2D> buttonsRow(ComponentType type, Map<String, Object> parameters, double faceWidth,
                                            double faceHeight) {
        return CpuButtonsFace.shown(type.resolveParameters(parameters))
                ? Optional.of(RiscvCoreFace.buttonsRow(faceWidth)) : Optional.empty();
    }

    @Override
    public boolean stopped(VisibleState state) {
        return state instanceof RiscvCoreState core && core.state().problem().isPresent();
    }

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme, CpuButtonsFace.Look look) {
        Map<String, Object> resolved = type.resolveParameters(parameters);
        RiscvCoreState shown = state instanceof RiscvCoreState core ? core : RiscvCoreFace.sample();
        PartBody.paint(graphics, type, shown.state().problem().isPresent(), scheme,
                face -> paintFace(face, type, resolved, shown, scheme, look));
    }

    private void paintFace(PartBody.Face face, ComponentType type, Map<String, Object> resolved, RiscvCoreState shown,
                           ColorScheme scheme, CpuButtonsFace.Look look) {
        RiscvCoreFace.Frame frame = new RiscvCoreFace.Frame(face.frame().width(), face.frame().height(),
                RiscvCoreTypes.showsRegisters(resolved), !Boolean.FALSE.equals(resolved.get(RiscvCoreTypes.SHOW_BUS)),
                CpuButtonsFace.shown(resolved));
        RiscvCoreFace.paint(face.graphics(), Messages.componentName(type.id()), frame, shown, scheme);
        buttonsRow(type, resolved, frame.width(), frame.height())
                .ifPresent(row -> CpuButtonsFace.paint(face.graphics(), row, look, scheme));
    }
}
