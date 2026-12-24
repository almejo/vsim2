package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.VisibleState.Cpu6502State;
import cl.almejo.vsim.core.component.VisibleState.Cpu6502State.Register;
import cl.almejo.vsim.core.computer.w65c02.W65c02State;
import cl.almejo.vsim.core.simulation.Cpu6502Problem;
import cl.almejo.vsim.core.simulation.Cpu6502Problem.Cause;
import cl.almejo.vsim.core.simulation.FlatCircuit;
import cl.almejo.vsim.core.simulation.FlatComponent;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The part on a real bus: a RAM and a ROM of VSim share its D. */
class Cpu6502BehaviorTest {

    private static final int RESET_CYCLES = 7;
    /** LDA #$48 · STA $10 · INC $10 · LDX $10 · STX $11 · JSR $8010 · BRA itself; at 8010 PHA · PLA · RTS. */
    private static final String PROGRAM = "A9 48 85 10 E6 10 A6 10 86 11 20 10 80 80 FE EA 48 68 60";
    private static final int PROGRAM_CYCLES = 2 + 3 + 5 + 3 + 3 + 6 + 3 + 4 + 6;
    private static final long HISTORY_BYTES = 64L * 1024 * 1024;

    private static Cpu6502Rig started(String program) {
        Cpu6502Rig rig = new Cpu6502Rig(program);
        rig.cycles(RESET_CYCLES);
        return rig;
    }

    @Test
    void aProgramWritesAndReadsARamOnTheSameDataBusAndNothingEverClashes() {
        Cpu6502Rig rig = started(PROGRAM);
        rig.cycles(PROGRAM_CYCLES);

        assertThat(rig.ram(0x10)).isEqualTo(0x49);
        assertThat(rig.ram(0x11)).isEqualTo(0x49);
        assertThat(rig.shown().value(Register.PC)).isEqualTo(0x800D);
        assertThat(rig.shown().state().mode()).isEqualTo(W65c02State.Mode.RUNNING);
        assertThat(rig.clashes()).isZero();
        assertThat(rig.problems()).isEmpty();
    }

    /** The cycle after each write reads the RAM again: a write that lasted too long would spoil the code there. */
    @Test
    void aProgramInTheRamWritesNextToItselfAndStaysWhole() {
        String code = "A9 55 85 10 A9 66 85 11 EA";
        Cpu6502Rig rig = new Cpu6502Rig("4C 00 02", true, Map.of(MemoryTypes.CONTENTS, "@0200 " + code));
        rig.cycles(RESET_CYCLES + 3 + 2 + 3 + 2 + 3 + 2);

        assertThat(rig.shown().state().mode()).isEqualTo(W65c02State.Mode.RUNNING);
        assertThat(List.of(rig.ram(0x10), rig.ram(0x11))).containsExactly(0x55, 0x66);
        String[] bytes = code.split(" ");
        for (int index = 0; index < bytes.length; index++) {
            assertThat(rig.ram(0x200 + index)).isEqualTo(Integer.parseInt(bytes[index], 16));
        }
    }

    @Test
    void nothingIsWrittenButWhatTheProgramWrites() {
        Cpu6502Rig rig = started(PROGRAM);
        rig.cycles(PROGRAM_CYCLES);

        List<Integer> written = new ArrayList<>();
        for (int address = 0; address < 0x8000; address++) {
            if (rig.ram(address) != 0) {
                written.add(address);
            }
        }
        assertThat(written).containsExactly(0x10, 0x11, 0x01FB, 0x01FC, 0x01FD);
    }

    @Test
    void theByteOfAWriteIsOnTheBusOnlyWhilePhi2IsOne() {
        Cpu6502Rig rig = started("8D 00 40");
        rig.cycles(3);
        assertThat(rig.bits("A")).isEqualTo(0x4000);
        assertThat(rig.bits("RWB")).isZero();
        assertThat(rig.net("D").isFullyHighImpedance()).isTrue();
        rig.set("PHI2", Value.ONE);
        assertThat(rig.net("D")).isEqualTo(Value.of(8, 0));
        rig.set("PHI2", Value.ZERO);
        assertThat(rig.bits("RWB")).isEqualTo(1);
    }

