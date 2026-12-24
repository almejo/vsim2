package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class Cpu6502TypesTest {

    private final ComponentType type = StandardComponentTypes.registry().require(StandardComponentTypes.CPU_6502);

    @Test
    void itIsInComputersUnder6502AndIsNeverMirrored() {
        assertThat(type.category()).isEqualTo(ComponentCategory.COMPUTERS);
        assertThat(type.subcategory()).contains(ComponentSubcategory.CPU_6502);
        assertThat(StandardComponentTypes.isMirrorable(type.id())).isFalse();
    }

    @Test
    void itHasTheChipsPinsWithTheirWidths() {
        assertThat(type.pins()).extracting(PinSpec::name).containsExactly("PHI2", "RESB", "IRQB", "NMIB", "RDY", "A",
                "D", "RWB", "SYNC");
        assertThat(type.pins()).extracting(PinSpec::width).containsExactly(1, 1, 1, 1, 1, 16, 8, 1, 1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void showingEveryPinMovesNoOtherAndPutsNoTwoTogether(boolean registers) {
        Map<String, Object> few = Map.of(GameBoyCoreTypes.SHOW_REGISTERS, registers);
        Map<String, Object> all = Map.of(GameBoyCoreTypes.SHOW_REGISTERS, registers, Cpu6502Types.ALL_PINS, true);
        List<PinSpec> fewPins = type.specializedFor(few).pins();
        List<PinSpec> allPins = type.specializedFor(all).pins();

        assertThat(allPins.subList(0, fewPins.size())).isEqualTo(fewPins);
        assertThat(allPins).extracting(PinSpec::name).endsWith("SOB", "BE", "VPB", "MLB");
        assertThat(allPins).extracting(PinSpec::position).doesNotHaveDuplicates();
        assertThat(type.specializedFor(all).size()).isEqualTo(type.specializedFor(few).size());
        assertThat(allPins).allMatch(pin -> pin.position().y() < type.specializedFor(all).size().height());
    }
}
