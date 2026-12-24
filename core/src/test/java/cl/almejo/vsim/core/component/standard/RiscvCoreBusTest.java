package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.simulation.RiscvCoreProblem;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A0;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A1;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A2;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A3;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A4;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A5;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.ECALL;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.NOP;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.T0;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.WFI;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.ZERO;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.addi;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.amoadd;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.csrRead;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.csrWrite;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.jal;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.lb;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.lbu;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.lh;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.lui;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.lw;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.sb;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.sh;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.sw;
import static org.assertj.core.api.Assertions.assertThat;

/** The «CPU RISC-V» in a real circuit of clock, ROM and RAM: its pins, its inputs and its problems. */
class RiscvCoreBusTest {

    private static final int MSTATUS = 0x300;
    private static final int MIE_CSR = 0x304;
    private static final int MTVEC = 0x305;
    private static final int MCAUSE = 0x342;
    private static final int MEPC = 0x341;
    private static final int LOOP = jal(ZERO, 0);

    /** Stores bytes, a half and a word into RAM at 0x1000 and reads them back with and without sign. */
    private static final int[] BYTES_PROGRAM = {
        lui(A0, 1), addi(A1, ZERO, 0x48), sb(A1, 0, A0), addi(A1, ZERO, -1), sb(A1, 1, A0),
        lui(A2, 0x1), addi(A2, A2, 0x234), sh(A2, 2, A0), lw(A3, 0, A0), lb(A4, 1, A0), lh(A5, 2, A0),
        sw(A3, 4, A0), lbu(T0, 1, A0), LOOP};

    @ParameterizedTest
    @ValueSource(strings = {StandardParameters.FALLING, StandardParameters.RISING})
    void aProgramStoresAndLoadsBytesHalvesAndWords(String edge) {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(BYTES_PROGRAM)
                .ramParameters(Map.of(StandardParameters.EDGE.name(), edge)));

        rig.edges(30);

