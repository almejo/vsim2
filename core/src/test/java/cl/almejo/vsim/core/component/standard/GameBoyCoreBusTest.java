package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The part's bus contract (spec §4) against a real VSim ROM and RAM on the same clock: outputs a unit after the edge,
 * DI taken at the next edge, RST, IRQ, the clock that is not one and what is wrong.
 */
class GameBoyCoreBusTest {

    /** LD A,48 · LD HL,8000 · LD (HL),A · LD A,00 · LD A,(HL) · JR -2. */
    private static final String PROGRAM = "3E 48 21 00 80 77 3E 00 7E 18 FE";

    /** What the bus pins show: A, RD, WR and DO. */
    private record Pins(int address, boolean read, boolean write, int data) {
    }

    private static Pins pins(int address, boolean read, boolean write, int data) {
        return new Pins(address, read, write, data);
    }

    private static Pins pinsOf(GameBoyRig rig) {
        return new Pins((int) rig.net("address").bits(), rig.net("read").equals(Value.ONE),
                rig.net("write").equals(Value.ONE), (int) rig.net("dataOut").bits());
    }

    private static GameBoyRig program() {
        return new GameBoyRig(Map.of(), PROGRAM, true);
    }

    @Test
    void theFirstAddressIsOnTheBusBeforeTheFirstEdge() {
        GameBoyRig rig = program();

        assertThat(pinsOf(rig)).isEqualTo(pins(0x0000, true, false, 0));
        assertThat(rig.net("halt")).isEqualTo(Value.ZERO);
        assertThat(rig.net("iack")).isEqualTo(Value.of(5, 0));
    }

    @Test
    void eachEdgeLeavesTheNextAccessOnTheBus() {
        GameBoyRig rig = program();
        List<Pins> seen = new ArrayList<>();
        for (int edge = 1; edge <= 11; edge++) {
            rig.edge();
            seen.add(pinsOf(rig));
        }

        assertThat(seen).containsExactly(
                pins(0x0001, true, false, 0), // LD A,n: its operand
                pins(0x0002, true, false, 0), // the next opcode
                pins(0x0003, true, false, 0),
                pins(0x0004, true, false, 0),
                pins(0x0005, true, false, 0), // LD (HL),A
                pins(0x8000, false, true, 0x48), // its write
                pins(0x0006, true, false, 0),
                pins(0x0007, true, false, 0),
                pins(0x0008, true, false, 0),
                pins(0x8000, true, false, 0), // LD A,(HL): the read of what was written
                pins(0x0009, true, false, 0));
    }

    @Test
    void theProgramRunsThroughTheRamSoTheValueWrittenIsReadBack() {
        GameBoyRig rig = program();

        rig.edges(11);

        Sm83State state = rig.shown().state();
        assertThat(state.registers().a()).isEqualTo(0x48);
        assertThat((state.registers().h() << 8) | state.registers().l()).isEqualTo(0x8000);
        assertThat(state.registers().pc()).as("the JR is next").isEqualTo(0x0009);
    }

    @Test
    void theOutputsMoveAUnitAfterTheEdgeNotAtIt() {
        GameBoyRig rig = program();
        rig.engine().setInput("clk", Value.ONE); // edge 1: only the events of this very time ran

        assertThat(pinsOf(rig)).as("at the edge").isEqualTo(pins(0x0000, true, false, 0));

        rig.engine().advance(1);

        assertThat(pinsOf(rig)).as("a unit later").isEqualTo(pins(0x0001, true, false, 0));
    }

    @Test
    void theRamTakesTheWriteAtTheEdgeItSeesTheOldAddressAndData() {
        GameBoyRig rig = program();
        rig.edges(7); // the write was on the bus after edge 6 and taken at edge 7

        rig.set("clk", Value.ONE); // edge 8
        rig.set("clk", Value.ZERO);
        rig.engine().advance(50);

        assertThat(rig.shown().state().registers().a()).isEqualTo(0x48);
        assertThat(pinsOf(rig).write()).isFalse();
    }

    @Test
    void whatTheLastCycleDidIsShownWithItsValue() {
        GameBoyRig rig = program();

        rig.edges(2);

        assertThat(rig.shown().access()).isEqualTo(new Sm83Access(0x0001, 0x48, Sm83Access.Kind.READ));
        assertThat(rig.shown().state().instruction().cycle()).isEqualTo(2);
        assertThat(rig.shown().state().instruction().cycles()).isEqualTo(2);
        assertThat(rig.shown().changed(cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState.Register.A))
                .isTrue();
        assertThat(rig.shown().changed(cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState.Register.B))
                .isFalse();
    }

