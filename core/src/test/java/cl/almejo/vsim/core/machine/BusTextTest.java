package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.logic.LogicValue;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalLong;

import static org.assertj.core.api.Assertions.assertThat;

/** A bus value typed in the test table, and how a test takes it. */
class BusTextTest {

    @Test
    void hexComesWithAPrefixOrASuffix() {
        assertThat(BusText.parse("0x1F", 8)).isEqualTo(OptionalLong.of(0x1F));
        assertThat(BusText.parse("0X1f", 8)).isEqualTo(OptionalLong.of(0x1F));
        assertThat(BusText.parse("1F h", 8)).isEqualTo(OptionalLong.of(0x1F));
        assertThat(BusText.parse(" 1fH ", 8)).isEqualTo(OptionalLong.of(0x1F));
    }

    @Test
    void plainDigitsAreDecimalAndZeroBIsBinary() {
        assertThat(BusText.parse("10", 8)).isEqualTo(OptionalLong.of(10));
        assertThat(BusText.parse("0b101", 8)).isEqualTo(OptionalLong.of(5));
    }

    @Test
    void itReadsNumbersLikeAConstantOrABusInputPinDoes() {
        assertThat(BusText.parse("0b1010_0101", 8)).isEqualTo(OptionalLong.of(0xA5));
        assertThat(BusText.parse("0x_F_F", 8)).isEqualTo(OptionalLong.of(0xFF));
        assertThat(BusText.parse("0o17", 8)).isEqualTo(OptionalLong.of(15));
    }

    @Test
    void aValueThatDoesNotFitOrIsNotANumberIsRefused() {
        assertThat(BusText.parse("0x1F", 4)).isEmpty();
        assertThat(BusText.parse("16", 4)).isEmpty();
        assertThat(BusText.parse("0xZZ", 8)).isEmpty();
        assertThat(BusText.parse("", 8)).isEmpty();
        assertThat(BusText.parse("0x", 8)).isEmpty();
        assertThat(BusText.parse("-1", 8)).isEmpty();
    }

    @Test
    void formatWritesHexWithAsManyDigitsAsTheWidthNeeds() {
        assertThat(BusText.format(0x1F, 8)).isEqualTo("0x1F");
        assertThat(BusText.format(5, 3)).isEqualTo("0x5");
        assertThat(BusText.format(5, 9)).isEqualTo("0x005");
    }

    @Test
    void aBusValueSetsEveryInputBitFirstPinLowest() {
        MachineTest empty = MachineTest.empty("p1", "P", 2);
        MachineTest set = MachineTests.withInputBus(empty, 1, List.of("a", "b", "c"), 0b101);

        assertThat(set.columns().get(1).input("a")).isTrue();
        assertThat(set.columns().get(1).input("b")).isFalse();
        assertThat(set.columns().get(1).input("c")).isTrue();
        assertThat(set.columns().get(0)).isEqualTo(TestColumn.EMPTY);
        assertThat(MachineTests.withInputBus(set, 1, List.of("a", "b", "c"), 0)).isEqualTo(empty);
    }

    @Test
    void aBusValueSetsEveryExpectedBitAndNothingClearsThemAll() {
        MachineTest empty = MachineTest.empty("p1", "P", 1);
        MachineTest set = MachineTests.withExpectedBus(empty, 0, List.of("u", "v"), OptionalLong.of(2));

        assertThat(set.columns().get(0).expected("u")).isEqualTo(LogicValue.ZERO);
        assertThat(set.columns().get(0).expected("v")).isEqualTo(LogicValue.ONE);
        assertThat(MachineTests.withExpectedBus(set, 0, List.of("u", "v"), OptionalLong.empty())).isEqualTo(empty);
    }
}
