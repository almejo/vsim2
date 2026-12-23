package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.PinDirection;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** How a net resolves the values its pins drive, including a pin whose drive is still on its way. */
class RuntimeNetTest {

    private static PinState output(int width, Value driven) {
        PinState pin = new PinState(null, 0, PinSpec.output("out", 0, 0, width), null);
        pin.driven = driven;
        return pin;
    }

    private static PinState input(int width) {
        return new PinState(null, 0, PinSpec.input("in", 0, 0, width), null);
    }

    private static PinState transitioning(int width, Value driven) {
        PinState pin = output(width, driven);
        pin.pendingDrives = 1;
        return pin;
    }

    /** A pin whose drives in flight end at {@code headingTo}, the value of the last one to arrive. */
    private static PinState transitioning(int width, Value driven, Value headingTo) {
        PinState pin = transitioning(width, driven);
        pin.headingTo = headingTo;
        return pin;
    }

    private static RuntimeNet net(int width, PinState... pins) {
        RuntimeNet net = new RuntimeNet("n", width, false);
        for (PinState pin : pins) {
            net.add(pin);
        }
        return net;
    }

    @Test
    void startsAtHighImpedanceAndReportsWhetherItChanged() {
        RuntimeNet net = net(1, output(1, Value.ONE), input(1));

        assertThat(net.value).isEqualTo(Value.HIGH_IMPEDANCE);
        assertThat(net.resolve(0)).isTrue();
        assertThat(net.value).isEqualTo(Value.ONE);
        assertThat(net.resolve(1)).isFalse();
    }

    @Test
    void highImpedanceDriversYieldAndInputsDoNotCount() {
        RuntimeNet net = net(4, output(4, Value.highImpedance(4)), output(4, Value.of(4, 0b1010)), input(4));

        net.resolve(0);

        assertThat(net.value).isEqualTo(Value.of(4, 0b1010));
    }

    @Test
    void disagreeingDriversConflictFromTheTimeTheyFirstDisagree() {
        PinState first = output(1, Value.ONE);
        PinState second = output(1, Value.ZERO);
        RuntimeNet net = net(1, first, second);

        net.resolve(7);
        assertThat(net.value.conflict()).isTrue();
        assertThat(net.conflictSince).isEqualTo(7);
        net.resolve(9);
        assertThat(net.conflictSince).as("still the first time").isEqualTo(7);

        second.driven = Value.ONE;
        net.resolve(11);
        assertThat(net.value).isEqualTo(Value.ONE);
        assertThat(net.conflictSince).isEqualTo(-1);
    }

    @Test
    void aPinWithADrivePendingOnlyFillsTheBitsNobodyDrives() {
        RuntimeNet net = net(4, output(4, new Value(4, 0b0001, 0b1100, false)),
                transitioning(4, new Value(4, 0b1110, 0b0001, false)));

        net.resolve(0);

        assertThat(net.value).as("bits 2 and 3 come from the pending pin, bits 0 and 1 from the stable one")
                .isEqualTo(new Value(4, 0b1101, 0b0000, false));
        assertThat(net.value.conflict()).isFalse();
    }

    @Test
    void aPinWithADrivePendingNeverConflictsWithAStableOne() {
        RuntimeNet net = net(1, output(1, Value.ONE), transitioning(1, Value.ZERO));

        net.resolve(0);

        assertThat(net.value).isEqualTo(Value.ONE);
    }

    @Test
    void pendingPinsAloneFillInOrderAndNeverConflict() {
        RuntimeNet net = net(1, transitioning(1, Value.ONE), transitioning(1, Value.ZERO));

        net.resolve(0);

        assertThat(net.value).as("the first pending pin fills the bit; a pending disagreement is no conflict yet")
                .isEqualTo(Value.ONE);
    }

    @Test
    void aPinHeadingToAValueThatDisagreesWithTheSettledOneCountsAsSettledNow() {
        RuntimeNet net = net(1, output(1, Value.ONE), transitioning(1, Value.ZERO, Value.ZERO));

        net.resolve(4);

        assertThat(net.value.conflict()).as("it is not letting go of the net: its 0 fights the 1 now").isTrue();
        assertThat(net.conflictSince).isEqualTo(4);
    }

    @Test
    void aPinThatCountsAsSettledShowsTheValueItDrivesNow() {
        RuntimeNet net = net(1, output(1, Value.ONE), transitioning(1, Value.ONE, Value.ZERO));

        net.resolve(0);

        assertThat(net.value).as("its 0 is still on its way; today it drives 1, like the settled pin")
                .isEqualTo(Value.ONE);
    }

