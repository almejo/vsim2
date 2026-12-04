package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.SequentialTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** The letters of a flip-flop with «CLR y PRE» never touch each other, the clock triangle or the body's edge. */
class FlipFlopLabelsTest {

    static Stream<Object[]> kindsAndZooms() {
        return SequentialTypes.FLIP_FLOPS.stream()
                .flatMap(typeId -> Stream.of(1.0, 3.0).map(zoom -> new Object[]{typeId, zoom}));
    }

    @ParameterizedTest
    @MethodSource("kindsAndZooms")
    void noLetterTouchesAnotherOrTheClockTriangle(String typeId, double zoom) {
        ComponentType type = StandardComponentTypes.registry().require(typeId)
                .specializedFor(Map.of(StandardComponentTypes.CLEAR_AND_PRESET, true));
        Graphics2D graphics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
        graphics.scale(zoom, zoom);
        List<FlipFlopPainter.Label> labels = FlipFlopPainter.labels(graphics, type);
        PinSpec clock = type.pins().stream().filter(pin -> pin.name().equals("clock")).findFirst().orElseThrow();
        Path2D clockMark = FlipFlopPainter.clockMark(clock.position().x() * PainterSupport.UNIT);
        Rectangle2D body = FlipFlopPainter.bodyBox();
        for (int first = 0; first < labels.size(); first++) {
            Rectangle2D firstBox = FlipFlopPainter.boxOf(graphics, labels.get(first));
            assertThat(clockMark.intersects(firstBox)).as("%s vs clock", labels.get(first).text()).isFalse();
            if (labels.get(first).pinName().equals("clr") || labels.get(first).pinName().equals("pre")) {
                assertThat(firstBox.intersects(body)).as("%s inside the body", labels.get(first).text()).isFalse();
            }
            for (int second = first + 1; second < labels.size(); second++) {
                Rectangle2D secondBox = FlipFlopPainter.boxOf(graphics, labels.get(second));
                assertThat(firstBox.intersects(secondBox))
                        .as("%s vs %s", labels.get(first).text(), labels.get(second).text()).isFalse();
            }
        }
        graphics.dispose();
    }
}
