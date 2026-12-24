package cl.almejo.vsim.core.computer.gameboy;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The one address table of the Game Boy (spec 2026-12-21-video-y-sistema §4). */
class GameBoyMapTest {

    @Test
    void theVideoOwnsItsVramItsOamAndItsRegistersAndNothingElse() {
        assertThat(GameBoyMap.isVideo(0x8000)).isTrue();
        assertThat(GameBoyMap.isVideo(0x9FFF)).isTrue();
        assertThat(GameBoyMap.isVideo(0xFE00)).isTrue();
        assertThat(GameBoyMap.isVideo(0xFE9F)).isTrue();
        assertThat(GameBoyMap.isVideo(0xFF40)).isTrue();
        assertThat(GameBoyMap.isVideo(0xFF46)).isTrue();
        assertThat(GameBoyMap.isVideo(0xFF4B)).isTrue();

        assertThat(GameBoyMap.isVideo(0x7FFF)).isFalse();
        assertThat(GameBoyMap.isVideo(0xA000)).isFalse();
        assertThat(GameBoyMap.isVideo(0xFEA0)).isFalse();
        assertThat(GameBoyMap.isVideo(0xFF3F)).isFalse();
        assertThat(GameBoyMap.isVideo(0xFF4C)).isFalse();
        assertThat(GameBoyMap.isVideo(0xFF80)).isFalse();
    }

    @Test
    void theSystemOwnsTheJoypadTheTimerTheFlagsAndTheBiosSwitch() {
        assertThat(List.of(0xFF00, 0xFF04, 0xFF05, 0xFF06, 0xFF07, 0xFF0F, 0xFF50))
                .allMatch(GameBoyMap::isSystem);
        assertThat(List.of(0xFF01, 0xFF03, 0xFF08, 0xFF0E, 0xFF10, 0xFF40, 0xFF51, 0xFF80))
                .noneMatch(GameBoyMap::isSystem);
    }

    @Test
    void theSoundOwnsItsRegistersAndTheWaveRam() {
        assertThat(List.of(0xFF10, 0xFF20, 0xFF26, 0xFF30, 0xFF3F)).allMatch(GameBoyMap::isSound);
        assertThat(List.of(0xFF0F, 0xFF40, 0xFF00)).noneMatch(GameBoyMap::isSound);
        assertThat(GameBoyMap.rowsAt(0xFF30)).extracting(GameBoyMap.Row::area)
                .containsExactly(GameBoyMap.Area.SOUND);
    }

    @Test
    void onlyTheBiosRowOverlapsAnotherOneAndEveryRowIsInOrder() {
        List<GameBoyMap.Row> rows = GameBoyMap.ROWS;
        for (int index = 1; index < rows.size(); index++) {
            assertThat(rows.get(index).first()).isGreaterThanOrEqualTo(rows.get(index - 1).first());
        }
        assertThat(GameBoyMap.rowsAt(0x0042)).extracting(GameBoyMap.Row::owner)
                .containsExactly(GameBoyMap.Owner.BIOS, GameBoyMap.Owner.CARTRIDGE);
        assertThat(GameBoyMap.rowsAt(0x0150)).extracting(GameBoyMap.Row::owner)
                .containsExactly(GameBoyMap.Owner.CARTRIDGE);
        for (int address = 0x0100; address <= 0xFFFF; address++) {
            assertThat(GameBoyMap.rowsAt(address)).as("address %04X", address).hasSizeLessThanOrEqualTo(1);
        }
    }

    @Test
    void whatNobodyAnswersReadsFfAndHighRamLivesInTheCore() {
        assertThat(GameBoyMap.rowsAt(0xE000)).extracting(GameBoyMap.Row::decoding)
                .containsExactly(GameBoyMap.Decoding.READS_FF);
        assertThat(GameBoyMap.rowsAt(0xFEC0)).extracting(GameBoyMap.Row::owner)
                .containsExactly(GameBoyMap.Owner.NOBODY);
        assertThat(GameBoyMap.rowsAt(0xFFFE)).extracting(GameBoyMap.Row::decoding)
                .containsExactly(GameBoyMap.Decoding.INSIDE_THE_CORE);
        assertThat(GameBoyMap.rowsAt(0xFFFF)).extracting(GameBoyMap.Row::area)
                .containsExactly(GameBoyMap.Area.INTERRUPT_ENABLE);
        assertThat(GameBoyMap.rowsAt(0xC123)).extracting(GameBoyMap.Row::decoding)
                .containsExactly(GameBoyMap.Decoding.OUTSIDE_DECODER);
    }

    @Test
    void theSystemsRegistersAreExactlyItsAddressesInTheMap() {
        for (int address = 0; address <= 0xFFFF; address++) {
            assertThat(GameBoySystem.Register.at(address).isPresent())
                    .as("address %04X", address).isEqualTo(GameBoyMap.isSystem(address));
        }
    }

    @Test
    void theCartridgeAnswersItsRomAndItsRamItselfAndNothingElse() {
        assertThat(GameBoyMap.rowsAt(0x4000)).extracting(GameBoyMap.Row::decoding)
                .containsExactly(GameBoyMap.Decoding.SELF_DECODED);
        assertThat(GameBoyMap.rowsAt(0xA000)).extracting(GameBoyMap.Row::owner)
                .containsExactly(GameBoyMap.Owner.CARTRIDGE);
        for (int address = 0; address <= 0xFFFF; address++) {
            assertThat(GameBoyCartridge.answers(address)).as("address %04X", address)
                    .isEqualTo(GameBoyMap.isCartridge(address));
        }
    }

    @Test
    void eachPartsLookupAgreesWithTheRowsAtEveryAddress() {
        for (int address = 0; address <= 0xFFFF; address++) {
            List<GameBoyMap.Owner> owners = GameBoyMap.rowsAt(address).stream().map(GameBoyMap.Row::owner).toList();
            assertThat(GameBoyMap.isVideo(address)).as("video %04X", address)
                    .isEqualTo(owners.contains(GameBoyMap.Owner.VIDEO));
            assertThat(GameBoyMap.isSystem(address)).as("system %04X", address)
                    .isEqualTo(owners.contains(GameBoyMap.Owner.SYSTEM));
            assertThat(GameBoyMap.isCartridge(address)).as("cartridge %04X", address)
                    .isEqualTo(owners.contains(GameBoyMap.Owner.CARTRIDGE));
            assertThat(GameBoyMap.isSound(address)).as("sound %04X", address)
                    .isEqualTo(owners.contains(GameBoyMap.Owner.SOUND));
            assertThat(GameBoyMap.isWorkRam(address)).as("work RAM %04X", address)
                    .isEqualTo(owners.contains(GameBoyMap.Owner.WORK_RAM));
            assertThat(GameBoyMap.isOutsideTheChip(address)).as("outside the chip %04X", address)
                    .isEqualTo(owners.contains(GameBoyMap.Owner.CARTRIDGE)
                            || owners.contains(GameBoyMap.Owner.WORK_RAM));
        }
    }

    @Test
    void anAddressOutsideTheBusBelongsToNobody() {
        assertThat(GameBoyMap.isVideo(-1)).isFalse();
        assertThat(GameBoyMap.isSound(0x10000)).isFalse();
    }
}