    @Test
    void resetInTheMiddleOfAnInstructionStartsAgain() {
        GameBoyRig rig = program();
        rig.edges(4); // in the middle of LD HL,8000
        assertThat(rig.shown().state().instruction().cycle()).isEqualTo(2);

        rig.set("rst", Value.ONE);
        rig.edge();
        rig.set("rst", Value.ZERO);

        Sm83State state = rig.shown().state();
        assertThat(state.registers().pc()).isZero();
        assertThat(state.registers().a()).isZero();
        assertThat(state.instruction().cycle()).isZero();
        assertThat(pinsOf(rig)).isEqualTo(pins(0x0000, true, false, 0));

        rig.edges(2);

        assertThat(rig.shown().state().registers().a()).as("it runs the program again").isEqualTo(0x48);
    }

    @Test
    void aResetSeenBeforeTheEdgeDropsTheWriteAnnouncedAndTheRamKeepsNothingOfIt() {
        // LD A,48 · LD HL,8000 · LD (HL),A: after edge 6 the pins announce the write, the edge 7 is the reset
        GameBoyRig rig = new GameBoyRig(Map.of(), "3E 48 21 00 80 77 18 FE", true);
        rig.edges(6);
        assertThat(pinsOf(rig)).as("the write is announced").isEqualTo(pins(0x8000, false, true, 0x48));

        rig.set("rst", Value.ONE);

        assertThat(pinsOf(rig).write()).as("RST high withdraws the access").isFalse();
        rig.edge();
        rig.set("rst", Value.ZERO);

        assertThat(rig.ramWord(0x8000)).as("the RAM took no write").isZero();
        assertThat(rig.shown().state().registers().pc()).isZero();
    }

    @Test
    void aResetThatEndsBeforeTheEdgeLeavesTheAnnouncedWriteWhereItWas() {
        GameBoyRig rig = new GameBoyRig(Map.of(), "3E 48 21 00 80 77 18 FE", true);
        rig.edges(6);

        rig.set("rst", Value.ONE);
        rig.set("rst", Value.ZERO);
        rig.edge();

        assertThat(rig.ramWord(0x8000)).isEqualTo(0x48);
    }

    @Test
    void aVsimRamOnItsDefaultFallingEdgeTakesTheWritesToo() {
        GameBoyRig rig = new GameBoyRig(Map.of(), PROGRAM, true, -1, Map.of());

        rig.edges(11);

        assertThat(rig.ramWord(0x8000)).isEqualTo(0x48);
        assertThat(rig.shown().state().registers().a()).isEqualTo(0x48);
    }

    @Test
    void anUndefinedClockIsNeverAnEdge() {
        GameBoyRig rig = program();
        rig.edges(2);
        Sm83State before = rig.shown().state();

        rig.set("clk", Value.HIGH_IMPEDANCE);
        rig.set("clk", Value.ONE);
        rig.set("clk", Value.ZERO);

        assertThat(rig.shown().state()).isEqualTo(before);
    }

    @Test
    void aClockDrivenUndefinedIsAProblemUntilItIsDefinedAgain() {
        GameBoyRig rig = program();

        rig.set("clk", Value.HIGH_IMPEDANCE);

        assertThat(causes(rig)).containsExactly(GameBoyCoreProblem.Cause.UNDEFINED_CLOCK);
        assertThat(rig.shown().clockUndefined()).isTrue();

        rig.set("clk", Value.ZERO);

        assertThat(causes(rig)).isEmpty();
        assertThat(rig.shown().clockUndefined()).isFalse();
    }

    @Test
    void anUndefinedResetChangesNothingAndIsAProblem() {
        GameBoyRig rig = program();
        rig.edges(2);

        rig.set("rst", Value.HIGH_IMPEDANCE);
        rig.edge();

        assertThat(rig.shown().state().registers().pc()).as("it went on").isGreaterThan(2);
        assertThat(causes(rig)).containsExactly(GameBoyCoreProblem.Cause.UNDEFINED_RESET);

        rig.set("rst", Value.ZERO);
        rig.edge();

        assertThat(causes(rig)).as("a defined one again, no problem").isEmpty();
    }

