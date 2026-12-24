package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.DefinitionPin;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The contract between the sheets: every signal has one source and somebody who needs it, and the outer box fits. */
class SheetsTest {

    private static final List<Sheet> INNER = List.of(Sheet.CONTROL, Sheet.REGISTERS, Sheet.ADDRESSES, Sheet.ALU,
            Sheet.INTERRUPTS, Sheet.BUS_PORT);

    private static List<Net> sources() {
        List<Net> sources = new ArrayList<>(Sheet.CPU.inputs());
        INNER.forEach(sheet -> sources.addAll(sheet.outputs()));
        sources.addAll(PartsCpu.OWN_SIGNALS);
        return sources;
    }

    @Test
    void everySignalHasExactlyOneSource() {
        assertThat(sources()).containsExactlyInAnyOrder(Net.values());
    }

    @Test
    void everySignalIsUsed() {
        List<Net> used = new ArrayList<>(Sheet.CPU.outputs());
        INNER.forEach(sheet -> used.addAll(sheet.inputs()));
        assertThat(used).contains(Net.values());
    }

    @Test
    void theCpuTakesThePlaceOfTheJavaCorePinByPin() {
        ComponentType core = StandardComponentTypes.registry().require(StandardComponentTypes.GAME_BOY_CORE)
                .specializedFor(Map.of());
        ComponentDefinition cpu = PartsCpu.bundle().root();
        List<PinSpec> pins = cpu.pinout().stream().map(DefinitionPin::spec).toList();
        assertThat(pins).isEqualTo(core.pins());
        assertThat(cpu.size()).isEqualTo(core.size());
    }

    /** The whole component compiles and runs without a problem in the engine, even while its sheets are empty. */
    @Test
    void theCpuCanBePlacedAndSimulated() {
        CircuitBuilder builder = new CircuitBuilder("prueba");
        DefinitionBundle bundle = PartsCpu.bundle();
        bundle.all().forEach(builder::define);
        builder.placeByBox(SubcircuitTypes.typeIdOf(bundle.root().id()), 0, 0, Rotation.R0, Map.of(), "CPU");
        new ExampleSimulation(builder, Map.of()).runUntil(200);
    }
}
