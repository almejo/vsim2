package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.CpuButtonsParameter;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.component.PinDirection;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.computer.sm83.Sm83Options;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The «Núcleo Game Boy (SM83)» type: where it is in the palette, its pins and its four properties. */
class GameBoyCoreTypesTest {

    private final ComponentType type = StandardComponentTypes.registry().require(StandardComponentTypes.GAME_BOY_CORE);

    @Test
    void itIsInComputersUnderGameBoy() {
        assertThat(type.category()).isEqualTo(ComponentCategory.COMPUTERS);
        assertThat(type.subcategory()).contains(ComponentSubcategory.GAME_BOY);
        assertThat(ComponentSubcategory.GAME_BOY.category()).isEqualTo(ComponentCategory.COMPUTERS);
    }

    @Test
    void onlyTheGameBoyPartsThe6502AndTheRiscVHaveASubcategory() {
        assertThat(StandardComponentTypes.registry().all().stream()
                .filter(other -> other.subcategory().isPresent()).map(ComponentType::id))
                .containsExactlyInAnyOrder(StandardComponentTypes.DMG_CPU,
                        StandardComponentTypes.GAME_BOY_CORE, StandardComponentTypes.GAME_BOY_VIDEO,
                        StandardComponentTypes.GAME_BOY_SYSTEM,
                        StandardComponentTypes.GAME_BOY_CARTRIDGE,
                        StandardComponentTypes.GAME_BOY_SOUND, StandardComponentTypes.CPU_6502,
                        StandardComponentTypes.RISCV_CORE);
    }

    @Test
    void itHasTheContractsPinsWithTheirWidths() {
        assertThat(type.pins()).extracting(PinSpec::name).containsExactly("CLK", "RST", "DI", "IRQ", "DMA", "A",
                "DO", "RD", "WR", "HALT", "IACK", "BOOT");
        assertThat(type.pins()).extracting(PinSpec::width).containsExactly(1, 1, 8, 5, 1, 16, 8, 1, 1, 1, 5, 1);
        assertThat(type.pins()).extracting(PinSpec::direction).containsExactly(PinDirection.INPUT,
                PinDirection.INPUT, PinDirection.INPUT, PinDirection.INPUT, PinDirection.INPUT,
                PinDirection.OUTPUT, PinDirection.OUTPUT, PinDirection.OUTPUT, PinDirection.OUTPUT,
                PinDirection.OUTPUT, PinDirection.OUTPUT, PinDirection.OUTPUT);
    }

    @Test
    void theInputsAreOnTheLeftEdgeAndTheOutputsOnTheRight() {
        assertThat(type.pins()).filteredOn(PinSpec::isInput).allSatisfy(pin -> assertThat(pin.position().x())
                .isZero());
        assertThat(type.pins()).filteredOn(pin -> !pin.isInput()).allSatisfy(pin -> assertThat(pin.position().x())
                .isEqualTo(type.size().width()));
    }

    @Test
    void thePropertiesAndTheirDefaults() {
        Map<String, Object> defaults = type.resolveParameters(Map.of());

        assertThat(defaults).containsEntry(GameBoyCoreTypes.BOOT, GameBoyCoreTypes.BOOT_FROM_ZERO)
                .containsEntry(GameBoyCoreTypes.UNANSWERED_READ, GameBoyCoreTypes.STOP_AND_WARN)
                .containsEntry(GameBoyCoreTypes.INTERNAL_HIGH_RAM, GameBoyCoreTypes.NO)
                .containsEntry(GameBoyCoreTypes.SHOW_BUS, true)
                .containsEntry(GameBoyCoreTypes.SHOW_REGISTERS, true)
                .containsEntry(CpuButtonsParameter.NAME, true);
        assertThat(type.parameters()).extracting(ParameterSpec::name).containsExactly(GameBoyCoreTypes.BOOT,
                GameBoyCoreTypes.UNANSWERED_READ, GameBoyCoreTypes.INTERNAL_HIGH_RAM, GameBoyCoreTypes.SHOW_BUS,
                GameBoyCoreTypes.SHOW_REGISTERS, CpuButtonsParameter.NAME);
    }

