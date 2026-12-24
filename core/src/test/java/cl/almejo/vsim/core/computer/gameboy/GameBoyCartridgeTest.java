package cl.almejo.vsim.core.computer.gameboy;

import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge.Choice;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge.Controller;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The cartridge's model: header, banking of each controller, RAM enable (spec 2026-12-23 §1 and §5). */
class GameBoyCartridgeTest {

    private static final int SWITCHABLE = 0x4000;
    private static final int FIXED = 0x0000;
    private static final int RAM = 0xA000;
    private static final int NO_RAM = 0;
    private static final int RAM_8K = 2;

    private static GameBoyCartridge cartridge(int banks, int typeCode, int ramCode) {
        return new GameBoyCartridge(CartridgeImages.image(banks, typeCode, ramCode), Choice.HEADER);
    }

    private static int switchableBank(GameBoyCartridge cartridge) {
        return cartridge.read(SWITCHABLE) | cartridge.read(SWITCHABLE + 1) << 8;
    }

    // Header

    @Test
    void theHeaderGivesTheTitleTheTypeAndTheSizes() {
        GameBoyCartridge.Header header = GameBoyCartridge.parseHeader(
                CartridgeImages.image(8, 0x03, 3, "MY GAME"));

        assertThat(header.present()).isTrue();
        assertThat(header.title()).isEqualTo("MY GAME");
        assertThat(header.typeCode()).isEqualTo(0x03);
        assertThat(header.typeName()).isEqualTo("MBC1+RAM+BATTERY");
        assertThat(header.detected()).isEqualTo(Controller.MBC1);
        assertThat(header.romBytes()).isEqualTo(8 * 0x4000);
        assertThat(header.ramBytes()).isEqualTo(32 * 1024);
    }

    @Test
    void theSizeCodesFollowPanDocs() {
        assertThat(GameBoyCartridge.parseHeader(CartridgeImages.image(2, 0, 0)).romBytes()).isEqualTo(32 * 1024);
        assertThat(GameBoyCartridge.parseHeader(CartridgeImages.image(512, 0x19, 0)).romBytes())
                .isEqualTo(8 * 1024 * 1024);
        assertThat(GameBoyCartridge.parseHeader(CartridgeImages.image(2, 0, 0)).ramBytes()).isZero();
        assertThat(GameBoyCartridge.parseHeader(CartridgeImages.image(2, 0, 1)).ramBytes()).isZero();
        assertThat(GameBoyCartridge.parseHeader(CartridgeImages.image(2, 0, 4)).ramBytes()).isEqualTo(128 * 1024);
        assertThat(GameBoyCartridge.parseHeader(CartridgeImages.image(2, 0, 5)).ramBytes()).isEqualTo(64 * 1024);
    }

    @Test
    void theControllerOfEachTypeCode() {
        assertThat(detected(0x00)).isEqualTo(Controller.NONE);
        assertThat(detected(0x08)).isEqualTo(Controller.NONE);
        assertThat(detected(0x09)).isEqualTo(Controller.NONE);
        for (int code : new int[]{0x01, 0x02, 0x03}) {
            assertThat(detected(code)).as("%02X", code).isEqualTo(Controller.MBC1);
        }
        for (int code : new int[]{0x0F, 0x10, 0x11, 0x12, 0x13}) {
            assertThat(detected(code)).as("%02X", code).isEqualTo(Controller.MBC3);
        }
        for (int code : new int[]{0x19, 0x1A, 0x1B, 0x1C, 0x1D, 0x1E}) {
            assertThat(detected(code)).as("%02X", code).isEqualTo(Controller.MBC5);
        }
        for (int code : new int[]{0x05, 0x06, 0x0B, 0x20, 0x22, 0xFC, 0xFF, 0x42}) {
            assertThat(detected(code)).as("%02X", code).isEqualTo(Controller.UNSUPPORTED);
        }
    }

    private static Controller detected(int typeCode) {
        return GameBoyCartridge.parseHeader(CartridgeImages.image(2, typeCode, 0)).detected();
    }

    @Test
    void anImageTooShortForAHeaderHasNone() {
        GameBoyCartridge.Header header = GameBoyCartridge.parseHeader(new byte[0x100]);

        assertThat(header.present()).isFalse();
        assertThat(header.title()).isEmpty();
        assertThat(header.romBytes()).isEqualTo(32 * 1024);
    }