        assertThat(rig.ramWord(0x1000)).isEqualTo(0x1234FF48);
        assertThat(rig.ramWord(0x1004)).isEqualTo(0x1234FF48);
        assertThat(rig.register(A3)).isEqualTo(0x1234FF48);
        assertThat(rig.register(A4)).isEqualTo(-1);
        assertThat(rig.register(A5)).isEqualTo(0x1234);
        assertThat(rig.register(T0)).isEqualTo(0xFF);
        assertThat(rig.problems()).isEmpty();
    }

    /** Without a clock the RAM writes all the time WR is on, so A and DO must not move meanwhile. */
    @ParameterizedTest
    @ValueSource(strings = {MemoryTypes.WRITE_CLOCK, MemoryTypes.WRITE_LEVEL})
    void aStoreWritesItsBytesAndNothingElse(String write) {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(lui(A0, 1), addi(A1, ZERO, 0x48), sb(A1, 2, A0),
                sw(A1, 0x40, A0), addi(A2, A0, 0x40), amoadd(A3, A1, A2), sh(A1, 0x84, A0), LOOP)
                .ramParameters(Map.of(MemoryTypes.WRITE, write)));

        rig.edges(30);

        assertThat(rig.writtenRam()).isEqualTo(Map.of(0x1000, 0x00480000, 0x1040, 0x90, 0x1084, 0x48));
        assertThat(rig.problems()).isEmpty();
    }

    @Test
    void aResetAtTheEdgeThatShowsAStoreWritesNothing() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(lui(A0, 1), addi(A1, ZERO, 0x48), sb(A1, 2, A0), LOOP)
                .ramParameters(Map.of(MemoryTypes.WRITE, MemoryTypes.WRITE_LEVEL)));
        rig.edges(2);

        rig.engine().setInput("clk", Value.ONE);
        rig.set("RST", Value.ONE);

        assertThat(rig.net("write")).isEqualTo(Value.of(4, 0));
        assertThat(rig.writtenRam()).isEmpty();
    }

    @Test
    void anAtomicAddReadsAndWritesTheSameWord() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(lui(A0, 1), addi(A1, ZERO, 5), sw(A1, 0, A0),
                amoadd(A2, A1, A0), lw(A3, 0, A0), LOOP));

        rig.edges(20);

        assertThat(rig.register(A2)).isEqualTo(5);
        assertThat(rig.register(A3)).isEqualTo(10);
    }

    @Test
    void thePinsShowTheAccessOfTheCycleThatIsAboutToRun() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(lui(A0, 1), addi(A1, ZERO, 0x48), sb(A1, 2, A0), LOOP));

        assertThat(rig.net("read")).isEqualTo(Value.ONE);
        assertThat(rig.net("address").bits()).isZero();
        assertThat(rig.net("write")).isEqualTo(Value.of(4, 0));

        rig.edges(3);

        assertThat(rig.net("read")).isEqualTo(Value.ZERO);
        assertThat(rig.net("address").bits()).isEqualTo(0x1000);
        assertThat(rig.net("write")).isEqualTo(Value.of(4, 0b0100));
        assertThat(rig.net("dataOut").bits()).isEqualTo(0x00480000L);
    }

    @Test
    void waitingForAnInterruptRaisesHaltUntilOneArrives() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(lui(A0, 1), addi(A0, ZERO, 0x80), csrWrite(MIE_CSR, A0),
                WFI, addi(A1, ZERO, 7), LOOP));

        rig.edges(10);
        assertThat(rig.net("halt")).isEqualTo(Value.ONE);
        assertThat(rig.net("read")).isEqualTo(Value.ZERO);

        rig.set("TMR", Value.ONE);
        rig.edges(4);

        assertThat(rig.net("halt")).isEqualTo(Value.ZERO);
        assertThat(rig.register(A1)).isEqualTo(7);
    }

    @ParameterizedTest
    @ValueSource(strings = {"EXT", "TMR", "SFT"})
    void eachInterruptArrivesByItsPin(String pin) {
        int bit = switch (pin) {
            case "EXT" -> 11;
            case "TMR" -> 7;
            default -> 3;
        };
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(lui(A0, 1), addi(A0, A0, -0x778), csrWrite(MIE_CSR, A0),
                addi(A1, ZERO, 0x40), csrWrite(MTVEC, A1), addi(A2, ZERO, 8), csrWrite(MSTATUS, A2), LOOP,
                NOP, NOP, NOP, NOP, NOP, NOP, NOP, NOP, csrRead(A3, MCAUSE), LOOP));
        rig.edges(15);

        rig.set(pin, Value.ONE);
        rig.edges(6);

        assertThat(rig.register(A3)).isEqualTo(0x8000_0000 | bit);
        assertThat(rig.shown().state().csr(MEPC).orElseThrow()).isEqualTo(0x1C);
    }

    @Test
    void unconnectedInterruptsCountAsZeroAndAreNoProblem() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(addi(A1, ZERO, 3), LOOP).unconnected("EXT", "TMR", "SFT", "RST"));

        rig.edges(4);

        assertThat(rig.register(A1)).isEqualTo(3);
        assertThat(rig.problems()).isEmpty();
    }

    @Test
    void anUndefinedInterruptOrResetChangesNothingAndIsShown() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(addi(A1, ZERO, 3), LOOP));
        rig.edges(2);

        rig.set("RST", Value.highImpedance(1));
        rig.set("EXT", Value.highImpedance(1));
        rig.set("TMR", Value.highImpedance(1));
        rig.set("SFT", Value.highImpedance(1));
        rig.edges(2);

        assertThat(rig.register(A1)).isEqualTo(3);
        assertThat(rig.net("read")).isEqualTo(Value.ONE);
        assertThat(rig.problems()).extracting(RiscvCoreProblem::cause).containsExactlyInAnyOrder(
                RiscvCoreProblem.Cause.UNDEFINED_RESET, RiscvCoreProblem.Cause.UNDEFINED_EXTERNAL,
                RiscvCoreProblem.Cause.UNDEFINED_TIMER, RiscvCoreProblem.Cause.UNDEFINED_SOFTWARE);
        assertThat(rig.problems()).allMatch(RiscvCoreProblem::isWarning);
    }

    @Test
    void anUndefinedClockIsNeverAnEdgeAndIsShown() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(addi(A1, ZERO, 3), LOOP));

        rig.set("clk", Value.highImpedance(1));
        rig.set("clk", Value.ONE);

        assertThat(rig.register(A1)).isZero();
        rig.set("clk", Value.highImpedance(1));
        assertThat(rig.problems()).extracting(RiscvCoreProblem::cause)
                .containsExactly(RiscvCoreProblem.Cause.UNDEFINED_CLOCK);
    }

    @Test
    void aReadNobodyAnswersStopsItWithTheAddress() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(lui(A0, 2), lw(A1, 4, A0), LOOP));

        rig.edges(6);

        assertThat(rig.problems()).singleElement().satisfies(problem -> {
            assertThat(problem.cause()).isEqualTo(RiscvCoreProblem.Cause.UNANSWERED_LOAD);
            assertThat(problem.address()).isEqualTo(4);
            assertThat(problem.value()).isEqualTo(0x2004);
            assertThat(problem.isWarning()).isFalse();
        });
        assertThat(rig.net("read")).isEqualTo(Value.ZERO);
    }

    @Test
    void nobodyOnDiStopsTheFirstFetch() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of().drivenByHand());
        rig.set("fighter", Value.highImpedance(32));

        rig.edge();

        assertThat(rig.problems()).extracting(RiscvCoreProblem::cause)
                .containsExactly(RiscvCoreProblem.Cause.UNANSWERED_FETCH);
    }

    @Test
    void anAtomicReadNobodyAnswersIsSaidAsSuch() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(lui(A0, 2), amoadd(A1, A2, A0), LOOP));

        rig.edges(6);

        assertThat(rig.problems()).extracting(RiscvCoreProblem::cause)
                .containsExactly(RiscvCoreProblem.Cause.UNANSWERED_ATOMIC);
    }

    @Test
    void aBusConflictLeavesEveryByteUndefined() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(addi(A1, ZERO, 3), LOOP));
        RiscvRig fought = new RiscvRig(new RiscvRig.Setup(Map.of(), new int[] {addi(A1, ZERO, 3)}, true, true,
                Map.of(), java.util.List.of()));
        fought.set("fighter", Value.of(32, 0));

        fought.edge();
        rig.edge();

        assertThat(rig.register(A1)).isEqualTo(3);
        assertThat(fought.problems()).extracting(RiscvCoreProblem::cause)
                .containsExactly(RiscvCoreProblem.Cause.UNANSWERED_FETCH);
    }

    @Test
    void aZByteNotNeededByTheLoadDoesNotMatter() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of().drivenByHand());
        rig.set("fighter", Value.of(32, lb(A1, 0, ZERO) & 0xFFFF_FFFFL));
        rig.edge();
        rig.set("fighter", new Value(32, 0x7F, 0xFFFF_FF00L, false));

        rig.edge();

        assertThat(rig.register(A1)).isEqualTo(0x7F);
        assertThat(rig.problems()).isEmpty();
    }

    @Test
    void withTheAccessFaultAnUnansweredReadTrapsToTheHandler() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(addi(A1, ZERO, 0x20), csrWrite(MTVEC, A1), lui(A0, 2),
                lw(A2, 0, A0), LOOP, NOP, NOP, NOP, csrRead(A3, MCAUSE), LOOP)
                .cpuParameters(Map.of(RiscvCoreTypes.UNANSWERED_READ, RiscvCoreTypes.ACCESS_FAULT)));

        rig.edges(12);

        assertThat(rig.register(A3)).isEqualTo(5);
        assertThat(rig.problems()).isEmpty();
    }

    @Test
    void aTrapWithoutAHandlerStopsItAndSaysWhich() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(NOP, ECALL, LOOP));

        rig.edges(4);

        assertThat(rig.problems()).singleElement().satisfies(problem -> {
            assertThat(problem.cause()).isEqualTo(RiscvCoreProblem.Cause.TRAP_WITHOUT_HANDLER);
            assertThat(problem.address()).isEqualTo(4);
            assertThat(problem.trap()).isEqualTo(11);
        });
        InstructionProgress progress = rig.engine().instructionProgress(RiscvRig.CPU).orElseThrow();
        assertThat(progress.stopped()).isTrue();
    }

    @Test
    void theStartAddressIsWhereItFetchesFirst() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(NOP, NOP, addi(A1, ZERO, 9), LOOP)
                .cpuParameters(Map.of(RiscvCoreTypes.START_ADDRESS, "8")));

        assertThat(rig.net("address").bits()).isEqualTo(8);
        rig.edge();

        assertThat(rig.register(A1)).isEqualTo(9);
    }

    @Test
    void resetAtAnEdgeStartsAgainAndHoldsReadAndWriteAtZero() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(addi(A1, ZERO, 3), LOOP));
        rig.edges(3);

        rig.set("RST", Value.ONE);
        assertThat(rig.net("read")).isEqualTo(Value.ZERO);
        rig.edge();

        assertThat(rig.register(A1)).isZero();
        assertThat(rig.net("read")).isEqualTo(Value.ZERO);
        assertThat(rig.net("write")).isEqualTo(Value.of(4, 0));

        rig.set("RST", Value.ZERO);
        assertThat(rig.net("read")).isEqualTo(Value.ONE);
        assertThat(rig.net("address").bits()).isZero();
    }

    @Test
    void resetInTheMiddleOfALoadDropsIt() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(lui(A0, 1), lw(A1, 0, A0), LOOP));
        rig.edges(2);
        assertThat(rig.shown().last().cycles()).isEqualTo(2);
        assertThat(rig.shown().last().cycle()).isEqualTo(1);

        rig.set("RST", Value.ONE);
        rig.edge();
        rig.set("RST", Value.ZERO);

        assertThat(rig.shown().last().cycles()).isZero();
        assertThat(rig.register(A0)).isZero();
        rig.edges(4);
        assertThat(rig.register(A0)).isEqualTo(0x1000);
        assertThat(rig.problems()).isEmpty();
    }

    @Test
    void theStateSaysWhichCycleOfTheInstructionItIs() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(lui(A0, 1), sw(A0, 0, A0), amoadd(A1, A0, A0), LOOP));

        StringBuilder cycles = new StringBuilder();
        for (int edge = 0; edge < 6; edge++) {
            rig.edge();
            cycles.append(rig.shown().last().cycle()).append('/').append(rig.shown().last().cycles()).append(' ');
        }

        assertThat(cycles.toString().strip()).isEqualTo("1/1 1/2 2/2 1/3 2/3 3/3");
    }

    @Test
    void theInstructionProgressCountsOnEveryInstructionAndKeepsGrowingPastAReset() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(lui(A0, 1), lw(A1, 0, A0), LOOP));

        rig.edge();
        assertThat(progress(rig)).isEqualTo(new InstructionProgress(1, true, false));
        rig.edge();
        assertThat(progress(rig)).isEqualTo(new InstructionProgress(2, true, false));
        rig.edge();
        assertThat(progress(rig)).isEqualTo(new InstructionProgress(2, false, false));
        rig.set("RST", Value.ONE);
        rig.edge();
        rig.set("RST", Value.ZERO);
        rig.edge();
        assertThat(progress(rig)).isEqualTo(new InstructionProgress(3, true, false));
    }

    @Test
    void anInterruptTakenCountsAsAnInstruction() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(addi(A1, ZERO, 0x80), csrWrite(MIE_CSR, A1),
                addi(A2, ZERO, 0x40), csrWrite(MTVEC, A2), addi(A3, ZERO, 8), csrWrite(MSTATUS, A3), LOOP));
        rig.edges(8);
        long before = progress(rig).begun();

        rig.set("TMR", Value.ONE);
        rig.edge();

        assertThat(progress(rig)).isEqualTo(new InstructionProgress(before + 1, true, false));
    }

    private static InstructionProgress progress(RiscvRig rig) {
        return rig.engine().instructionProgress(RiscvRig.CPU).orElseThrow();
    }
}