    @Test
    void syncVpbAndMlbTellWhatTheCycleIsFor() {
        Cpu6502Rig rig = new Cpu6502Rig("E6 10 00");
        rig.cycles(5);
        assertThat(List.of(rig.bits("A"), rig.bits("VPB"), rig.bits("SYNC"))).containsExactly(0xFFFCL, 0L, 0L);
        rig.cycles(2);
        assertThat(List.of(rig.bits("VPB"), rig.bits("SYNC"), rig.bits("MLB"))).containsExactly(1L, 1L, 1L);
        rig.cycles(2);
        for (int cycle = 0; cycle < 3; cycle++) {
            assertThat(rig.bits("MLB")).isZero();
            rig.cycle();
        }
        assertThat(rig.bits("MLB")).isEqualTo(1);
    }

    @Test
    void withReadyAtZeroTheSameCycleIsDoneAgain() {
        Cpu6502Rig rig = started("A9 48 8D 00 40");
        rig.cycles(5);
        rig.set("RDY", Value.ZERO);
        W65c02State before = rig.shown().state();
        rig.cycles(3);
        assertThat(rig.shown().state()).isEqualTo(before);
        assertThat(rig.shown().held()).isTrue();
        assertThat(rig.bits("A")).isEqualTo(0x4000);
        rig.set("RDY", Value.ONE);
        rig.cycle();
        assertThat(rig.ram(0x4000)).isEqualTo(0x48);
        assertThat(rig.shown().held()).isFalse();
    }

    @Test
    void busEnableAtZeroLetsGoAtOnceWithoutTheClock() {
        Cpu6502Rig rig = started("8D 00 40");
        rig.cycles(3);
        rig.set("PHI2", Value.ONE);
        rig.set("BE", Value.ZERO);
        assertThat(List.of("A", "D", "RWB")).allMatch(net -> rig.net(net).isFullyHighImpedance());
        assertThat(rig.shown().busReleased()).isTrue();
        rig.set("BE", Value.ONE);
        assertThat(rig.bits("A")).isEqualTo(0x4000);
        assertThat(rig.net("D")).isEqualTo(Value.of(8, 0));
        rig.set("BE", Value.ZERO);
        assertThat(rig.shown().offBus()).as("the cycle that ended had the bus").isFalse();
        rig.set("PHI2", Value.ZERO);
        assertThat(rig.shown().offBus()).as("this one did not").isTrue();
        rig.set("BE", Value.ONE);
        assertThat(rig.bits("A")).isEqualTo(0x8003);
    }

    @Test
    void busEnableThatChangesTogetherWithPhi2HasTheLastWord() {
        Cpu6502Rig rig = started("8D 00 40");
        rig.cycles(3);
        rig.setTogether("PHI2", Value.ONE, "BE", Value.ZERO);
        assertThat(List.of("A", "D", "RWB")).allMatch(net -> rig.net(net).isFullyHighImpedance());
        rig.setTogether("PHI2", Value.ZERO, "BE", Value.ONE);
        assertThat(rig.bits("A")).isEqualTo(0x8003);
        assertThat(rig.net("RWB")).isEqualTo(Value.ONE);
    }

    @Test
    void setOverflowIsSeenAtTheRiseAndLit() {
        Cpu6502Rig rig = started("EA EA EA");
        rig.set("SOB", Value.ZERO);
        assertThat(rig.shown().value(Register.FLAG_V)).isZero();
        rig.set("PHI2", Value.ONE);
        assertThat(rig.shown().value(Register.FLAG_V)).isNotZero();
        assertThat(rig.shown().changed(Register.FLAG_V)).isTrue();
    }

    @Test
    void anNmiThatComesAndGoesBetweenTwoFallsIsServed() {
        Cpu6502Rig rig = started("EA EA EA EA");
        rig.pulse("NMIB");
        rig.cycles(2 + 7);
        assertThat(rig.shown().value(Register.PC)).isEqualTo(0xA000);
        assertThat(rig.ram(0x01FC)).isEqualTo(0x01);
    }

    @Test
    void anInterruptWithWaiGoesToItsAddress() {
        Cpu6502Rig rig = started("58 CB EA");
        rig.cycles(10);
        assertThat(rig.shown().state().mode()).isEqualTo(W65c02State.Mode.WAITING);
        rig.set("IRQB", Value.ZERO);
        rig.cycles(8);
        assertThat(rig.shown().value(Register.PC)).isEqualTo(0x9000);
    }

    @Test
    void aReadNobodyAnswersStopsItUntilTheReset() {
        Cpu6502Rig rig = new Cpu6502Rig("", false, Map.of());
        rig.cycles(20);

        assertThat(rig.problems()).containsExactly(Cpu6502Problem.at(Cpu6502Rig.CPU, Cause.UNANSWERED_READ, 0xFFFC));
        assertThat(rig.problems().getFirst().isWarning()).isFalse();
        rig.set("RESB", Value.ZERO);
        rig.cycle();
        assertThat(rig.problems()).isEmpty();
        assertThat(rig.bits("RWB")).isEqualTo(1);
    }

