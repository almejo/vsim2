package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.CpuButtonsParameter;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.geometry.GridSize;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class RiscvCoreTypesTest {

    private static final ComponentType FULL = StandardComponentTypes.registry()
            .require(StandardComponentTypes.RISCV_CORE);

    @Test
    void itLivesInComputersRiscV() {
        assertThat(FULL.category()).isEqualTo(ComponentCategory.COMPUTERS);
        assertThat(FULL.subcategory()).contains(ComponentSubcategory.RISC_V);
        assertThat(StandardComponentTypes.isMirrorable(StandardComponentTypes.RISCV_CORE)).isFalse();
    }

    @Test
    void thePinsHaveTheDirectionsAndWidthsOfTheSpec() {
        assertThat(FULL.pins()).extracting(PinSpec::name)
                .containsExactly("CLK", "RST", "DI", "EXT", "TMR", "SFT", "A", "DO", "RD", "WR", "HALT");
        assertThat(FULL.pins()).extracting(PinSpec::width).containsExactly(1, 1, 32, 1, 1, 1, 32, 32, 1, 4, 1);
        assertThat(FULL.pins()).extracting(PinSpec::isDriver)
                .containsExactly(false, false, false, false, false, false, true, true, true, true, true);
        for (PinSpec pin : FULL.pins()) {
            assertThat(pin.position().x()).isIn(0, FULL.size().width());
            assertThat(pin.position().y()).isBetween(0, FULL.size().height());
        }
    }

    @Test
    void withoutRegistersItIsShorter() {
        ComponentType compact = FULL.specializedFor(Map.of(RiscvCoreTypes.SHOW_REGISTERS, false));

        assertThat(FULL.size()).isEqualTo(new GridSize(76, 50));
        assertThat(compact.size()).isEqualTo(new GridSize(76, 25));
    }

    @Test
    void theParametersAndTheirDefaults() {
        assertThat(FULL.parameters()).extracting(ParameterSpec::name).containsExactly(RiscvCoreTypes.START_ADDRESS,
                RiscvCoreTypes.UNANSWERED_READ, RiscvCoreTypes.SHOW_BUS, RiscvCoreTypes.SHOW_REGISTERS,
                CpuButtonsParameter.NAME);
        assertThat(FULL.resolveParameters(Map.of()).get(RiscvCoreTypes.START_ADDRESS)).isEqualTo("0x00000000");
        assertThat(FULL.resolveParameters(Map.of()).get(RiscvCoreTypes.UNANSWERED_READ))
                .isEqualTo(RiscvCoreTypes.STOP_AND_WARN);
    }

    @Test
    void theStartAddressIsHexadecimalAndEven() {
        ParameterSpec start = FULL.parameters().getFirst();

        assertThat(start.normalize(" 80000000 ")).isEqualTo("0x80000000");
        assertThat(start.normalize("0x1000")).isEqualTo("0x00001000");
        assertThatIllegalArgumentException().isThrownBy(() -> start.normalize("0x1001"));
        assertThatIllegalArgumentException().isThrownBy(() -> start.normalize("inicio"));
        assertThatIllegalArgumentException().isThrownBy(() -> start.normalize("100000000"));
    }
}
