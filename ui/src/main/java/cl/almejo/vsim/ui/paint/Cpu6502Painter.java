package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.Cpu6502State;
import cl.almejo.vsim.core.component.standard.Cpu6502Types;
import cl.almejo.vsim.core.computer.w65c02.W65c02State;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.Map;
import java.util.Optional;

/**
 * The «CPU 6502 (W65C02S)» (drawing approved 2026-12-24): a body with its pins named as in the chip's datasheet and,
 * inside, upright whatever its turn, the face {@link Cpu6502Face} draws. A CPU a problem stopped has a red outline.
 */
public final class Cpu6502Painter implements CpuButtonsPainter {

    private static final IconDrawing ICON = ChipIcon.named("65", "02");

    @Override
    public Optional<IconDrawing> iconDrawing() {
        return Optional.of(ICON);
    }

    @Override
    public Optional<Rectangle2D> buttonsRow(ComponentType type, Map<String, Object> parameters, double faceWidth,
                                            double faceHeight) {
        return CpuButtonsFace.shown(type.resolveParameters(parameters))
                ? Optional.of(Cpu6502Face.buttonsRow(faceWidth)) : Optional.empty();
    }

    @Override
    public boolean stopped(VisibleState state) {
        return state instanceof Cpu6502State cpu
                && cpu.state().mode() == W65c02State.Mode.STOPPED_BY_PROBLEM;
    }

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme, CpuButtonsFace.Look look) {
        Map<String, Object> resolved = type.resolveParameters(parameters);
        Cpu6502State shown = state instanceof Cpu6502State cpu ? cpu : Cpu6502Face.sample();
        PartBody.paint(graphics, type, stopped(shown), scheme,
                face -> paintFace(face, Messages.componentName(type.id()), resolved, shown, scheme, look));
    }

    /** The face in the body's upright frame: the registers, the bus lines and the buttons as the properties say. */
    private static void paintFace(PartBody.Face face, String title, Map<String, Object> resolved, Cpu6502State shown,
                                  ColorScheme scheme, CpuButtonsFace.Look look) {
        double width = face.frame().width();
        boolean buttons = CpuButtonsFace.shown(resolved);
        Cpu6502Face.paint(face.graphics(), title, new Cpu6502Face.Frame(width, Cpu6502Types.showsRegisters(resolved),
                Cpu6502Types.showsBus(resolved), buttons), shown, scheme);
        if (buttons) {
            CpuButtonsFace.paint(face.graphics(), Cpu6502Face.buttonsRow(width), look, scheme);
        }
    }
}
