package cl.almejo.vsim.core.io;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** A mirrored part is an optional {@code "mirrored": true} of format 7: no format bump, absent = not mirrored. */
class MirroredPartsInFilesTest {

    private static final ElementId MIRRORED_ID = new ElementId("c1");
    private static final ElementId PLAIN_ID = new ElementId("c2");

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final CircuitFormat format = new CircuitFormat(registry);

    private Component adder(ElementId id, Orientation orientation) {
        return registry.require(StandardComponentTypes.ADDER).newComponent(id, new GridPoint(4, 6), orientation,
                Map.of(), "suma");
    }

    private CircuitDocument mirroredAndPlain() {
        CircuitDocument document = new CircuitDocument();
        document.add(adder(MIRRORED_ID, new Orientation(Rotation.R90, true)));
        document.add(adder(PLAIN_ID, new Orientation(Rotation.R90, false)));
        return document;
    }

    @Test
    void aCircuitFileKeepsTheMirrorAndStaysFormatSeven() throws CircuitFormatException {
        String json = format.write(mirroredAndPlain());

        assertThat(CircuitFormat.FORMAT_VERSION).isEqualTo(7);
        assertThat(json).contains("\"formatVersion\" : 7").contains("\"mirrored\" : true");
        assertThat(json.indexOf("\"mirrored\"")).isEqualTo(json.lastIndexOf("\"mirrored\""));
        CircuitDocument read = format.read(json);
        assertThat(read.component(MIRRORED_ID).orElseThrow().orientation())
                .isEqualTo(new Orientation(Rotation.R90, true));
        assertThat(read.component(PLAIN_ID).orElseThrow().mirrored()).isFalse();
    }

    @Test
    void anUnmirroredCircuitWritesNoMirroredKey() {
        CircuitDocument document = new CircuitDocument();
        document.add(adder(PLAIN_ID, Orientation.UPRIGHT));
        assertThat(format.write(document)).doesNotContain("mirrored");
    }

    @Test
    void aFileWithoutTheFieldReadsUnmirrored() throws CircuitFormatException {
        CircuitDocument read = format.read("""
                {"formatVersion":7,"kind":"circuit","components":[{"id":"c1","type":"buffer","x":1,"y":1,"rotation":2}]}
                """);
        assertThat(read.components().getFirst().orientation()).isEqualTo(new Orientation(Rotation.R180, false));
    }

    @Test
    void aHandWrittenMirrorOnAPartThatCannotBeMirroredIsReadUnmirrored() throws CircuitFormatException {
        CircuitDocument read = format.read("""
                {"formatVersion":7,"kind":"circuit","components":[{"id":"c1","type":"terminal","x":1,"y":1,
                 "rotation":1,"mirrored":true}]}
                """);
        Component terminal = read.components().getFirst();
        assertThat(terminal.mirrored()).isFalse();
        assertThat(terminal.rotation()).isEqualTo(Rotation.R90);
    }

    @Test
    void aHandWrittenMirrorIsRead() throws CircuitFormatException {
        CircuitDocument read = format.read("""
                {"formatVersion":7,"kind":"circuit","components":[{"id":"c1","type":"buffer","x":1,"y":1,
                 "mirrored":true}]}
                """);
        assertThat(read.components().getFirst().mirrored()).isTrue();
    }

    @Test
    void aFragmentKeepsTheMirror() throws CircuitFormatException {
        FragmentFormat fragmentFormat = new FragmentFormat(registry);
        CircuitFragment fragment = new CircuitFragment(
                List.of(registry.require(StandardComponentTypes.ADDER).newComponent(MIRRORED_ID, GridPoint.ORIGIN,
                        new Orientation(Rotation.R0, true), Map.of(), "")), List.of(), List.of());
        String json = fragmentFormat.write(fragment);
        assertThat(json).contains("\"mirrored\"");
        assertThat(fragmentFormat.read(json)).isEqualTo(fragment);
    }

    @Test
    void aLibraryFileKeepsTheMirrorOfABodyComponent() throws CircuitFormatException {
        DefinitionFormat definitionFormat = new DefinitionFormat(registry);
        ComponentDefinition inverter = ExampleDefinitions.inverter();
        CircuitFragment body = inverter.body();
        List<Component> components = body.components().stream()
                .map(component -> component.withMirrored(true)).toList();
        ComponentDefinition mirroredInside = new ComponentDefinition(inverter.id(), inverter.name(),
                inverter.description(), inverter.size(), inverter.pinout(),
                new CircuitFragment(components, body.wires(), body.labels()));
        DefinitionBundle bundle = new DefinitionBundle(mirroredInside, List.of());

        DefinitionBundle read = definitionFormat.read(definitionFormat.write(bundle));

        assertThat(read).isEqualTo(bundle);
        assertThat(read.root().body().components()).allSatisfy(component ->
                assertThat(component.mirrored()).isTrue());
    }

    @Test
    void aDefinitionInsideACircuitFileKeepsTheMirrorOfItsBody() throws CircuitFormatException {
        CircuitDocument document = new CircuitDocument();
        ComponentDefinition inverter = ExampleDefinitions.inverter();
        CircuitFragment body = inverter.body();
        List<Component> components = body.components().stream()
                .map(component -> component.withMirrored(true)).toList();
        document.putDefinition(new ComponentDefinition(inverter.id(), inverter.name(), inverter.description(),
                inverter.size(), inverter.pinout(), new CircuitFragment(components, body.wires(), body.labels())));
        document.add(new Component(new ElementId("c9"), SubcircuitTypes.typeIdOf(inverter.id()), GridPoint.ORIGIN,
                Rotation.R0, Map.of(), ""));

        CircuitDocument read = format.read(format.write(document));

        assertThat(read.definition(inverter.id()).orElseThrow().body().components()).isNotEmpty()
                .allSatisfy(component -> assertThat(component.mirrored()).isTrue());
    }
}
