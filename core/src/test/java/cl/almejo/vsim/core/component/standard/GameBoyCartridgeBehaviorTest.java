package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge;
import cl.almejo.vsim.core.simulation.GameBoyCartridgeProblem;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The «Cartucho Game Boy» on the bus: who it answers, when a write is taken, its problems. */
class GameBoyCartridgeBehaviorTest {

    private static final int BANK = 0x4000;
    private static final String HEADER = GameBoyCartridgeTypes.CONTROLLER_HEADER;

    private static byte[] mbc1Image(int banks) {
        byte[] image = new byte[banks * BANK];
        for (int bank = 0; bank < banks; bank++) {
            image[bank * BANK] = (byte) bank;
        }
        image[0x147] = 0x03;
        image[0x148] = (byte) Integer.numberOfTrailingZeros(banks / 2);
        image[0x149] = 0x02;
        return image;
    }

    private static List<GameBoyCartridgeProblem.Cause> causes(GameBoyCartridgeRig rig) {
        return rig.engine().snapshot().problems().stream().filter(GameBoyCartridgeProblem.class::isInstance)
                .map(problem -> ((GameBoyCartridgeProblem) problem).cause()).toList();
    }

    @Test
    void doIsZOutsideItsRangesAndWhenNothingReads() {
        GameBoyCartridgeRig rig = new GameBoyCartridgeRig(mbc1Image(4), HEADER);

        rig.set("A", 0x0000);
        assertThat(rig.net("DO")).as("RD = 0").isEqualTo(Value.highImpedance(8));
        for (int address : new int[]{0x8000, 0x9FFF, 0xC000, 0xFE00, 0xFF00, 0xFF80, 0xFFFF}) {
            rig.present(address);
            assertThat(rig.net("DO")).as("address %04X", address).isEqualTo(Value.highImpedance(8));
        }
        rig.present(0x4000);
        assertThat(rig.net("DO")).isEqualTo(Value.of(8, 1));
        rig.set("RD", 0);
        assertThat(rig.net("DO")).isEqualTo(Value.highImpedance(8));
    }

    @Test
    void aWriteTakesTheBankAtTheRisingEdgeOnlyWithWrUp() {
        GameBoyCartridgeRig rig = new GameBoyCartridgeRig(mbc1Image(4), HEADER);
        rig.set("A", 0x2000);
        rig.set("DI", 2);
        rig.edge();
        assertThat(rig.read(0x4000)).as("WR = 0").isEqualTo(1);

        rig.set("A", 0x2000);
        rig.set("WR", 1);
        assertThat(rig.shown().shown().switchableRomBank()).as("before the edge").isEqualTo(1);
        rig.engine().setInput("CLK", Value.ONE);
        rig.engine().advance(50);
        assertThat(rig.shown().shown().switchableRomBank()).as("at the rising edge").isEqualTo(2);
        rig.engine().setInput("CLK", Value.ZERO);
        rig.engine().advance(50);
        rig.set("DI", 3);
        rig.engine().setInput("CLK", Value.ONE);
        rig.engine().advance(50);
        rig.engine().setInput("CLK", Value.ZERO);
        rig.set("WR", 0);

        assertThat(rig.read(0x4000)).isEqualTo(3);
    }

    @Test
    void aReadAndAWriteTogetherAreNoAccessAndAProblem() {
        GameBoyCartridgeRig rig = new GameBoyCartridgeRig(mbc1Image(4), HEADER);
        rig.set("A", 0x2000);
        rig.set("DI", 2);
        rig.set("RD", 1);
        rig.set("WR", 1);
        rig.edge();

        assertThat(rig.shown().shown().switchableRomBank()).isEqualTo(1);
    }

    @Test
    void theRamIsReadAndWrittenThroughTheBus() {
        GameBoyCartridgeRig rig = new GameBoyCartridgeRig(mbc1Image(4), HEADER);
        assertThat(rig.read(0xA000)).as("disabled").isEqualTo(0xFF);
        rig.write(0x0000, 0x0A);
        rig.write(0xA010, 0x5C);

        assertThat(rig.read(0xA010)).isEqualTo(0x5C);
        rig.write(0x0000, 0x00);
        assertThat(rig.read(0xA010)).isEqualTo(0xFF);
    }

    @Test
    void aResetPutsTheRegistersBackButKeepsTheRam() {
        GameBoyCartridgeRig rig = new GameBoyCartridgeRig(mbc1Image(4), HEADER);
        rig.write(0x0000, 0x0A);
        rig.write(0xA000, 0x42);
        rig.write(0x2000, 3);

        rig.set("RST", 1);
        rig.edge();
        rig.set("RST", 0);

        assertThat(rig.read(0x4000)).isEqualTo(1);
        rig.write(0x0000, 0x0A);
        assertThat(rig.read(0xA000)).isEqualTo(0x42);
    }

    @Test
    void aWriteWhileResettingIsLost() {
        GameBoyCartridgeRig rig = new GameBoyCartridgeRig(mbc1Image(4), HEADER);
        rig.set("RST", 1);
        rig.write(0x2000, 3);
        rig.set("RST", 0);

        assertThat(rig.read(0x4000)).isEqualTo(1);
    }

