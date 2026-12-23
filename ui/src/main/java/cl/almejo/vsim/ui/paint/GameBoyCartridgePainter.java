package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Graphics2D;
import java.util.Map;

/**
 * The «Cartucho Game Boy» (mockup 2026-12-23): an upright cartridge with its own outline, and its pins out of the
 * bottom edge named like the other Game Boy parts'.
 */
public final class GameBoyCartridgePainter implements ComponentPainter {

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme) {
        GameBoyPartBody.paint(graphics, type, false, scheme, GameBoyCartridgeShape::outline, face ->
                GameBoyCorePanels.text(face.graphics(), Messages.componentName(type.id()), face.frame().width() / 2,
                        face.frame().height() / 2, GameBoyCorePanels.VALUE_SIZE, scheme.text(),
                        PainterSupport.ALIGN_CENTER, false));
    }
}