    @Test
    void theBootChoiceMapsOntoTheCoresOptions() {
        assertThat(GameBoyCoreTypes.options(type.resolveParameters(Map.of()))).isEqualTo(Sm83Options.defaults());
        assertThat(GameBoyCoreTypes.options(type.resolveParameters(Map.of(GameBoyCoreTypes.BOOT,
                GameBoyCoreTypes.BOOT_AFTER_BIOS)))).isEqualTo(new Sm83Options(0x0100,
                Sm83Options.StartRegisters.GAME_BOY, false));
        assertThat(GameBoyCoreTypes.options(type.resolveParameters(Map.of(GameBoyCoreTypes.UNANSWERED_READ,
                GameBoyCoreTypes.READ_FF)))).isEqualTo(new Sm83Options(0, Sm83Options.StartRegisters.ZERO, true));
    }

    @Test
    void theHighRamChoiceMapsOntoTheCoresOptions() {
        assertThat(GameBoyCoreTypes.options(type.resolveParameters(Map.of(GameBoyCoreTypes.INTERNAL_HIGH_RAM,
                GameBoyCoreTypes.YES)))).isEqualTo(new Sm83Options(0, Sm83Options.StartRegisters.ZERO, false, true));
    }

    @Test
    void anUnknownChoiceIsRefused() {
        assertThatThrownBy(() -> type.resolveParameters(Map.of(GameBoyCoreTypes.BOOT, "nonsense")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void withoutRegistersItIsShorterAndKeepsItsPinsInPlaceOrder() {
        ComponentType compact = type.specializedFor(Map.of(GameBoyCoreTypes.SHOW_REGISTERS, false));

        assertThat(compact.size().height()).isLessThan(type.size().height());
        assertThat(compact.size().width()).isEqualTo(type.size().width());
        assertThat(compact.pins()).extracting(PinSpec::name).isEqualTo(type.pins().stream().map(PinSpec::name)
                .toList());
        assertThat(compact.pins()).allSatisfy(pin -> assertThat(pin.position().y()).isLessThan(compact.size()
                .height()));
    }

    @Test
    void showingTheBusDoesNotChangeTheShape() {
        ComponentType hidden = type.specializedFor(Map.of(GameBoyCoreTypes.SHOW_BUS, false));

        assertThat(hidden.size()).isEqualTo(type.size());
        assertThat(hidden.pins()).isEqualTo(type.pins());
    }

    @Test
    void showingTheBusIsOnlyALook() {
        ParameterSpec showBus = type.parameters().stream().filter(parameter -> parameter.name()
                .equals(GameBoyCoreTypes.SHOW_BUS)).findFirst().orElseThrow();

        assertThat(showBus.displayOnly()).isTrue();
    }

    @Test
    void aSubcategoryOfAnotherCategoryIsRefused() {
        ComponentType gate = StandardComponentTypes.registry().require(StandardComponentTypes.AND);

        assertThatThrownBy(() -> gate.inSubcategory(ComponentSubcategory.GAME_BOY))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aSpecializedTypeKeepsItsSubcategory() {
        assertThat(type.specializedFor(Map.of(GameBoyCoreTypes.SHOW_REGISTERS, false)).subcategory())
                .contains(ComponentSubcategory.GAME_BOY);
    }

    @Test
    void itIsNeverMirrored() {
        assertThat(StandardComponentTypes.isMirrorable(StandardComponentTypes.GAME_BOY_CORE)).isFalse();
    }

    @Test
    void thePinNamesAreTheContractsOnes() {
        assertThat(List.of(GameBoyCoreTypes.PIN_CLK, GameBoyCoreTypes.PIN_RST, GameBoyCoreTypes.PIN_DI,
                GameBoyCoreTypes.PIN_IRQ, GameBoyCoreTypes.PIN_DMA, GameBoyCoreTypes.PIN_A, GameBoyCoreTypes.PIN_DO,
                GameBoyCoreTypes.PIN_RD, GameBoyCoreTypes.PIN_WR, GameBoyCoreTypes.PIN_HALT,
                GameBoyCoreTypes.PIN_IACK, GameBoyCoreTypes.PIN_BOOT))
                .containsExactlyElementsOf(type.pins().stream().map(PinSpec::name).toList());
    }
}
