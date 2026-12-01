package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The glue of the {@code buses} fixture: {@code y = {a[1:0], b[3], 1'b1}} and friends. */
class BusGlueTest {

    @Test
    void slicesComeFromOneSplitterPerOutputInBusOrder() {
        BusGlue.Glued glued = glued();
        List<VerilogPart> splitters = ofType(glued, StandardComponentTypes.BUS_SPLITTER);
        assertThat(splitters).hasSize(3);
        assertThat(splitters).extracting(part -> part.parameters().get(StandardComponentTypes.GROUPS))
                .containsExactlyInAnyOrder("0-1|2|3", "0|1|3", "0|1|2");
    }

    @Test
    void aConcatenationIsAJoinerFedBySlicesAndAConstant() {
        BusGlue.Glued glued = glued();
        List<VerilogPart> joiners = ofType(glued, StandardComponentTypes.BUS_JOINER);
        assertThat(joiners).extracting(part -> part.parameters().get(StandardComponentTypes.GROUPS))
                .contains("0|1|2-3");
        assertThat(ofType(glued, StandardComponentTypes.CONSTANT))
                .extracting(part -> part.parameters().get("value")).contains("1");
    }

    @Test
    void everyInputPinIsFedOnce() {
        BusGlue.Glued glued = glued();
        List<BusGlue.Endpoint> consumers = glued.signals().stream().flatMap(signal -> signal.consumers().stream())
                .toList();
        assertThat(consumers).doesNotHaveDuplicates();
        assertThat(glued.notes()).isEmpty();
    }

    private static BusGlue.Glued glued() {
        YosysNetlist netlist = VerilogTestImports.netlist("buses", VerilogLevel.BLOCKS);
        YosysModule module = netlist.modules().get("buses");
        VerilogNames names = new VerilogNames(module);
        List<VerilogPart> parts = new ArrayList<>();
        for (YosysPort port : module.ports().values()) {
            String typeId = port.direction() == PortDirection.INPUT ? StandardComponentTypes.INPUT_PIN
                    : StandardComponentTypes.OUTPUT_PIN;
            parts.add(new VerilogPart(typeId, Map.of("width", port.bits().size()), Map.of("pin", port.bits()),
                    port.name()));
        }
        VerilogPartMapper mapper = new VerilogPartMapper(module, names, List.of());
        module.cells().values().forEach(cell -> parts.addAll(mapper.map(cell).parts()));
        return new BusGlue(StandardComponentTypes.registry(), names, module.name()).glue(parts, Set.of());
    }

    private static List<VerilogPart> ofType(BusGlue.Glued glued, String typeId) {
        return glued.parts().stream().filter(part -> part.typeId().equals(typeId)).toList();
    }
}