    @Test
    void aForcedControllerOverridesTheHeader() {
        GameBoyCartridge forced = new GameBoyCartridge(CartridgeImages.image(8, 0x00, 0), Choice.MBC5);
        forced.write(0x2000, 3);

        assertThat(forced.controller()).isEqualTo(Controller.MBC5);
        assertThat(switchableBank(forced)).isEqualTo(3);
        assertThat(new GameBoyCartridge(CartridgeImages.image(8, 0x01, 0), Choice.NONE).controller())
                .isEqualTo(Controller.NONE);
        assertThat(new GameBoyCartridge(CartridgeImages.image(8, 0x01, 0), Choice.HEADER).controller())
                .isEqualTo(Controller.MBC1);
    }

    // No controller

    @Test
    void withoutAControllerTheRomIsFlatAndWritesDoNothing() {
        GameBoyCartridge plain = cartridge(2, 0x00, NO_RAM);
        plain.write(0x2000, 0);
        plain.write(0x4000, 1);

        assertThat(plain.read(FIXED)).isZero();
        assertThat(switchableBank(plain)).isEqualTo(1);
        assertThat(plain.read(RAM)).as("no RAM, open bus").isEqualTo(0xFF);
    }

    @Test
    void romAndRamWithoutAControllerAlwaysHasItsRam() {
        GameBoyCartridge plain = cartridge(2, 0x08, RAM_8K);
        plain.write(RAM + 5, 0x77);

        assertThat(plain.read(RAM + 5)).isEqualTo(0x77);
    }

    // MBC1

    @Test
    void mbc1ZeroBecomesOneOnAllFiveBits() {
        GameBoyCartridge mbc1 = cartridge(64, 0x01, NO_RAM);

        assertThat(switchableBank(mbc1)).as("at start").isEqualTo(1);
        mbc1.write(0x2000, 0);
        assertThat(switchableBank(mbc1)).isEqualTo(1);
        mbc1.write(0x2000, 0x20);
        assertThat(switchableBank(mbc1)).as("bits above 5 are not seen").isEqualTo(1);
        mbc1.write(0x2000, 0x05);
        assertThat(switchableBank(mbc1)).isEqualTo(5);
        mbc1.write(0x3FFF, 0x1F);
        assertThat(switchableBank(mbc1)).isEqualTo(31);
    }

    @Test
    void mbc1TheSecondRegisterGivesBitsFiveAndSixOfTheBank() {
        GameBoyCartridge mbc1 = cartridge(128, 0x01, NO_RAM);
        mbc1.write(0x4000, 0x02);
        mbc1.write(0x2000, 0x03);

        assertThat(switchableBank(mbc1)).isEqualTo(0x43);
        mbc1.write(0x2000, 0x00);
        assertThat(switchableBank(mbc1)).as("0x40 is read as 0x41").isEqualTo(0x41);
        mbc1.write(0x4000, 0xFE);
        mbc1.write(0x2000, 0x01);
        assertThat(switchableBank(mbc1)).as("only two bits").isEqualTo(0x41);
    }

    @Test
    void mbc1ModeZeroKeepsBankZeroAtTheStartAndModeOneUsesTheSecondRegister() {
        GameBoyCartridge mbc1 = cartridge(128, 0x01, NO_RAM);
        mbc1.write(0x4000, 0x01);

        assertThat(mbc1.read(FIXED)).as("mode 0").isZero();
        mbc1.write(0x6000, 0x01);
        assertThat(mbc1.read(FIXED)).as("mode 1").isEqualTo(32);
        mbc1.write(0x6000, 0x00);
        assertThat(mbc1.read(FIXED)).isZero();
        assertThat(mbc1.registers().mode()).isZero();
    }

    @Test
    void mbc1BanksAreMaskedToTheRomSize() {
        GameBoyCartridge mbc1 = cartridge(8, 0x01, NO_RAM);
        mbc1.write(0x2000, 0x0B);

        assertThat(switchableBank(mbc1)).isEqualTo(3);
        mbc1.write(0x2000, 0x08);
        assertThat(switchableBank(mbc1)).as("8 of 8 banks wraps to bank 0").isZero();
    }

