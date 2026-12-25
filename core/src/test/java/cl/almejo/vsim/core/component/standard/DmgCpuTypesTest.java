package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentSubcategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.CpuButtonsParameter;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The «DMG-CPU» as a part: its pins (spec 2026-12-23-dmg-cpu §3), its three sizes and its parameters (§5). */
class DmgCpuTypesTest {

    private final ComponentType type = StandardComponentTypes.registry().require(StandardComponentTypes.DMG_CPU);

    private ComponentType withForm(String form) {
        return type.specializedFor(Map.of(DmgCpuTypes.FORM, form));
    }

    private static PinSpec pin(ComponentType type, String name) {
        return type.pins().get(type.pinIndexOf(name).orElseThrow());
    }

    @Test
    void itIsInComputersUnderGameBoy() {
        assertThat(type.category()).isEqualTo(ComponentCategory.COMPUTERS);
        assertThat(type.subcategory()).contains(ComponentSubcategory.GAME_BOY);
    }

    @Test
    void itHasTheSpecsPinsAndNoneOfTheSerialPort() {
        assertThat(type.pins()).extracting(PinSpec::name).containsExactlyInAnyOrder("CLK", "RST", "BOT", "A", "DO",
                "RD", "WR", "DI", "CS", "D", "WE", "INI");
        assertThat(type.pins()).filteredOn(PinSpec::isInput).extracting(PinSpec::name)
                .containsExactlyInAnyOrder("CLK", "RST", "BOT", "DI");
        assertThat(List.of("BOT", "A", "DO", "DI", "D")).extracting(name -> pin(type, name).width())
                .containsExactly(8, 16, 8, 8, 16);
    }

    @Test
    void thePinsKeepTheirUnitInTheThreeFaces() {
        Map<String, GridSize> sizes = Map.of(DmgCpuTypes.FORM_TABS, new GridSize(58, 54),
                DmgCpuTypes.FORM_FULL, new GridSize(80, 78), DmgCpuTypes.FORM_COMPACT, new GridSize(38, 36));
        sizes.forEach((form, size) -> {
            ComponentType formed = withForm(form);
            assertThat(formed.size()).as(form).isEqualTo(size);
            assertThat(List.of("CLK", "RST", "BOT")).extracting(name -> pin(formed, name).position())
                    .containsExactly(new GridPoint(0, 4), new GridPoint(0, 8), new GridPoint(0, 17));
            assertThat(List.of("A", "DO", "RD", "WR", "DI", "CS")).extracting(name -> pin(formed, name).position())
                    .containsExactly(new GridPoint(13, 0), new GridPoint(17, 0), new GridPoint(20, 0),
                            new GridPoint(23, 0), new GridPoint(26, 0), new GridPoint(30, 0));
            assertThat(List.of("D", "WE", "INI")).extracting(name -> pin(formed, name).position())
                    .containsExactly(new GridPoint(size.width(), 5), new GridPoint(size.width(), 8),
                            new GridPoint(size.width(), 11));
        });
    }

    @Test
    void theCartridgeAboveJoinsWithStraightWires() {
        ComponentType cartridge = StandardComponentTypes.registry()
                .require(StandardComponentTypes.GAME_BOY_CARTRIDGE);
        for (String name : List.of("A", "DO", "RD", "WR", "DI")) {
            assertThat(pin(type, name).position().x()).as(name).isEqualTo(pin(cartridge, name).position().x());
        }
    }

    @Test
    void itsParametersStartAsTheSpecSays() {
        Map<String, Object> defaults = type.resolveParameters(Map.of());

        assertThat(defaults).containsEntry(DmgCpuTypes.FORM, "tabs").containsEntry(DmgCpuTypes.OPEN_BLOCK, "core")
                .containsEntry(CpuButtonsParameter.NAME, true)
                .containsEntry(GameBoyCoreTypes.UNANSWERED_READ, GameBoyCoreTypes.READ_FF)
                .containsEntry(GameBoySoundTypes.MUTED, false).containsEntry(GameBoySoundTypes.VOLUME, 100)
                .containsEntry(GameBoySoundTypes.CONTINUOUS, true)
                .containsEntry(GameBoySoundTypes.channelMuted(3), false)
                .containsEntry(GameBoySoundTypes.channelVolume(0), 100);
    }

    @Test
    void theOpenBlockIsHiddenAndChangingItOrTheSoundRestartsNothing() {
        ParameterSpec open = type.parameterNamed(DmgCpuTypes.OPEN_BLOCK).orElseThrow();

        assertThat(open.hidden()).isTrue();
        assertThat(type.behaviorParameters(Map.of())).isEqualTo(type.behaviorParameters(Map.of(
                DmgCpuTypes.OPEN_BLOCK, DmgCpuTypes.BLOCK_VIDEO, GameBoySoundTypes.MUTED, true,
                CpuButtonsParameter.NAME, false)));
    }
}
