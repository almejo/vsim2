package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.LabelOffset;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.ui.paint.ComponentDrawing;
import org.junit.jupiter.api.Test;

import java.awt.geom.Rectangle2D;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** A label the user moved goes with a mirrored part like its pins: reflected inside the part's box (espejar-piezas). */
class MirroredLabelsTest {

    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    private final ComponentType adder = StandardComponentTypes.registry().require(StandardComponentTypes.ADDER);

    private Component adder(Orientation orientation, LabelOffset offset) {
        return adder.newComponent(new ElementId("sum"), new GridPoint(20, 20), orientation, Map.of(), "Suma")
                .withLabelOffset(Optional.of(offset));
    }

    @Test
    void aMovedLabelOfAMirroredPartIsWhereThePartsOrientationPutsItsOffset() {
        LabelOffset offset = new LabelOffset(1, -2);
        for (Orientation orientation : Orientation.all()) {
            Component component = adder(orientation, offset);
            GridPoint expected = component.position().plus(orientation.apply(new GridPoint(offset.x(), offset.y()),
                    adder.specializedFor(component.parameters()).size()));

            Rectangle2D label = LabelLayout.componentLabel(adder, component).orElseThrow().bounds();

            assertThat(label.getCenterX()).as("x in %s", orientation).isCloseTo(expected.x() * UNIT, within(0.01));
            assertThat(label.getCenterY()).as("y in %s", orientation).isCloseTo(expected.y() * UNIT, within(0.01));
        }
    }

    @Test
    void aMirrorMovesAMovedLabelToTheOtherSideOfTheBody() {
        // offset left of the body: mirrored (upright), the label is right of it
        Component mirrored = adder(new Orientation(Rotation.R0, true), new LabelOffset(-3, 1));
        Rectangle2D body = ComponentDrawing.documentBounds(adder, mirrored);

        assertThat(LabelLayout.componentLabel(adder, mirrored).orElseThrow().bounds().getMinX())
                .isGreaterThan(body.getMaxX());
    }

    @Test
    void theOffsetOfADraggedLabelIsTheInverseOfItsPlaceInEveryOrientation() {
        LabelOffset offset = new LabelOffset(-3, 7);
        for (Orientation orientation : Orientation.all()) {
            Component component = adder(orientation, offset);
            Rectangle2D label = LabelLayout.componentLabel(adder, component).orElseThrow().bounds();

            assertThat(LabelLayout.offsetFor(adder, component, label.getCenterX() + 2.5, label.getCenterY() - 3.1))
                    .as("%s", orientation).isEqualTo(offset);
        }
    }
}
