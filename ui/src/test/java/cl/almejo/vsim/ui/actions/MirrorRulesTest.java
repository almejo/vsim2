package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MirrorRulesTest {

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();

    @Test
    void everyPartThatCannotBeMirroredHasItsOwnReasonAndNoOtherPartHasOne() {
        assertThat(MirrorRules.typesWithAReason()).isEqualTo(StandardComponentTypes.neverMirrored());
        for (String typeId : StandardComponentTypes.neverMirrored()) {
            Component part = registry.require(typeId).newComponent(new ElementId("c1"), GridPoint.ORIGIN,
                    Orientation.UPRIGHT, Map.of(), "");
            assertThat(MirrorRules.reason(List.of(part))).as(typeId).isPresent();
            assertThat(MirrorRules.reason(List.of(part)).orElseThrow()).as(typeId).doesNotStartWith("reason.");
        }
    }

    @Test
    void aMirrorablePartGivesNoReason() {
        Component gate = registry.require(StandardComponentTypes.AND).newComponent(new ElementId("c1"),
                GridPoint.ORIGIN, Orientation.UPRIGHT, Map.of(), "");
        assertThat(MirrorRules.reason(List.of(gate))).isEmpty();
        assertThat(MirrorRules.mirrorable(List.of(gate))).isTrue();
    }
}