    @Test
    void mbc1RamIsEnabledByANibbleAOnly() {
        GameBoyCartridge mbc1 = cartridge(4, 0x03, RAM_8K);

        mbc1.write(RAM, 0x42);
        assertThat(mbc1.read(RAM)).as("disabled reads FF").isEqualTo(0xFF);
        assertThat(mbc1.ramEnabled()).isFalse();
        mbc1.write(0x0000, 0x0A);
        assertThat(mbc1.ramEnabled()).isTrue();
        assertThat(mbc1.read(RAM)).as("the disabled write was ignored").isZero();
        mbc1.write(RAM, 0x42);
        assertThat(mbc1.read(RAM)).isEqualTo(0x42);
        mbc1.write(0x1FFF, 0xFA);
        assertThat(mbc1.ramEnabled()).as("only the low nibble counts").isTrue();
        mbc1.write(0x0000, 0x00);
        assertThat(mbc1.read(RAM)).isEqualTo(0xFF);
        mbc1.write(0x0000, 0x0A);
        assertThat(mbc1.read(RAM)).as("the RAM kept its byte").isEqualTo(0x42);
        mbc1.write(0x0000, 0x0B);
        assertThat(mbc1.ramEnabled()).isFalse();
    }

    @Test
    void mbc1RamBanksFollowTheSecondRegisterOnlyInModeOne() {
        GameBoyCartridge mbc1 = cartridge(4, 0x03, 3);
        mbc1.write(0x0000, 0x0A);
        mbc1.write(RAM, 0x10);
        mbc1.write(0x4000, 0x02);
        mbc1.write(RAM, 0x20);
        assertThat(mbc1.read(RAM)).as("mode 0 stays on bank 0").isEqualTo(0x20);
        mbc1.write(0x6000, 0x01);
        assertThat(mbc1.ramBank()).isEqualTo(2);
        assertThat(mbc1.read(RAM)).isZero();
        mbc1.write(RAM, 0x30);
        mbc1.write(0x4000, 0x00);
        assertThat(mbc1.read(RAM)).isEqualTo(0x20);
        mbc1.write(0x6000, 0x00);
        mbc1.write(0x4000, 0x02);
        assertThat(mbc1.read(RAM)).isEqualTo(0x20);
    }

    // MBC3

    @Test
    void mbc3HasSevenBitBanksAndZeroBecomesOne() {
        GameBoyCartridge mbc3 = cartridge(128, 0x13, RAM_8K);

        assertThat(switchableBank(mbc3)).isEqualTo(1);
        mbc3.write(0x2000, 0x00);
        assertThat(switchableBank(mbc3)).isEqualTo(1);
        mbc3.write(0x2000, 0x45);
        assertThat(switchableBank(mbc3)).isEqualTo(0x45);
        mbc3.write(0x2000, 0xFF);
        assertThat(switchableBank(mbc3)).as("seven bits").isEqualTo(0x7F);
        mbc3.write(0x4000, 0x01);
        assertThat(mbc3.read(FIXED)).as("the second register never moves bank 0").isZero();
    }

    @Test
    void mbc3BanksAreMaskedToTheRomSize() {
        GameBoyCartridge mbc3 = cartridge(16, 0x11, NO_RAM);
        mbc3.write(0x2000, 0x13);

        assertThat(switchableBank(mbc3)).isEqualTo(3);
    }

    @Test
    void mbc3RamBanksAndTheClockRegistersReadFf() {
        GameBoyCartridge mbc3 = cartridge(4, 0x13, 3);
        mbc3.write(0x0000, 0x0A);
        mbc3.write(0x4000, 0x00);
        mbc3.write(RAM, 0x11);
        mbc3.write(0x4000, 0x03);
        mbc3.write(RAM, 0x33);
        mbc3.write(0x4000, 0x00);
        assertThat(mbc3.read(RAM)).isEqualTo(0x11);
        mbc3.write(0x4000, 0x03);
        assertThat(mbc3.read(RAM)).isEqualTo(0x33);

        mbc3.write(0x4000, 0x08);
        assertThat(mbc3.read(RAM)).as("the clock is not built: FF").isEqualTo(0xFF);
        mbc3.write(RAM, 0x99);
        mbc3.write(0x4000, 0x03);
        assertThat(mbc3.read(RAM)).as("a write to the clock never reaches the RAM").isEqualTo(0x33);
        mbc3.write(0x6000, 0x00);
        mbc3.write(0x6000, 0x01);
        assertThat(mbc3.read(SWITCHABLE)).as("the latch does nothing").isEqualTo(1);
    }

    // MBC5

