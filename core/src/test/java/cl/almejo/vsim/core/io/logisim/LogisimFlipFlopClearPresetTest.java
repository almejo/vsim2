package cl.almejo.vsim.core.io.logisim;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.SequentialTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.io.importing.ImportResult;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Logisim's flip-flops have asynchronous reset and preset ends (active high, like VSim's optional CLR and PRE): the
 * import turns the option on when either is wired and wires the pin; a flip-flop with both loose gets none.
 */
class LogisimFlipFlopClearPresetTest {

    private static final ComponentTypeRegistry REGISTRY = StandardComponentTypes.registry();
    private static final String OPTION = StandardComponentTypes.CLEAR_AND_PRESET;
    private static final Map<String, Object> WITH_OPTION = Map.of(OPTION, true);
    private static final int WIRE = 3;

    private static ImportResult importCircuit(String components) throws Exception {
        String file = """
                <?xml version="1.0" encoding="UTF-8" standalone="no"?>
                <project source="2.7.1" version="1.0">
                  <lib desc="#Wiring" name="0"/>
                  <lib desc="#Memory" name="4"/>
                  <main name="main"/>
                  <circuit name="main">
                """ + components + """
                  </circuit>
                </project>
                """;
        return LogisimImporter.importFrom(new ByteArrayInputStream(file.getBytes(StandardCharsets.UTF_8)), REGISTRY);
    }

    @Test
    void aFlipFlopWithItsResetWiredBecomesOneWithClearAndPreset() throws Exception {
        ImportResult result = importCircuit("""
                <comp lib="4" loc="(300,200)" name="D Flip-Flop"/>
                <comp lib="0" loc="(290,260)" name="Constant"><a name="facing" val="north"/></comp>
                <wire from="(290,230)" to="(290,260)"/>
                """);

        Component flipFlop = result.document().components().stream()
                .filter(component -> component.typeId().equals(StandardComponentTypes.FLIP_FLOP_DATA)).findFirst()
                .orElseThrow();

        assertThat(flipFlop.parameters()).containsEntry(OPTION, true);
        assertThat(result.notes()).extracting(ImportNote::messageKey).doesNotContain(LogisimNotes.MISSING_PIN);
        assertThat(REGISTRY.typeOf(flipFlop).pinIndexOf("clr")).isPresent();
    }

    @Test
    void aFlipFlopWithResetAndPresetLooseStaysAsItWas() throws Exception {
        ImportResult result = importCircuit("""
                <comp lib="4" loc="(300,200)" name="J-K Flip-Flop"/>
                """);

        Component flipFlop = result.document().components().getFirst();

        assertThat(flipFlop.typeId()).isEqualTo(SequentialTypes.FLIP_FLOP_JK);
        assertThat(flipFlop.parameters()).containsEntry(OPTION, false);
        assertThat(REGISTRY.typeOf(flipFlop).pins()).hasSize(5);
    }

    @Test
    void everyKindKeepsItsClearAndPresetPinsThroughLogisim() throws Exception {
        CircuitBuilder builder = new CircuitBuilder("ffs");
        int left = 10;
        for (String typeId : SequentialTypes.FLIP_FLOPS) {
            Component flipFlop = builder.placeByBox(typeId, left, 20, Rotation.R0, WITH_OPTION, "");
            int pins = REGISTRY.typeOf(flipFlop).pins().size();
            builder.attach(flipFlop, pins - 2, StandardComponentTypes.INPUT_PIN, Map.of(), "CLR", WIRE);
            builder.attach(flipFlop, pins - 1, StandardComponentTypes.INPUT_PIN, Map.of(), "PRE", WIRE);
            left += 30;
        }
        CircuitDocument document = builder.document();

        CircuitDocument again = RoundTrip.throughLogisim(document, REGISTRY);

        assertThat(RoundTrip.describe(again, REGISTRY)).isEqualTo(RoundTrip.describe(document, REGISTRY));
        List<Component> flipFlops = again.components().stream()
                .filter(component -> SequentialTypes.FLIP_FLOPS.contains(component.typeId())).toList();
        assertThat(flipFlops).hasSize(4).allSatisfy(component ->
                assertThat(component.parameters()).containsEntry(OPTION, true));
    }
}
