package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.memory.MemoryLinkPaths;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The «Cartucho Game Boy» type: its place in the palette, its pins and the contents it carries like a ROM. */
class GameBoyCartridgeTypesTest {

    private final ComponentType type = StandardComponentTypes.registry()
            .require(StandardComponentTypes.GAME_BOY_CARTRIDGE);

    @Test
    void itIsInComputersUnderGameBoy() {
        assertThat(type.category()).isEqualTo(ComponentCategory.COMPUTERS);
        assertThat(type.subcategory()).contains(ComponentSubcategory.GAME_BOY);
    }

    @Test
    void itHasTheContractsPins() {
        ComponentType shaped = type.specializedFor(Map.of());
        assertThat(shaped.pins()).extracting(PinSpec::name).containsExactly("CLK", "RST", "A", "DO", "RD", "WR", "DI");
        assertThat(shaped.pins()).extracting(PinSpec::width).containsExactly(1, 1, 16, 8, 1, 1, 8);
        assertThat(shaped.pins()).filteredOn(pin -> !pin.isInput()).extracting(PinSpec::name).containsExactly("DI");
    }

    @Test
    void itIsUprightAndEveryPinIsOnItsBottomEdge() {
        ComponentType shaped = type.specializedFor(Map.of());
        assertThat(shaped.size().height()).isGreaterThan(shaped.size().width());
        assertThat(shaped.pins()).allSatisfy(pin -> assertThat(pin.position().y()).isEqualTo(shaped.size().height()));
        assertThat(shaped.pins().stream().map(PinSpec::position).distinct()).hasSameSizeAs(shaped.pins());
    }

    @Test
    void itCarriesContentsLikeAMemoryAndIsNeverMirrored() {
        assertThat(MemoryTypes.carriesContents(StandardComponentTypes.GAME_BOY_CARTRIDGE)).isTrue();
        assertThat(MemoryTypes.carriesContents(StandardComponentTypes.ROM)).isTrue();
        assertThat(MemoryTypes.carriesContents(StandardComponentTypes.AND)).isFalse();
        assertThat(StandardComponentTypes.isMirrorable(StandardComponentTypes.GAME_BOY_CARTRIDGE)).isFalse();
        Component part = type.newComponent(new ElementId("c1"), new GridPoint(0, 0), Rotation.R0,
                Map.of(MemoryTypes.LINK, "juego.gb"), "");
        assertThat(MemoryLinkPaths.isMemory(part)).isTrue();
    }

    @Test
    void theControllerParameterStartsOnTheHeader() {
        assertThat(type.resolveParameters(Map.of()).get(GameBoyCartridgeTypes.CONTROLLER))
                .isEqualTo(GameBoyCartridgeTypes.CONTROLLER_HEADER);
    }
}