    @Test
    void aReservedOpcodeIsAWarningAndTheProgramGoesOn() {
        Cpu6502Rig rig = started("03 A9 48");
        rig.cycles(3);

        assertThat(rig.shown().value(Register.A)).isEqualTo(0x48);
        assertThat(rig.problems()).containsExactly(Cpu6502Problem.at(Cpu6502Rig.CPU, Cause.RESERVED_OPCODE, 0x8000));
        assertThat(rig.problems().getFirst().isWarning()).isTrue();
    }

    @Test
    void anInputThatIsLooseOrUndefinedCountsAsOneAndIsTold() {
        Cpu6502Rig rig = started("EA EA");
        rig.set("RDY", Value.HIGH_IMPEDANCE);
        rig.set("PHI2", Value.HIGH_IMPEDANCE);

        assertThat(rig.problems()).extracting(Cpu6502Problem::pin).containsExactlyInAnyOrder("PHI2", "RDY");
        assertThat(rig.shown().held()).isFalse();
    }

    @Test
    void aPartJoinedToNothingAsksForAClockAndForItsInputs() {
        Map<String, Object> parameters = Map.of();
        FlatComponent cpu = new FlatComponent(Cpu6502Rig.CPU, StandardComponentTypes.registry()
                .require(StandardComponentTypes.CPU_6502).specializedFor(parameters), parameters);
        SimulationEngine engine = new SimulationEngine();
        engine.update(new FlatCircuit(List.of(cpu), List.of()));
        engine.advance(1);

        assertThat(engine.snapshot().problems()).containsExactlyInAnyOrder(
                Cpu6502Problem.ofInput(cpu.id(), Cause.LOOSE_CLOCK, "PHI2"),
                Cpu6502Problem.ofInput(cpu.id(), Cause.LOOSE_INPUT, "RESB"),
                Cpu6502Problem.ofInput(cpu.id(), Cause.LOOSE_INPUT, "IRQB"),
                Cpu6502Problem.ofInput(cpu.id(), Cause.LOOSE_INPUT, "NMIB"),
                Cpu6502Problem.ofInput(cpu.id(), Cause.LOOSE_INPUT, "RDY"));
    }

    @Test
    void goingBackToEachCycleShowsWhatItShowed() {
        Cpu6502Rig rig = new Cpu6502Rig(PROGRAM);
        rig.engine().setEventsPerPhoto(8);
        rig.engine().setHistoryEnabled(true, HISTORY_BYTES);
        List<Moment> moments = new ArrayList<>();
        for (int cycle = 0; cycle < RESET_CYCLES + PROGRAM_CYCLES; cycle++) {
            if (cycle == 20) {
                rig.pulse("NMIB");
            }
            rig.set("PHI2", Value.ONE);
            moments.add(Moment.of(rig));
            rig.engine().advance(1); // the next input is never at the time of a moment
            rig.set("PHI2", Value.ZERO);
            moments.add(Moment.of(rig));
            rig.engine().advance(1);
        }
        for (int index = moments.size() - 1; index >= 0; index--) {
            Moment expected = moments.get(index);
            assertThat(rig.engine().goToTime(expected.time())).isPresent();
            assertThat(Moment.of(rig)).as("moment %d", index).isEqualTo(expected);
        }
    }

    /** What one instant of the rig looks like. */
    private record Moment(long time, Cpu6502State cpu, List<Value> pins) {

        static Moment of(Cpu6502Rig rig) {
            return new Moment(rig.engine().now(), rig.shown(), List.of(rig.net("A"), rig.net("D"), rig.net("RWB"),
                    rig.net("SYNC")));
        }
    }

    @Test
    void theButtonsSeeWhereEachInstructionBegins() {
        Cpu6502Behavior behavior = new Cpu6502Behavior(false);
        assertThat(behavior.instructionProgress().orElseThrow().begun()).isZero();
        Cpu6502Rig rig = started("EA A9 48 EA");
        long begun = progress(rig);
        rig.cycles(2);
        assertThat(progress(rig)).isEqualTo(begun + 1);
        rig.cycle();
        assertThat(progress(rig)).isEqualTo(begun + 2);
    }

    private static long progress(Cpu6502Rig rig) {
        return rig.engine().instructionProgress(Cpu6502Rig.CPU).orElseThrow().begun();
    }
}
