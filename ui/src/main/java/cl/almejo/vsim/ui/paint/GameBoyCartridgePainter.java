package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCartridgeState;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Map;
import java.util.Optional;

/**
 * The «Cartucho Game Boy» (mockup 2026-12-23): an upright cartridge with its own outline, a band of grip ridges, a big
 * label holding {@link GameBoyCartridgeFace}'s contents, an embossed arrow under it pointing down, and its pins out of
 * the bottom edge named like the other Game Boy parts'. A part with an input it cannot read has a red outline.
 */
public final class GameBoyCartridgePainter implements ComponentPainter {

    private static final BasicStroke RIDGE = new BasicStroke(2f);
    private static final BasicStroke LABEL_LINE = new BasicStroke(1.2f);
    private static final BasicStroke ARROW_LINE = new BasicStroke(2f);
    private static final double RIDGE_INSET = 10;

    @Override
    public Optional<IconDrawing> iconDrawing() {
        return Optional.of(GameBoyIcons.CARTRIDGE);
    }

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme) {
        GameBoyCartridgeState shown = state instanceof GameBoyCartridgeState cartridge ? cartridge
                : GameBoyCartridgeFace.sample();
        String fileName = GameBoyCartridgeTexts.fileName(parameters);
        boolean problem = !GameBoyCartridgeTexts.notes(shown).isEmpty();
        GameBoyPartBody.paint(graphics, type, problem, scheme, GameBoyCartridgeShape::outline, face ->
                paintFace(face, Messages.componentName(type.id()), shown, fileName, scheme));
    }

    private static void paintFace(GameBoyPartBody.Face face, String title, GameBoyCartridgeState shown,
                                  String fileName, ColorScheme scheme) {
        double width = face.frame().width();
        double height = face.frame().height();
        relief(face.graphics(), width, height, scheme);
        Graphics2D content = (Graphics2D) face.graphics().create();
        try {
            RoundRectangle2D label = GameBoyCartridgeShape.label(width, height);
            content.translate(label.getX() + (label.getWidth() - GameBoyCartridgeFace.CONTENT_WIDTH) / 2,
                    label.getY() + (label.getHeight() - GameBoyCartridgeFace.CONTENT_HEIGHT) / 2);
            GameBoyCartridgeFace.paintContent(content, shown, title, fileName, scheme);
        } finally {
            content.dispose();
        }
    }

    /** The grip band with its ridges, the label's recess and the arrow, in the scheme's quiet lines. */
    private static void relief(Graphics2D graphics, double width, double height, ColorScheme scheme) {
        graphics.setColor(GameBoyCorePanels.dim(scheme));
        graphics.setStroke(LABEL_LINE);
        graphics.draw(GameBoyCartridgeShape.gripBand(width));
        graphics.draw(GameBoyCartridgeShape.label(width, height));
        graphics.setStroke(RIDGE);
        double side = GameBoyCartridgeShape.gripBand(width).getX();
        for (int index = 0; index < GameBoyCartridgeShape.RIDGES; index++) {
            double y = GameBoyCartridgeShape.ridgeY(index);
            graphics.draw(new Line2D.Double(side + RIDGE_INSET, y, width - side - RIDGE_INSET, y));
        }
        double[] arrow = GameBoyCartridgeShape.arrow(width, height);
        Path2D.Double triangle = new Path2D.Double();
        triangle.moveTo(arrow[0], arrow[1]);
        triangle.lineTo(arrow[2], arrow[3]);
        triangle.lineTo(arrow[4], arrow[5]);
        triangle.closePath();
        graphics.setStroke(ARROW_LINE);
        graphics.draw(triangle);
    }
}
