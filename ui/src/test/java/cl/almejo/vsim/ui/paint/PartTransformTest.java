package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import org.junit.jupiter.api.Test;

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PartTransformTest {

    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    private static final double TOLERANCE = 1e-9;
    private static final double ZOOM = 1.75;
    private final ComponentType adder = StandardComponentTypes.registry().require(StandardComponentTypes.ADDER);

    private Component adder(Orientation orientation) {
        return adder.newComponent(new ElementId("sum"), new GridPoint(5, 7), orientation, Map.of(), "");
    }

    @Test
    void everyPinIsDrawnWhereTheCorePlacesIt() {
        for (Orientation orientation : Orientation.all()) {
            Component component = adder(orientation);
            AffineTransform placement = PartTransform.placement(adder, component);
            for (int pinIndex = 0; pinIndex < adder.pinCount(); pinIndex++) {
                GridPoint local = adder.pin(pinIndex).position();
                Point2D drawn = placement.transform(new Point2D.Double(local.x() * UNIT, local.y() * UNIT), null);
                GridPoint expected = adder.pinLocation(component, pinIndex);
                assertThat(drawn.getX()).as("%s pin %s", orientation, pinIndex)
                        .isCloseTo(expected.x() * UNIT, within(TOLERANCE));
                assertThat(drawn.getY()).as("%s pin %s", orientation, pinIndex)
                        .isCloseTo(expected.y() * UNIT, within(TOLERANCE));
            }
        }
    }

    @Test
    void toLocalUndoesThePlacement() {
        Point2D local = new Point2D.Double(3.5, 11.25);
        for (Orientation orientation : Orientation.all()) {
            Component component = adder(orientation);
            Point2D documentGrid = PartTransform.toDocumentGrid(adder, component, local);
            Point2D back = PartTransform.toLocal(adder, component, documentGrid);
            assertThat(back.getX()).as("%s", orientation).isCloseTo(local.getX(), within(TOLERANCE));
            assertThat(back.getY()).as("%s", orientation).isCloseTo(local.getY(), within(TOLERANCE));
        }
    }

    @Test
    void theOrientationIsReadBackFromATransformUnderAZoomAMirrorIncluded() {
        for (Orientation orientation : Orientation.all()) {
            AffineTransform view = AffineTransform.getScaleInstance(ZOOM, ZOOM);
            view.translate(40, 30);
            view.concatenate(PartTransform.oriented(orientation, 5 * UNIT));

            assertThat(PartTransform.orientationOf(view)).isEqualTo(orientation);
        }
    }

    @Test
    void uprightAboutLeavesOnlyTheZoomAndKeepsThePoint() {
        for (Orientation orientation : Orientation.all()) {
            AffineTransform view = AffineTransform.getScaleInstance(ZOOM, ZOOM);
            view.concatenate(PartTransform.oriented(orientation, 5 * UNIT));
            Point2D anchor = new Point2D.Double(12, 9);
            Point2D before = view.transform(anchor, null);

            view.concatenate(PartTransform.uprightAbout(orientation, anchor.getX(), anchor.getY()));

            assertThat(view.getScaleX()).as("%s", orientation).isCloseTo(ZOOM, within(TOLERANCE));
            assertThat(view.getScaleY()).as("%s", orientation).isCloseTo(ZOOM, within(TOLERANCE));
            assertThat(view.getShearX()).as("%s", orientation).isCloseTo(0, within(TOLERANCE));
            assertThat(view.getShearY()).as("%s", orientation).isCloseTo(0, within(TOLERANCE));
            Point2D after = view.transform(anchor, null);
            assertThat(after.getX()).as("%s", orientation).isCloseTo(before.getX(), within(TOLERANCE));
            assertThat(after.getY()).as("%s", orientation).isCloseTo(before.getY(), within(TOLERANCE));
        }
    }
}