    @Test
    void mbc5ZeroStaysZeroAndTheNinthBitComesFromTheOtherRegister() {
        GameBoyCartridge mbc5 = cartridge(512, 0x19, NO_RAM);
        mbc5.write(0x2000, 0x00);

        assertThat(switchableBank(mbc5)).as("no 0 to 1 rule").isZero();
        mbc5.write(0x2000, 0xFF);
        assertThat(switchableBank(mbc5)).isEqualTo(0xFF);
        mbc5.write(0x3000, 0x01);
        assertThat(switchableBank(mbc5)).isEqualTo(0x1FF);
        mbc5.write(0x2FFF, 0x02);
        assertThat(switchableBank(mbc5)).isEqualTo(0x102);
        mbc5.write(0x3FFF, 0xFE);
        assertThat(switchableBank(mbc5)).as("only bit 0 of the high register").isEqualTo(0x002);
    }

    @Test
    void mbc5BanksAreMaskedToTheRomSizeAndRamHasSixteenBanks() {
        GameBoyCartridge mbc5 = cartridge(64, 0x1A, 4);
        mbc5.write(0x2000, 0x47);
        assertThat(switchableBank(mbc5)).isEqualTo(7);

        mbc5.write(0x0000, 0x0A);
        mbc5.write(0x4000, 0x0F);
        assertThat(mbc5.ramBank()).isEqualTo(15);
        mbc5.write(RAM, 0x5A);
        mbc5.write(0x4000, 0x00);
        assertThat(mbc5.read(RAM)).isZero();
        mbc5.write(0x4000, 0x0F);
        assertThat(mbc5.read(RAM)).isEqualTo(0x5A);
    }

    @Test
    void mbc5IgnoresTheRumbleBit() {
        GameBoyCartridge rumble = cartridge(4, 0x1E, 3);
        rumble.write(0x0000, 0x0A);
        rumble.write(0x4000, 0x08 | 0x01);

        assertThat(rumble.ramBank()).isEqualTo(1);
    }

    // The rest

    @Test
    void anUnsupportedControllerShowsBankZeroAndOneAndIgnoresWrites() {
        GameBoyCartridge mbc2 = cartridge(8, 0x05, NO_RAM);
        mbc2.write(0x2100, 0x05);

        assertThat(mbc2.controller()).isEqualTo(Controller.UNSUPPORTED);
        assertThat(mbc2.read(FIXED)).isZero();
        assertThat(switchableBank(mbc2)).isEqualTo(1);
    }

    @Test
    void theLastWriteToARegisterIsKeptAndAResetPutsTheRegistersBack() {
        GameBoyCartridge mbc1 = cartridge(8, 0x03, RAM_8K);
        assertThat(mbc1.registers().lastAddress()).isEqualTo(-1);

        mbc1.write(0x2000, 0x03);
        mbc1.write(0x0000, 0x0A);

        assertThat(mbc1.registers().lastAddress()).isZero();
        assertThat(mbc1.registers().lastValue()).isEqualTo(0x0A);
        mbc1.resetRegisters();
        assertThat(switchableBank(mbc1)).isEqualTo(1);
        assertThat(mbc1.ramEnabled()).isFalse();
        assertThat(mbc1.registers().lastAddress()).isEqualTo(-1);
    }

    @Test
    void theBytesOfTheBusOutsideTheCartridgeAreNotItsOwn() {
        assertThat(GameBoyCartridge.answers(0x0000)).isTrue();
        assertThat(GameBoyCartridge.answers(0x7FFF)).isTrue();
        assertThat(GameBoyCartridge.answers(0xA000)).isTrue();
        assertThat(GameBoyCartridge.answers(0xBFFF)).isTrue();
        assertThat(GameBoyCartridge.answers(0x8000)).isFalse();
        assertThat(GameBoyCartridge.answers(0xC000)).isFalse();
        assertThat(GameBoyCartridge.answers(0xFF00)).isFalse();
    }

    @Test
    void theTrailingZerosOfAnImageReadAsZerosAndAnImageWithoutBytesReadsFf() {
        byte[] shortImage = new byte[0x200];
        shortImage[0x147] = 0x01;
        shortImage[0x148] = 0x02;
        GameBoyCartridge cartridge = new GameBoyCartridge(shortImage, Choice.HEADER);

        assertThat(cartridge.read(0x7FFF)).isZero();
        assertThat(new GameBoyCartridge(new byte[0], Choice.HEADER).read(0x0100)).isEqualTo(0xFF);
    }
}
