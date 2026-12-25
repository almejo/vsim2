package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.computer.gameboy.GameBoyDma;
import cl.almejo.vsim.core.computer.gameboy.GameBoySound;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;
import cl.almejo.vsim.core.simulation.GameBoyPartProblem;
import cl.almejo.vsim.core.simulation.GameBoyVideoProblem;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The DMG-CPU does what the four loose parts do together, edge by edge ({@link DmgCpuComparison} compares and fails by
 * itself). Each test also checks that its program did what it is for.
 */
class DmgCpuAgainstLoosePartsTest {

    private static final int DIVIDER_TICK_IS_ONE = 1200;

    private static long ram(DmgCpuComparison comparison, int address) {
        return comparison.chip().ram().word(address);
    }

    private static List<Enum<?>> causes(DmgCpuComparison comparison) {
        return comparison.chip().engine().snapshot().problems().stream()
                .filter(GameBoyPartProblem.class::isInstance).map(GameBoyPartProblem.class::cast)
                .filter(problem -> problem.componentId().equals(GameBoyConsoleRig.CHIP))
                .<Enum<?>>map(GameBoyPartProblem::cause).toList();
    }

    private static boolean hasSound(byte[] scope) {
        return IntStream.range(0, scope.length).anyMatch(index -> scope[index] != 0);
    }

    /** Runs until the video copies its byte number {@code copied} of a DMA. */
    private static void runToADma(DmgCpuComparison comparison, int copied) {
        for (int edge = 0; edge < 8_000; edge++) {
            GameBoyDma now = video(comparison).dma();
            if (now.phase() == GameBoyDma.Phase.COPYING && now.copied() == copied) {
                return;
            }
            comparison.run(1);
        }
        throw new AssertionError("no DMA");
    }

    private static GameBoyVideoState video(DmgCpuComparison comparison) {
        return comparison.state().video().video();
    }

    @ParameterizedTest
    @ValueSource(strings = {"04", "05", "06", "07"})
    void theTimerCountsAndInterruptsAtTheSameEdges(String control) {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.timer(control)).run(5_000);