    @Test
    void anUndefinedInterruptLineChangesNothingAndIsAProblem() {
        // EI · NOP · JR -2: with IME on, a request would be served; one that is partly Z is not
        GameBoyRig rig = new GameBoyRig(Map.of(), "FB 00 18 FE", true);
        rig.edges(4);
        assertThat(rig.shown().state().ime()).isTrue();

        rig.set("irq", Value.highImpedance(5));
        rig.edges(2);

        assertThat(causes(rig)).containsExactly(GameBoyCoreProblem.Cause.UNDEFINED_INTERRUPTS);
        assertThat(rig.shown().state().servedInterrupt()).isZero();
        assertThat(rig.net("iack")).isEqualTo(Value.of(5, 0));
    }

    @Test
    void anInterruptIsAnsweredWithItsIackForOneCycle() {
        // EI · NOP · JR -1: with IME on, a request is served: five cycles, IACK shows its bit once
        GameBoyRig rig = new GameBoyRig(Map.of(), "FB 00 18 FE", true);
        rig.edges(4);

        rig.set("irq", Value.of(5, 0b00100));
        List<Long> iack = new ArrayList<>();
        for (int edge = 0; edge < 8; edge++) {
            rig.edge();
            iack.add(rig.net("iack").bits());
        }

        assertThat(iack.stream().filter(bits -> bits == 0b00100)).hasSize(1);
        assertThat(rig.shown().state().ime()).isFalse();
    }

    /**
     * 31 00 D0 LD SP,D000 · EI · NOP and on, with the fifth edge run (the NOP after which EI counts) and the simulation
     * one unit after it, when the parts of the bus put out what that edge did. IRQ is {@code before} until then.
     */
    private static GameBoyRig oneUnitAfterTheEdge(int before) {
        GameBoyRig rig = new GameBoyRig(Map.of(), "31 00 D0 FB 00 00 00 00 00 00", true);
        rig.edges(4);
        rig.set("irq", Value.of(5, before));
        rig.engine().setInput("clk", Value.ONE);
        rig.engine().advance(1);
        return rig;
    }

    private static int servedAfter(GameBoyRig rig, int edges) {
        rig.set("clk", Value.ZERO);
        rig.edges(edges);
        return rig.shown().state().servedInterrupt();
    }

    @Test
    void anInterruptThatComesWithTheOutputsOfAnEdgeIsServedAtTheNextOne() {
        GameBoyRig rig = oneUnitAfterTheEdge(0);
        rig.set("irq", Value.of(5, 1));

        assertThat(pinsOf(rig).read()).as("the next instruction is no longer read").isFalse();
        assertThat(servedAfter(rig, 1)).isEqualTo(1);
    }

    @Test
    void anInterruptTakenBackWithTheOutputsOfAnEdgeIsNotServed() {
        GameBoyRig rig = oneUnitAfterTheEdge(1);
        rig.set("irq", Value.of(5, 0));

        assertThat(pinsOf(rig).read()).as("the next instruction is read").isTrue();
        assertThat(rig.net("iack")).isEqualTo(Value.of(5, 0));
        assertThat(servedAfter(rig, 1)).isZero();
    }

