package cl.almejo.vsim.automation.check;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.LabelOffset;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** The approximate measure places labels by the editor's rules, mirrored parts included (espejar-piezas). */
class TextMeasureTest {

    private final ComponentType adder = StandardComponentTypes.registry().require(StandardComponentTypes.ADDER);

    @Test
    void aMovedLabelOfAMirroredPartIsCentredWhereThePartsOrientationPutsItsOffset() {
        LabelOffset offset = new LabelOffset(1, -2);
        for (Orientation orientation : Orientation.all()) {
            Component component = adder.newComponent(new ElementId("sum"), new GridPoint(20, 20), orientation,
                    Map.of(), "Suma").withLabelOffset(Optional.of(offset));
            GridPoint expected = component.position().plus(orientation.apply(new GridPoint(offset.x(), offset.y()),
                    adder.specializedFor(component.parameters()).size()));

            TextMeasure.TextBox box = TextMeasure.APPROXIMATE.componentLabel(adder, component).orElseThrow();

            assertThat(box.left() + box.width() / 2).as("x in %s", orientation).isCloseTo(expected.x(), within(1e-9));
            assertThat(box.top() + box.height() / 2).as("y in %s", orientation).isCloseTo(expected.y(), within(1e-9));
        }
    }

    @Test
    void aLabelThatWasNotMovedSitsAboveAnUprightBodyAndLeftOfASidewaysOneMirroredOrNot() {
        for (Orientation orientation : Orientation.all()) {
            Component component = adder.newComponent(new ElementId("sum"), new GridPoint(20, 20), orientation,
                    Map.of(), "Suma");
            Bounds body = adder.bounds(component);
            TextMeasure.TextBox box = TextMeasure.APPROXIMATE.componentLabel(adder, component).orElseThrow();
            boolean sideways = orientation.rotation() == Rotation.R90 || orientation.rotation() == Rotation.R270;
            if (sideways) {
                assertThat(box.left() + box.width()).as("%s", orientation).isLessThan(body.x());
            } else {
                assertThat(box.top() + box.height()).as("%s", orientation).isLessThan(body.y());
            }
        }
    }
}