    @Test
    void aPinLettingGoOfTheNetNeverConflicts() {
        RuntimeNet net = net(1, output(1, Value.ONE), transitioning(1, Value.ZERO, Value.HIGH_IMPEDANCE));

        net.resolve(0);

        assertThat(net.value).as("a bus handoff: the pin heading to Z yields at once").isEqualTo(Value.ONE);
    }

    @Test
    void aPinHeadingToTheSettledValueNeverConflicts() {
        RuntimeNet net = net(1, output(1, Value.ONE), transitioning(1, Value.ZERO, Value.ONE));

        net.resolve(0);

        assertThat(net.value).isEqualTo(Value.ONE);
    }

    @Test
    void aPinThatChangedCourseCountsAsSettledEvenHeadingToTheSettledValue() {
        PinState changing = transitioning(1, Value.ZERO, Value.ONE);
        changing.changedCourse = true;
        RuntimeNet net = net(1, output(1, Value.ONE), changing);

        net.resolve(0);

        assertThat(net.value.conflict()).as("its input changes faster than its delay: it is not letting go").isTrue();
    }

    @Test
    void aPinThatChangedCourseStillYieldsWhenHeadingToHighImpedance() {
        PinState changing = transitioning(1, Value.ZERO, Value.HIGH_IMPEDANCE);
        changing.changedCourse = true;
        RuntimeNet net = net(1, output(1, Value.ONE), changing);

        net.resolve(0);

        assertThat(net.value).isEqualTo(Value.ONE);
    }

    @Test
    void twoPinsHeadingToDisagreeingValuesCountAsSettledNow() {
        RuntimeNet net = net(1, transitioning(1, Value.ONE, Value.ONE), transitioning(1, Value.ZERO, Value.ZERO));

        net.resolve(0);

        assertThat(net.value.conflict()).as("both always in flight must not hide the short they make").isTrue();
    }

    @Test
    void aPinHeadingToBitsNobodyElseDrivesNeverConflicts() {
        RuntimeNet net = net(4, output(4, new Value(4, 0b0001, 0b1100, false)),
                transitioning(4, new Value(4, 0b0110, 0b0000, false), new Value(4, 0b1100, 0b0011, false)));

        net.resolve(0);

        assertThat(net.value).as("it heads to bits 2 and 3 only, which nobody else drives; meanwhile it fills them")
                .isEqualTo(new Value(4, 0b0101, 0b0000, false));
    }

    @Test
    void anyMixOfPinsResolvesAsTheWholeRuleSays() {
        Random random = new Random(20261223);
        for (int round = 0; round < 50_000; round++) {
            int width = 1 + random.nextInt(3);
            PinState[] pins = new PinState[random.nextInt(4)];
            for (int index = 0; index < pins.length; index++) {
                pins[index] = output(width, randomValue(random, width));
                pins[index].pendingDrives = random.nextInt(2);
                pins[index].headingTo = randomValue(random, width);
                pins[index].changedCourse = random.nextBoolean();
            }
            RuntimeNet net = net(width, pins);
            RuntimeNet reference = net(width, pins);
            for (int time = 0; time < 3; time++) {
                String situation = "round " + round + ", time " + time;
                assertThat(net.resolve(time)).as(situation).isEqualTo(reference.resolveSeveral(time));
                assertThat(net.value).as(situation).isEqualTo(reference.value);
                assertThat(net.conflictSince).as(situation).isEqualTo(reference.conflictSince);
                if (pins.length > 0) {
                    pins[random.nextInt(pins.length)].driven = randomValue(random, width);
                }
            }
        }
    }

    /** All in Z half of the time, as the pins of a bus; else any bits, some in Z, seldom with the conflict mark. */
    private static Value randomValue(Random random, int width) {
        return random.nextBoolean() ? Value.highImpedance(width)
                : new Value(width, random.nextLong(), random.nextLong() & random.nextLong(), random.nextInt(8) == 0);
    }

    @Test
    void aNetWithMismatchedWidthsStaysAtHighImpedance() {
        RuntimeNet net = new RuntimeNet("n", 2, true);
        net.add(output(2, Value.of(2, 0b11)));

        assertThat(net.resolve(0)).isFalse();
        assertThat(net.value).isEqualTo(Value.highImpedance(2));
    }

    @Test
    void sortsItsPinsIntoDriversAndInputs() {
        PinState output = output(1, Value.ONE);
        PinState input = input(1);
        PinState both = new PinState(null, 0,
                new PinSpec("io", new GridPoint(0, 0), PinDirection.BIDIRECTIONAL, 1), null);
        RuntimeNet net = net(1, output, input, both);

        assertThat(net.pins).containsExactly(output, input, both);
        assertThat(net.drivers).containsExactly(output, both);
        assertThat(net.inputs).containsExactly(input, both);
    }
}