    @Test
    void aRequestClearedByItsIackBetweenEdgesIsServedAllTheSame() {
        GameBoyRig rig = oneUnitAfterTheEdge(1);
        rig.engine().advance(1);
        assertThat(rig.net("iack")).as("it says which it takes").isEqualTo(Value.of(5, 1));

        rig.set("irq", Value.of(5, 0));

        assertThat(servedAfter(rig, 1)).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void anInterruptAndADmaThatComeTogetherWithTheOutputsOfAnEdgeBothCount(boolean interruptFirst) {
        GameBoyRig rig = oneUnitAfterTheEdge(0);
        if (interruptFirst) {
            rig.engine().setInput("irq", Value.of(5, 1));
            rig.set("dma", Value.ONE);
        } else {
            rig.engine().setInput("dma", Value.ONE);
            rig.set("irq", Value.of(5, 1));
        }

        assertThat(rig.shown().busReleased()).as("the bus is the video's").isTrue();
        assertThat(servedAfter(rig, 1)).isEqualTo(1);
    }

    @Test
    void anInterruptThatComesLaterWaitsForTheEdgeAfterTheNext() {
        GameBoyRig rig = oneUnitAfterTheEdge(0);
        rig.engine().advance(1);
        rig.set("irq", Value.of(5, 1));

        assertThat(servedAfter(rig, 1)).isZero();
        rig.edge();
        assertThat(rig.shown().state().servedInterrupt()).isEqualTo(1);
    }

    @Test
    void haltRaisesTheHaltPinUntilAnInterruptIsAskedFor() {
        GameBoyRig rig = new GameBoyRig(Map.of(), "76 00 18 FE", true);

        rig.edges(3);

        assertThat(rig.net("halt")).isEqualTo(Value.ONE);
        assertThat(pinsOf(rig).read()).as("nothing on the bus while halted").isFalse();

        rig.set("irq", Value.of(5, 1));
        rig.edges(2);

        assertThat(rig.net("halt")).isEqualTo(Value.ZERO);
    }

    @Test
    void aReadNobodyAnsweredStopsItAndSaysWhere() {
        GameBoyRig rig = new GameBoyRig(Map.of(), "", false);

        rig.edges(3);

        Sm83State state = rig.shown().state();
        assertThat(state.mode()).isEqualTo(Sm83State.Mode.STOPPED_BY_PROBLEM);
        assertThat(state.problem().kind()).isEqualTo(cl.almejo.vsim.core.computer.sm83.Sm83Problem.Kind
                .UNANSWERED_READ);
        assertThat(state.problem().address()).isZero();
        assertThat(problems(rig)).containsExactly(new GameBoyCoreProblem("game-boy-core:cpu:UNANSWERED_READ", "cpu",
                GameBoyCoreProblem.Cause.UNANSWERED_READ, 0));
        assertThat(pinsOf(rig).read()).as("it stopped asking").isFalse();
    }

    @Test
    void withReadFFAnUnansweredReadIsAnFFAndNoProblem() {
        GameBoyRig rig = new GameBoyRig(Map.of(GameBoyCoreTypes.UNANSWERED_READ, GameBoyCoreTypes.READ_FF), "",
                false);

        rig.edges(3);

        assertThat(rig.shown().state().mode()).isEqualTo(Sm83State.Mode.RUNNING);
        assertThat(rig.shown().state().instruction().opcode()).isEqualTo(0xFF);
        assertThat(problems(rig)).isEmpty();
    }

    @Test
    void aResetBringsAStoppedCoreBack() {
        GameBoyRig rig = new GameBoyRig(Map.of(), "", false);
        rig.edges(3);

        rig.set("rst", Value.ONE);
        rig.edge();

        assertThat(rig.shown().state().mode()).isEqualTo(Sm83State.Mode.RUNNING);
        assertThat(problems(rig)).isEmpty();
    }

    @Test
    void anIllegalOpcodeStopsItWithItsAddress() {
        GameBoyRig rig = new GameBoyRig(Map.of(), "00 D3", true);

        rig.edges(4);

        assertThat(problems(rig)).containsExactly(new GameBoyCoreProblem("game-boy-core:cpu:ILLEGAL_OPCODE", "cpu",
                GameBoyCoreProblem.Cause.ILLEGAL_OPCODE, 1));
    }

    @Test
    void twoDriversOnDIAreAConflictRead() {
        GameBoyRig rig = new GameBoyRig(Map.of(), "3E 48", true, 0x55);

        rig.edges(2);

        assertThat(problems(rig)).extracting(GameBoyCoreProblem::cause)
                .containsExactly(GameBoyCoreProblem.Cause.CONFLICT_READ);
    }

    @Test
    void theAfterBiosBootStartsAtTheCartridgeWithTheRegistersTheBiosLeaves() {
        GameBoyRig rig = new GameBoyRig(Map.of(GameBoyCoreTypes.BOOT, GameBoyCoreTypes.BOOT_AFTER_BIOS), "", false);

        Sm83State state = rig.shown().state();

        assertThat(state.registers().pc()).isEqualTo(0x0100);
        assertThat(state.registers().sp()).isEqualTo(0xFFFE);
        assertThat(state.registers().a()).isEqualTo(0x01);
        assertThat(state.registers().f()).isEqualTo(0xB0);
        assertThat(pinsOf(rig).address()).isEqualTo(0x0100);
    }

    private static List<GameBoyCoreProblem.Cause> causes(GameBoyRig rig) {
        return problems(rig).stream().map(GameBoyCoreProblem::cause).toList();
    }

    private static List<GameBoyCoreProblem> problems(GameBoyRig rig) {
        return rig.engine().snapshot().problems().stream().filter(GameBoyCoreProblem.class::isInstance)
                .map(GameBoyCoreProblem.class::cast).toList();
    }
}