    @Test
    void theControllerParameterOverridesTheHeader() {
        GameBoyCartridgeRig rig = new GameBoyCartridgeRig(mbc1Image(4), GameBoyCartridgeTypes.CONTROLLER_MBC5);
        rig.write(0x2000, 0);

        assertThat(rig.read(0x4000)).as("MBC5 has no 0 to 1 rule").isZero();
        assertThat(rig.shown().shown().controller()).isEqualTo(GameBoyCartridge.Controller.MBC5);
    }

    @Test
    void theVisibleStateKeepsTheBanksTheRegistersAndTheLastWrite() {
        GameBoyCartridgeRig rig = new GameBoyCartridgeRig(mbc1Image(4), HEADER);
        rig.write(0x2000, 0x03);

        GameBoyCartridge.Shown shown = rig.shown().shown();

        assertThat(shown.switchableRomBank()).isEqualTo(3);
        assertThat(shown.registers().lastAddress()).isEqualTo(0x2000);
        assertThat(shown.registers().lastValue()).isEqualTo(3);
        assertThat(shown.header().typeName()).isEqualTo("MBC1+RAM+BATTERY");
    }

    @Test
    void savingAndRestoringTheStateBringsBackRegistersAndRam() {
        GameBoyCartridgeRig rig = new GameBoyCartridgeRig(mbc1Image(4), HEADER);
        rig.write(0x0000, 0x0A);
        rig.write(0xA000, 0x11);
        var saved = rig.engine().snapshot();
        rig.write(0xA000, 0x22);
        rig.write(0x2000, 2);

        assertThat(saved.componentState(GameBoyCartridgeRig.CARTRIDGE)).isNotEqualTo(rig.shown());
    }

    // Problems

    @Test
    void anImageWithAnUnsupportedControllerIsAWarningButStillAnswers() {
        byte[] image = mbc1Image(4);
        image[0x147] = 0x05;
        GameBoyCartridgeRig rig = new GameBoyCartridgeRig(image, HEADER);

        assertThat(causes(rig)).contains(GameBoyCartridgeProblem.Cause.UNSUPPORTED_CONTROLLER);
        assertThat(rig.read(0x4000)).isEqualTo(1);
        assertThat(rig.engine().snapshot().problems()).filteredOn(GameBoyCartridgeProblem.class::isInstance)
                .allMatch(problem -> ((GameBoyCartridgeProblem) problem).isWarning());
    }

    @Test
    void aSupportedImageHasNoProblem() {
        assertThat(causes(new GameBoyCartridgeRig(mbc1Image(4), HEADER))).isEmpty();
    }

    @Test
    void noImageIsAWarningAndReadsFf() {
        GameBoyCartridgeRig rig = new GameBoyCartridgeRig(new byte[0], HEADER);

        assertThat(causes(rig)).containsExactly(GameBoyCartridgeProblem.Cause.NO_IMAGE);
        assertThat(rig.read(0x0100)).isEqualTo(0xFF);
    }

    @Test
    void anImageShorterThanItsHeaderSaysIsAWarning() {
        byte[] image = new byte[0x2000];
        image[0x147] = 0x01;
        image[0x148] = 0x04;
        image[0x1FFF] = 0x01;
        GameBoyCartridgeRig rig = new GameBoyCartridgeRig(image, HEADER);

        assertThat(causes(rig)).containsExactly(GameBoyCartridgeProblem.Cause.SHORTER_THAN_HEADER);
    }

    @Test
    void anUndefinedClockResetOrAccessIsAWarningUntilItIsDefinedAgain() {
        GameBoyCartridgeRig rig = new GameBoyCartridgeRig(mbc1Image(4), HEADER);

        rig.set("CLK", Value.highImpedance(1));
        assertThat(causes(rig)).containsExactly(GameBoyCartridgeProblem.Cause.UNDEFINED_CLOCK);
        rig.set("A", Value.highImpedance(16));
        rig.set("RD", 1);
        rig.set("CLK", 0);
        rig.edge();
        assertThat(causes(rig)).containsExactly(GameBoyCartridgeProblem.Cause.UNDEFINED_ACCESS);
        rig.set("A", 0x4000);
        rig.edge();
        assertThat(causes(rig)).isEmpty();
        rig.set("RST", Value.highImpedance(1));
        rig.edge();
        assertThat(causes(rig)).containsExactly(GameBoyCartridgeProblem.Cause.UNDEFINED_RESET);
    }

    @Test
    void aBusLetGoIsNoAccessAndNoProblem() {
        GameBoyCartridgeRig rig = new GameBoyCartridgeRig(mbc1Image(4), HEADER);
        rig.set("A", Value.highImpedance(16));
        rig.set("RD", Value.HIGH_IMPEDANCE);
        rig.set("WR", Value.HIGH_IMPEDANCE);
        rig.edge();

        assertThat(causes(rig)).isEmpty();
    }
}
