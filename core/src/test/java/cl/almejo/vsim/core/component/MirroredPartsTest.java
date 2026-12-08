package cl.almejo.vsim.core.component;

import cl.almejo.vsim.core.command.ChangeParametersCommand;
import cl.almejo.vsim.core.command.PasteCommand;
import cl.almejo.vsim.core.command.RotateElementsCommand;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.LabelOffset;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFragment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** A part's mirror (spec «Espejar piezas»): inside its own box, before the rotation; the box itself never changes. */
class MirroredPartsTest {

    private static final GridPoint AT = new GridPoint(10, 20);

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final ComponentType adderType = registry.require(StandardComponentTypes.ADDER);

    private Component adder(Rotation rotation) {
        return adderType.newComponent(new ElementId("c1"), AT, rotation, Map.of(), "suma");
    }

    @Test
    void aPartIsUnmirroredUnlessToldOtherwise() {
        Component plain = adder(Rotation.R90);
        assertThat(plain.mirrored()).isFalse();
        assertThat(plain.orientation()).isEqualTo(new Orientation(Rotation.R90, false));
        assertThat(plain.withMirrored(true).orientation()).isEqualTo(new Orientation(Rotation.R90, true));
        assertThat(plain.withMirrored(true)).isNotEqualTo(plain);
        assertThat(plain.withMirrored(true).withMirrored(false)).isEqualTo(plain);
    }

    @Test
    void everyCopyKeepsTheMirror() {
        Component mirrored = adder(Rotation.R90).withMirrored(true);
        assertThat(mirrored.withPosition(GridPoint.ORIGIN).mirrored()).isTrue();
        assertThat(mirrored.translate(3, 4).mirrored()).isTrue();
        assertThat(mirrored.withRotation(Rotation.R180).mirrored()).isTrue();
        assertThat(mirrored.withParameters(Map.of("width", 8)).mirrored()).isTrue();
        assertThat(mirrored.withLabel("otra").mirrored()).isTrue();
        assertThat(mirrored.withLabelOffset(Optional.of(new LabelOffset(1, 1))).mirrored()).isTrue();
        assertThat(mirrored.withAppearance(Optional.empty()).mirrored()).isTrue();
        assertThat(mirrored.withMemoryContents(Map.of()).mirrored()).isTrue();
        assertThat(mirrored.withId(new ElementId("c9")).mirrored()).isTrue();
        assertThat(mirrored.withId(new ElementId("c9")).id()).isEqualTo(new ElementId("c9"));
        assertThat(adder(Rotation.R0).withOrientation(new Orientation(Rotation.R270, true)).orientation())
                .isEqualTo(new Orientation(Rotation.R270, true));
    }

    @Test
    void aMirroredAdderHasItsInputsOnTheRightAndItsSumOnTheLeft() {
        Component mirrored = adder(Rotation.R0).withMirrored(true);
        // 4 x 8: A (0, 3), B (0, 5), Cin (2, 0), S (4, 4), Cout (2, 8), mirrored inside the box: x -> 4 - x
        assertThat(adderType.pinLocations(mirrored)).containsExactly(
                new GridPoint(14, 23), new GridPoint(14, 25), new GridPoint(12, 20), new GridPoint(10, 24),
                new GridPoint(12, 28));
    }

    @Test
    void aMirroredAdderTurnedAQuarterHasItsInputsBelow() {
        Component mirrored = adder(Rotation.R90).withMirrored(true);
        // mirrored A (4, 3) turned clockwise: (-3, 4)
        assertThat(adderType.pinLocation(mirrored, 0)).isEqualTo(new GridPoint(7, 24));
        assertThat(adderType.pinLocation(mirrored, 3)).isEqualTo(new GridPoint(6, 20));
    }

    @ParameterizedTest
    @EnumSource(Rotation.class)
    void mirroringNeverChangesTheBox(Rotation rotation) {
        Component plain = adder(rotation);
        Bounds box = adderType.bounds(plain);
        assertThat(adderType.bounds(plain.withMirrored(true))).isEqualTo(box);
        assertThat(adderType.pinLocations(plain.withMirrored(true))).allSatisfy(pin ->
                assertThat(box.contains(pin)).isTrue());
    }

    @Test
    void aNewComponentCanBeMirroredAndPutWithAPinOnAPoint() {
        Orientation flipped = new Orientation(Rotation.R0, true);
        Component placed = adderType.newComponent(new ElementId("c2"), AT, flipped, Map.of(), "");
        assertThat(placed.orientation()).isEqualTo(flipped);
        Component onPin = adderType.newComponentWithPinOn(new ElementId("c3"), new GridPoint(30, 30), flipped,
                Map.of(), "");
        assertThat(onPin.orientation()).isEqualTo(flipped);
        assertThat(adderType.pinLocation(onPin, 0)).isEqualTo(new GridPoint(30, 30));
        assertThat(onPin.position()).isEqualTo(new GridPoint(26, 27));
    }

    @Test
    void aMirroredPartTurnedWithAGroupKeepsItsMirrorAndItsPinsTurnWithIt() {
        CircuitDocument document = new CircuitDocument();
        Component mirrored = adder(Rotation.R0).withMirrored(true);
        document.add(mirrored);
        new RotateElementsCommand(List.of(mirrored.id()), true, registry).apply(document);

        Component turned = document.component(mirrored.id()).orElseThrow();
        assertThat(turned.orientation()).isEqualTo(new Orientation(Rotation.R90, true));
        assertThat(adderType.bounds(turned).width()).isEqualTo(8);
        // the box turns about its centre (12, 24); the sum on the left edge now faces up
        assertThat(adderType.pinLocation(turned, 3)).isEqualTo(new GridPoint(12, 22));
    }

    @Test
    void pasteKeepsTheMirror() {
        CircuitDocument source = new CircuitDocument();
        Component mirrored = adder(Rotation.R90).withMirrored(true);
        source.add(mirrored);
        CircuitFragment fragment = CircuitFragment.of(source, List.of(mirrored.id()), registry);
        assertThat(fragment.components()).singleElement().satisfies(component ->
                assertThat(component.mirrored()).isTrue());

        CircuitDocument target = new CircuitDocument();
        new PasteCommand(fragment, new GridPoint(5, 5)).apply(target);

        assertThat(target.components()).singleElement().satisfies(component ->
                assertThat(component.orientation()).isEqualTo(new Orientation(Rotation.R90, true)));
    }

    @Test
    void aTurnedFragmentKeepsTheMirror() {
        CircuitDocument source = new CircuitDocument();
        Component mirrored = adder(Rotation.R0).withMirrored(true);
        source.add(mirrored);
        CircuitFragment turned = CircuitFragment.of(source, List.of(mirrored.id()), registry).rotated(true, registry);
        assertThat(turned.components()).singleElement().satisfies(component ->
                assertThat(component.orientation()).isEqualTo(new Orientation(Rotation.R90, true)));
    }

    @Test
    void changingParametersAndUndoingKeepsTheMirror() {
        CircuitDocument document = new CircuitDocument();
        Component mirrored = adder(Rotation.R0).withMirrored(true);
        document.add(mirrored);
        ChangeParametersCommand change = new ChangeParametersCommand(mirrored.id(), adderType, Map.of("width", 8));
        change.apply(document);
        assertThat(document.component(mirrored.id()).orElseThrow().mirrored()).isTrue();
        change.revert(document);
        assertThat(document.component(mirrored.id())).contains(mirrored);
    }
}
