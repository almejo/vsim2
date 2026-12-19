package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.GamePadTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The control's drawing: each held button shows it by more than its colour, and the capture look says how to leave. */
class GamePadPainterTest {

    private static final int SCALE = 4;

    private final ComponentType bus = StandardComponentTypes.registry().require(StandardComponentTypes.GAME_PAD);
    private final ComponentType pins = bus.specializedFor(Map.of(GamePadTypes.OUTPUT, GamePadTypes.PINS));

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static BufferedImage draw(ComponentType type, long held, ColorScheme scheme, boolean playing) {
        int width = type.size().width() * 8 * SCALE;
        int height = type.size().height() * 8 * SCALE;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(scheme.background());
        graphics.fillRect(0, 0, width, height);
        graphics.scale(SCALE, SCALE);
        GamePadPainter gamePadPainter = new GamePadPainter();
        ComponentPainter painter = playing ? gamePadPainter::paintPlaying : gamePadPainter;
        painter.paint(graphics, type, Map.of(), new VisibleState.SwitchState(Value.of(8, held)), scheme);
        graphics.dispose();
        return image;
    }

    private static int changedAround(BufferedImage before, BufferedImage after, Point2D centre, int radius) {
        int changed = 0;
        for (int x = (int) ((centre.getX() - radius) * SCALE); x < (centre.getX() + radius) * SCALE; x++) {
            for (int y = (int) ((centre.getY() - radius) * SCALE); y < (centre.getY() + radius) * SCALE; y++) {
                changed += before.getRGB(x, y) == after.getRGB(x, y) ? 0 : 1;
            }
        }
        return changed;
    }

    @Test
    void theButtonAtAPointIsTheOneDrawnThere() {
        for (ComponentType type : List.of(bus, pins)) {
            GamePadLayout layout = GamePadLayout.of(type);
            for (int button = 0; button < 8; button++) {
                assertThat(layout.buttonAt(layout.centreOf(button))).hasValue(button);
            }
            assertThat(layout.buttonAt(new Point2D.Double(40, 8))).as("the title bar moves the part").isEmpty();
        }
    }

    @Test
    void aHeldButtonChangesItsOwnDrawingAndNoOther() {
        for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorSchemes.DARK)) {
            BufferedImage released = draw(bus, 0, scheme, false);
            GamePadLayout layout = GamePadLayout.of(bus);
            for (int button = 0; button < 8; button++) {
                BufferedImage held = draw(bus, 1L << button, scheme, false);
                for (int other = 0; other < 8; other++) {
                    int changed = changedAround(released, held, layout.centreOf(other), 2);
                    assertThat(changed > 0).as("held %d, looking at %d", button, other).isEqualTo(other == button);
                }
            }
        }
    }

    @Test
    void aHeldButtonIsToldByItsShapeToo() {
        GamePadLayout layout = GamePadLayout.of(bus);
        for (int button = 0; button < 8; button++) {
            assertThat(GamePadPainter.capOf(layout, button, true).getBounds2D().getY())
                    .as("a held button sinks").isGreaterThan(
                            GamePadPainter.capOf(layout, button, false).getBounds2D().getY());
        }
    }

    @Test
    void whilePlayingTheTitleBarIsInTheCaptureColour() {
        Color accent = ColorScheme.LIGHT.selection();
        int corner = 4 * SCALE;
        assertThat(draw(bus, 0, ColorScheme.LIGHT, true).getRGB(corner, 3 * SCALE)).isEqualTo(accent.getRGB());
        assertThat(draw(bus, 0, ColorScheme.LIGHT, false).getRGB(corner, 3 * SCALE)).isNotEqualTo(accent.getRGB());
    }

    @Test
    void theWordsOfPlayingFitTheTitleBarInBothLanguages() {
        Graphics2D graphics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
        FontMetrics metrics = graphics.getFontMetrics(
                PainterSupport.BASE_FONT.deriveFont(GamePadPainter.TITLE_TEXT_SIZE));
        for (Locale language : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(language);
            assertThat(metrics.stringWidth(Messages.text("gamePad.painter.playing")))
                    .isLessThanOrEqualTo((int) GamePadPainter.TITLE_TEXT_WIDTH);
            assertThat(metrics.stringWidth(Messages.componentName(StandardComponentTypes.GAME_PAD)))
                    .isLessThanOrEqualTo((int) GamePadPainter.TITLE_TEXT_WIDTH);
        }
    }
}