        assertThat(ram(comparison, DmgCpuPrograms.COUNTER)).isPositive();
    }

    @Test
    void theTimerWrittenWhileItCountsIsTheSame() {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.timerWrittenWhileItCounts()).run(5_000);

        assertThat(ram(comparison, DmgCpuPrograms.COUNTER)).isPositive();
    }

    @Test
    void theGamepadIsReadAndInterruptsAtTheSameEdges() {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.gamepad()).run(60);
        for (int press = 0; press < 60; press++) {
            comparison.press(press % 2 == 0 ? 1 << press / 2 % 8 : 0).run(29 + press % 7);
        }
        // held and let go between two edges: the chip never sees it, nor does the loose system
        comparison.press(0xFF).press(0).run(40);

        assertThat(ram(comparison, DmgCpuPrograms.COUNTER)).isPositive();
    }

    @ParameterizedTest
    @ValueSource(strings = {"C1", "80"})
    void aDmaFromTheWorkRamAndFromTheVramCopiesTheSameBytesAtTheSameEdges(String source) {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.directMemoryAccess(source, "2C"))
                .run(12_000);

        assertThat(ram(comparison, DmgCpuPrograms.COUNTER)).isGreaterThan(20);
        assertThat(video(comparison).oam().get(0x9F)).isEqualTo(0x60);
        assertThat(causes(comparison)).doesNotContain(GameBoyVideoProblem.Cause.DMA_UNANSWERED,
                GameBoyCoreProblem.Cause.BUS_DURING_DMA_LOST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"FE", "E0", "FF"})
    void aDmaFromTheOamAndFromWhereNobodyAnswersIsTheSame(String source) {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.directMemoryAccess(source, "2C"))
                .run(8_000);

        assertThat(causes(comparison).contains(GameBoyVideoProblem.Cause.DMA_UNANSWERED))
                .isEqualTo(!source.equals("FE"));
    }

    /** Its ROM and its RAM, which is off here and answers all the same. */
    @ParameterizedTest
    @ValueSource(strings = {"01", "02", "7F", "A0"})
    void aDmaFromTheCartridgeIsTheSame(String source) {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.directMemoryAccess(source, "2C"))
                .run(8_000);

        assertThat(ram(comparison, DmgCpuPrograms.COUNTER)).isGreaterThan(20);
        assertThat(causes(comparison)).doesNotContain(GameBoyVideoProblem.Cause.DMA_UNANSWERED);
    }

    @Test
    void aProgramThatUsesTheBusDuringTheDmaLosesTheSameAccesses() {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.directMemoryAccess("C1", "08")).run(8_000);

        assertThat(causes(comparison)).contains(GameBoyCoreProblem.Cause.BUS_DURING_DMA_LOST);
    }

    @Test
    void withDetenerYAvisarItStopsAtTheSameAccess() {
        DmgCpuComparison comparison = DmgCpuComparison.stoppingAtUnansweredReads(
                DmgCpuPrograms.directMemoryAccess("C1", "08")).run(8_000);

        assertThat(causes(comparison)).contains(GameBoyCoreProblem.Cause.BUS_DURING_DMA);
        assertThat(comparison.state().core().state().mode()).isEqualTo(Sm83State.Mode.STOPPED_BY_PROBLEM);
    }

    @Test
    void theVideosInterruptsArriveAtTheSameEdgesForTwoFrames() {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.interrupts()).run(40_000);

        assertThat(ram(comparison, DmgCpuPrograms.COUNTER)).isEqualTo(2);
        assertThat(ram(comparison, DmgCpuPrograms.SEEN)).isPositive();
    }

    @Test
    void anInterruptAskedByWritingItsFlagComesBeforeTheNextInstruction() {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.interruptAskedByWritingItsFlag()).run(60);

        assertThat(ram(comparison, DmgCpuPrograms.SEEN)).as("served and back").isEqualTo(0x99);
        assertThat(ram(comparison, DmgCpuPrograms.COUNTER)).as("B when the interrupt was served").isZero();
    }

    @Test
    void theSoundAndItsDividerTickAreTheSame() {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.sound());
        Set<Integer> heard = new TreeSet<>();
        Set<Integer> steps = new TreeSet<>();
        for (int part = 0; part < 45; part++) {
            GameBoySound.State sound = comparison.run(1_000).state().sound().sound();
            steps.add(sound.frameStep());
            IntStream.range(0, 4).filter(channel -> hasSound(sound.scopeOf(channel))).forEach(heard::add);
        }

        assertThat(heard).as("channels heard").containsExactly(0, 1, 2, 3);
        assertThat(steps).as("steps of the frame sequencer").hasSize(8);
    }

    @Test
    void haltAndStopWaitTheSameCycles() {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.haltAndStop()).run(300);
        for (int press = 0; press < 20; press++) {
            comparison.press(press % 2 == 0 ? 0x10 : 0).run(211);
        }

        assertThat(ram(comparison, DmgCpuPrograms.COUNTER)).isPositive();
        assertThat(ram(comparison, DmgCpuPrograms.SEEN)).isGreaterThan(2);
    }

    @Test
    void theCartridgesRegistersAndRamTakeTheSameWrites() {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.cartridgeRam()).run(3_000);

        assertThat(ram(comparison, DmgCpuPrograms.COUNTER)).isPositive()
                .isEqualTo(ram(comparison, DmgCpuPrograms.SEEN));
        assertThat(ram(comparison, 0xC002)).as("the echo reads FF").isEqualTo(0xFF);
    }

    @Test
    void aResetInAnyMomentOfADmaIsTheSame() {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.directMemoryAccess("C1", "2C"));
        for (int copied : new int[] {0, 1, 2, 80, 158, 159}) {
            runToADma(comparison, copied);
            comparison.reset(true).run(1 + copied % 3).reset(false);
        }
        // and in the cycles around it: asked for, the bus handed over, just ended
        for (int after : new int[] {161, 162, 163, 164, 165, 218, 219, 220, 221, 222, 223, 224, 225, 226}) {
            runToADma(comparison, 0);
            comparison.run(after).reset(true).run(1).reset(false);
        }
        runToADma(comparison, 159);
        comparison.run(200);

        assertThat(video(comparison).oam().get(0x9F)).isEqualTo(0x60);
    }

    @Test
    void aResetThatMakesTheDividerTickFallIsTheSame() {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.sound()).run(DIVIDER_TICK_IS_ONE);
        int counter = comparison.state().system().registers().counter();
        assertThat(counter >> 10 & 1).isEqualTo(1);

        comparison.reset(true).run(1).reset(false).run(3_000);

        assertThat(comparison.state().system().registers().counter()).isPositive();
    }

    @Test
    void aResetThatComesAndGoesBetweenTwoEdgesChangesNothing() {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.interrupts());
        for (int round = 0; round < 60; round++) {
            comparison.run(7).reset(true).reset(false);
        }

        assertThat(comparison.state().system().registers().counter()).isGreaterThanOrEqualTo(60 * 7 - 1);
    }

    @ParameterizedTest
    @ValueSource(strings = {GameBoyConsoleRig.CLOCK, GameBoyConsoleRig.RESET, GameBoyConsoleRig.BUTTONS})
    void anUndefinedInputGivesTheSameProblems(String input) {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.gamepad()).run(100);
        int width = input.equals(GameBoyConsoleRig.BUTTONS) ? 8 : 1;
        comparison.set(input, Value.highImpedance(width));
        List<Enum<?>> undefined;
        if (input.equals(GameBoyConsoleRig.CLOCK)) {
            undefined = causes(comparison);
        } else {
            undefined = causes(comparison.run(30));
        }

        assertThat(undefined.isEmpty()).isEqualTo(input.equals(GameBoyConsoleRig.BUTTONS));
        comparison.set(input, Value.of(width, 0)).run(30);
        assertThat(causes(comparison)).isEmpty();
    }

    @Test
    void aConflictOnTheDataWiresStopsTheCoreAtTheSameRead() {
        DmgCpuComparison comparison = DmgCpuComparison.of(GameBoyProgram.main("00 00 C3 50 01").image()).run(20);
        comparison.set(GameBoyConsoleRig.OTHER, Value.of(8, 0x18)).run(20);

        assertThat(causes(comparison)).containsExactly(GameBoyCoreProblem.Cause.CONFLICT_READ);
        comparison.set(GameBoyConsoleRig.OTHER, Value.highImpedance(8)).reset(true).run(1).reset(false).run(20);
        assertThat(causes(comparison)).isEmpty();
    }

    @Test
    void aConflictOnTheDataWiresDuringADmaStoresTheSameAndWarns() {
        DmgCpuComparison comparison = DmgCpuComparison.of(DmgCpuPrograms.directMemoryAccess("C1", "2C"));
        runToADma(comparison, 20);
        comparison.set(GameBoyConsoleRig.OTHER, Value.of(8, 0x01)).run(10)
                .set(GameBoyConsoleRig.OTHER, Value.highImpedance(8)).run(400);

        assertThat(causes(comparison)).contains(GameBoyVideoProblem.Cause.DMA_UNDEFINED);
    }

    /** Programs nobody thought of: random bytes, buttons and resets, DMAs from anywhere too. */
    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20})
    void randomProgramsAreTheSame(long seed) {
        Random random = new Random(seed);
        byte[] image = DmgCpuPrograms.random(random);
        DmgCpuComparison comparison = seed % 2 == 0 ? DmgCpuComparison.of(image)
                : DmgCpuComparison.stoppingAtUnansweredReads(image);
        for (int round = 0; round < 12; round++) {
            comparison.press(random.nextInt(0x100));
            comparison.run(200 + random.nextInt(200));
            if (round % 4 == 3) {
                comparison.reset(true).run(1 + random.nextInt(2)).reset(false);
            }
        }

        assertThat(comparison.edge()).isGreaterThan(12 * 200);
    }

}
