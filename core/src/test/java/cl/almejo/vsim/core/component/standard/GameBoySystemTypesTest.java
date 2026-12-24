package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinDirection;
import cl.almejo.vsim.core.component.PinSpec;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The «Sistema Game Boy» type: where it is in the palette and its pins, as the spec's table has them. */
class GameBoySystemTypesTest {

    private final ComponentType type = StandardComponentTypes.registry()
            .require(StandardComponentTypes.GAME_BOY_SYSTEM);

    @Test
    void itIsInComputersUnderGameBoy() {
        assertThat(type.category()).isEqualTo(ComponentCategory.COMPUTERS);
        assertThat(type.subcategory()).contains(ComponentSubcategory.GAME_BOY);
    }

    @Test
    void itHasTheContractsPinsWithTheirDirectionsAndWidths() {
        assertThat(type.pins()).extracting(PinSpec::name).containsExactly("CLK", "RST", "A", "DO", "RD", "WR", "DI",
                "IRQ", "IACK", "INT", "BOT", "DIV", "BIOS", "BOOT");
        assertThat(type.pins()).extracting(PinSpec::width).containsExactly(1, 1, 16, 8, 1, 1, 8, 5, 5, 2, 8, 1, 1, 1);
        assertThat(type.pins()).filteredOn(pin -> !pin.isInput()).extracting(PinSpec::name)
                .containsExactly("DI", "IRQ", "DIV", "BIOS");
        assertThat(type.pins()).filteredOn(PinSpec::isInput).allSatisfy(pin ->
                assertThat(pin.direction()).isEqualTo(PinDirection.INPUT));
    }

    @Test
    void everyPinIsOnTheBodysEdgeAndNoTwoShareAPoint() {
        assertThat(type.pins()).allSatisfy(pin -> assertThat(pin.position().x() == 0
                || pin.position().x() == type.size().width() || pin.position().y() == type.size().height())
                .as(pin.name()).isTrue());
        assertThat(type.pins().stream().map(PinSpec::position).distinct()).hasSameSizeAs(type.pins());
    }
}
