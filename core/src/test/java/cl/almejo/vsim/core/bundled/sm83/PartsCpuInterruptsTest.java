package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.computer.sm83.Sm83State;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Interrupts, EI, HALT, STOP, the video's DMA and RST at every moment that matters, in the CPU made of parts and in the
 * Java core. Every test asserts that what it is about happened, besides the comparison at every cycle. The normal run
 * tries fewer lengths of DMA and RST; with {@code VSIM_SM83_FULL} set it tries all of them at every cycle (and with
 * Gradle's {@code --rerun}: the variable alone does not make it run the tests again).
 */
class PartsCpuInterruptsTest {

    private static final boolean FULL = System.getenv("VSIM_SM83_FULL") != null;
    private static final CoreComparison COMPARISON = new CoreComparison(ProgramImage.of());
    private static final int ALL_REQUESTS = 0x1F;
    private static final int V_BLANK = 0x01;
    private static final int LCD = 0x02;
    private static final int BUTTONS = 0x10;
    private static final int STACK_TOP = 0xD000;
    private static final int DISABLE_INTERRUPTS = 0xF3;
    private static final int ENABLE_INTERRUPTS = 0xFB;
    private static final int NOP = 0x00;
    private static final int INC_A = 0x3C;
    private static final int INC_B = 0x04;
    private static final int HALT = 0x76;
    private static final int STOP = 0x10;
    private static final int RET = 0xC9;
    /** Where the loop of the routine in the high RAM begins. */
    private static final int HIGH_RAM_LOOP = 0xFF83;
    private static final int CALL = 0xCD;
    private static final int MOST_CYCLES_TO_GET_THERE = 4_000;
    /** CALL, RET and JR, and one more. */
    private static final int CYCLES_OF_A_CALL_AND_BACK = 14;
    private static final int DISPATCH_CYCLES = 5;
    private static final int[] LENGTHS = FULL ? new int[] {1, 2, 3, 4, 8} : new int[] {1, 2, 3, 4};

    /** An interrupt the Java core took: which one and the address it will return to. */
    private record Taken(int bit, int returnAddress) {
    }

    /** The requests held until they are acknowledged, as the registers of the Game Boy hold them. */
    private int pending;
    private final List<Taken> taken = new ArrayList<>();

    @BeforeEach
    void nothingIsLeftFromTheTestBefore() {
        COMPARISON.copyPutsOnDataIn(CoreComparison.UNANSWERED);
    }

    private void cycle(boolean busReleased, boolean reset) {
        COMPARISON.cycle(pending, busReleased, reset);
        noteWhatWasTaken();
    }

    private void noteWhatWasTaken() {
        Sm83State state = COMPARISON.state();
        int bit = state.progress().interruptTaken();
        if (bit != 0) {
            taken.add(new Taken(bit, state.registers().pc()));
            pending &= ~bit;
        }
    }

    private void cycles(int count) {
        for (int cycle = 0; cycle < count; cycle++) {
            cycle(false, false);
        }
    }

    /** Runs until the instruction at {@code address} has just finished. */
    private void runPast(int address) {
        for (int cycle = 0; cycle < MOST_CYCLES_TO_GET_THERE; cycle++) {
            cycle(false, false);
            Sm83State.Instruction instruction = COMPARISON.state().instruction();
            if (instruction.address() == address && instruction.cycle() == instruction.cycles()
                    && COMPARISON.state().servedInterrupt() == 0) {
                return;
            }
        }
        throw new AssertionError("never past " + Integer.toHexString(address) + ": " + COMPARISON.state());
    }

    private static int registerB() {
        return COMPARISON.state().registers().b();
    }

    private static Sm83State.Mode mode() {
        return COMPARISON.state().mode();
    }

    /** The stack below D000 and IE with every interrupt, still disabled. */
    private static ProgramImage readyForInterrupts(int enabled) {
        return ProgramImage.withClearedMemory().emit(0x31).word(STACK_TOP).emit(0x3E, enabled, 0xE0, 0xFF);
    }

    /** The program's addresses: where the loop begins, its CALL, the JR after it and what it calls. */
    private record Loop(int start, int callReturn, int subroutine) {
    }

    /** EI, then for ever: NOP; CALL a RET; JR. */
    private Loop loadCallLoop() {
        ProgramImage image = readyForInterrupts(ALL_REQUESTS).emit(ENABLE_INTERRUPTS);
        int start = image.address();
        int subroutine = start + 6;
        image.emit(NOP, CALL).word(subroutine);
        int callReturn = image.address();
        image.emit(0x18, 0xFA, RET);
        COMPARISON.load(image.memory());
        runPast(start);
        return new Loop(start, callReturn, subroutine);
    }

    @Test
    void aRequestArrivingAtEveryCycleOfACallAndItsReturnIsServed() {
        Loop loop = loadCallLoop();
        Set<Integer> returnAddresses = new LinkedHashSet<>();
        for (int offset = 0; offset < CYCLES_OF_A_CALL_AND_BACK; offset++) {
            cycles(offset);
            pending = 1 << offset % 5;
            int before = taken.size();
            runPast(loop.start());
            runPast(loop.start());
            assertThat(taken).as("request at cycle %d", offset).hasSize(before + 1);
            assertThat(taken.getLast().bit()).isEqualTo(1 << offset % 5);
            returnAddresses.add(taken.getLast().returnAddress());
        }
        assertThat(returnAddresses).contains(loop.subroutine(), loop.callReturn(), loop.start());
    }

    /** What a write to IF does: IRQ moves with the outputs of the edge, and counts before the next instruction. */
    @Test
    void aRequestThatComesWithTheOutputsOfAnEdgeIsServedBeforeTheNextInstruction() {
        Loop loop = loadCallLoop();
        for (int request = 1; request <= ALL_REQUESTS; request <<= 1) {
            runPast(loop.start());
            cycles(loop.callReturn() - loop.start());
            runPast(loop.callReturn());
            int before = taken.size();
            COMPARISON.cycleThatAsksAtItsEdge(0, request);
            assertThat(COMPARISON.state().instruction().address()).isEqualTo(loop.start());
            pending = request;
            cycles(DISPATCH_CYCLES);
            assertThat(taken).as("request %d", request).hasSize(before + 1);
            assertThat(taken.getLast()).isEqualTo(new Taken(request, loop.start() + 1));
        }
    }

    @Test
    void aRequestThatLastsOneCycleIsServedOnlyIfAnInstructionBeginsThen() {
        Loop loop = loadCallLoop();
        for (int offset = 0; offset < CYCLES_OF_A_CALL_AND_BACK; offset++) {
            cycles(offset);
            pending = LCD;
            cycle(false, false);
            pending = 0;
            runPast(loop.start());
            runPast(loop.start());
        }
        assertThat(taken).isNotEmpty().hasSizeLessThan(CYCLES_OF_A_CALL_AND_BACK);
    }

    /** The request goes away, or a more urgent one comes, after each of the five cycles of a dispatch. */
    @Test
    void theRequestsChangingDuringADispatchLeaveBothAlike() {
        Loop loop = loadCallLoop();
        Set<Integer> changedAt = new LinkedHashSet<>();
        for (int replacement : new int[] {0, V_BLANK, BUTTONS}) {
            for (int after = 1; after <= DISPATCH_CYCLES; after++) {
                pending = LCD;
                while (COMPARISON.state().servedInterrupt() == 0) {
                    cycle(false, false);
                }
                cycles(after - 1);
                pending = replacement;
                changedAt.add(COMPARISON.state().instruction().cycle());
                runPast(loop.start());
                runPast(loop.start());
            }
        }
        assertThat(changedAt).containsExactly(1, 2, 3, 4, 5);
    }

    @Test
    void severalRequestsAreServedByPriority() {
        ProgramImage image = readyForInterrupts(ALL_REQUESTS).emit(ENABLE_INTERRUPTS);
        int end = image.end();
        COMPARISON.load(image.memory());
        runPast(end);
        pending = ALL_REQUESTS;
        cycles(80);
        assertThat(taken).extracting(Taken::bit).containsExactly(1, 2, 4, 8, 16);
    }

    @Test
    void interruptsBeginOneInstructionAfterEi() {
        ProgramImage image = readyForInterrupts(ALL_REQUESTS).emit(ENABLE_INTERRUPTS, INC_B);
        int afterTheNextOne = image.address();
        image.emit(INC_B);
        int end = image.end();
        COMPARISON.load(image.memory());
        pending = V_BLANK;
        runPast(end);
        assertThat(taken).containsExactly(new Taken(V_BLANK, afterTheNextOne));
        assertThat(registerB()).isEqualTo(2);
    }

    @Test
    void diRightAfterEiLeavesInterruptsDisabled() {
        ProgramImage image = readyForInterrupts(ALL_REQUESTS)
                .emit(ENABLE_INTERRUPTS, DISABLE_INTERRUPTS, INC_B, INC_B);
        int end = image.end();
        COMPARISON.load(image.memory());
        pending = V_BLANK;
        runPast(end);
        cycles(20);
        assertThat(taken).isEmpty();
    }

    @Test
    void eiTwiceEnablesAfterTheFirstAndRetiAtOnce() {
        ProgramImage image = readyForInterrupts(ALL_REQUESTS).emit(ENABLE_INTERRUPTS, ENABLE_INTERRUPTS);
        int afterTheSecond = image.address();
        image.emit(INC_B);
        int end = image.end();
        COMPARISON.load(image.memory());
        pending = V_BLANK | LCD;
        runPast(end);
        assertThat(taken).containsExactly(new Taken(V_BLANK, afterTheSecond), new Taken(LCD, afterTheSecond));
    }

    @Test
    void haltWaitsForARequestAndServesItWhenInterruptsAreEnabled() {
        ProgramImage image = readyForInterrupts(LCD).emit(ENABLE_INTERRUPTS, NOP);
        int halt = image.address();
        image.emit(HALT, INC_B);
        int end = image.end();
        COMPARISON.load(image.memory());
        runPast(halt);
        cycles(10);
        pending = ALL_REQUESTS & ~LCD;
        cycles(10);
        assertThat(mode()).as("a request IE does not let through").isEqualTo(Sm83State.Mode.HALTED);
        pending = LCD;
        runPast(end);
        assertThat(taken).containsExactly(new Taken(LCD, halt + 1));
        assertThat(registerB()).isEqualTo(1);
    }

    @Test
    void haltWithInterruptsDisabledWakesWithoutServing() {
        ProgramImage image = readyForInterrupts(ALL_REQUESTS);
        int halt = image.address();
        image.emit(HALT, INC_B);
        int end = image.end();
        COMPARISON.load(image.memory());
        runPast(halt);
        cycles(10);
        assertThat(mode()).isEqualTo(Sm83State.Mode.HALTED);
        pending = LCD;
        runPast(end);
        assertThat(taken).isEmpty();
        assertThat(registerB()).isEqualTo(1);
    }

    /** With a request already waiting and IME at 0, HALT does not wait and the next byte is read twice. */
    @Test
    void theHaltBugReadsTheNextByteTwice() {
        int[][] followers = {{INC_A}, {0x06, 0x3C}, {0xCB, 0x37}, {0x21, 0x3C, 0x3C}, {0xC6, 0x07}, {0xC5}, {0xF7}};
        for (int[] follower : followers) {
            ProgramImage image = readyForInterrupts(ALL_REQUESTS).emit(0x21).word(0x0180).emit(HALT).emit(follower);
            image.emit(NOP, NOP, NOP);
            int end = image.end();
            COMPARISON.load(image.memory());
            pending = V_BLANK;
            runPast(end);
        }
        ProgramImage jump = readyForInterrupts(ALL_REQUESTS).emit(0x21).word(0x0180).emit(HALT, 0xE9);
        int target = jump.at(0x0180).end();
        COMPARISON.load(jump.memory());
        runPast(target);
        ProgramImage twice = readyForInterrupts(ALL_REQUESTS).emit(0xAF, HALT, INC_A);
        int end = twice.end();
        COMPARISON.load(twice.memory());
        runPast(end);
        assertThat(COMPARISON.state().registers().a()).isEqualTo(2);
        assertThat(taken).isEmpty();
    }

    @Test
    void haltRightAfterEiWithARequestIsServedAndReturnsToTheHalt() {
        ProgramImage image = readyForInterrupts(ALL_REQUESTS).emit(ENABLE_INTERRUPTS);
        int halt = image.address();
        image.emit(HALT, INC_B);
        COMPARISON.load(image.memory());
        pending = V_BLANK;
        runPast(halt);
        cycles(20);
        assertThat(taken).containsExactly(new Taken(V_BLANK, halt));
        assertThat(mode()).isEqualTo(Sm83State.Mode.HALTED);
    }

    @Test
    void stopWaitsForTheButtonsOnlyWithInterruptsDisabledAndEnabled() {
        runPast(stopUntilTheButtons(DISABLE_INTERRUPTS).end());
        assertThat(taken).isEmpty();
        Stop enabled = stopUntilTheButtons(ENABLE_INTERRUPTS);
        runPast(enabled.end());
        assertThat(taken).containsExactly(new Taken(BUTTONS, enabled.address() + 1));
        assertThat(registerB()).isEqualTo(1);
    }

    /** Where a program's STOP is and where the program ends. */
    private record Stop(int address, int end) {
    }

    /** Runs up to a STOP, sees the other requests leave it stopped and asks for the buttons. */
    private Stop stopUntilTheButtons(int interrupts) {
        ProgramImage image = readyForInterrupts(ALL_REQUESTS).emit(interrupts, NOP);
        int stop = image.address();
        image.emit(STOP, INC_B);
        int end = image.end();
        COMPARISON.load(image.memory());
        pending = 0;
        runPast(stop);
        pending = ALL_REQUESTS & ~BUTTONS;
        cycles(10);
        assertThat(mode()).isEqualTo(Sm83State.Mode.STOPPED);
        pending = BUTTONS;
        return new Stop(stop, end);
    }

    /** A request for the buttons that was there before STOP; and STOP with no interrupt enabled, which stays. */
    @Test
    void stopWithTheButtonsAlreadyAskingOrNotEnabled() {
        ProgramImage pendingBefore = readyForInterrupts(BUTTONS).emit(STOP, INC_B);
        int end = pendingBefore.end();
        COMPARISON.load(pendingBefore.memory());
        pending = BUTTONS;
        runPast(end);
        ProgramImage disabled = readyForInterrupts(V_BLANK);
        int stop = disabled.address();
        disabled.emit(STOP, INC_B);
        COMPARISON.load(disabled.memory());
        pending = 0;
        runPast(stop);
        pending = BUTTONS;
        cycles(10);
        assertThat(mode()).isEqualTo(Sm83State.Mode.STOPPED);
    }

    /**
     * A routine in the high RAM that counts in it, calls, pushes and also reads and writes outside, which the DMA takes
     * from it. Loaded by the program, as a game does before it starts the copy.
     */
    private void loadRoutineInHighRam() {
        int[] routine = {
                0x21, 0xC0, 0xFF,       // FF80 LD HL,FFC0
                0x34, 0x7E,             // FF83 INC (HL); LD A,(HL)
                0xF5, 0xC1,             // PUSH AF; POP BC
                0xCD, 0x93, 0xFF,       // CALL FF93
                0xFA, 0x00, 0xC0,       // LD A,(C000)
                0xEA, 0x01, 0xC0,       // LD (C001),A
                0x18, 0xF1,             // JR FF83
                0x00,
                0xC9};                  // FF93 RET
        ProgramImage image = ProgramImage.withClearedMemory().emit(0x31).word(0xFFF0).emit(0x21).word(0xFF80);
        for (int value : routine) {
            image.emit(0x3E, value, 0x22);
        }
        image.emit(0xC3).word(0xFF80);
        image.at(0xC000).emit(0x5A);
        COMPARISON.load(image.memory());
        runPast(HIGH_RAM_LOOP);
    }

    @Test
    void theDmaTakingTheBusAtEveryCycleOfARoutineInHighRam() {
        loadRoutineInHighRam();
        Random random = new Random(160);
        int cyclesOfTheLoop = cyclesUntilPast(HIGH_RAM_LOOP);
        for (int offset = 0; offset < cyclesOfTheLoop; offset++) {
            for (int length : FULL ? LENGTHS : new int[] {LENGTHS[offset % LENGTHS.length]}) {
                cycles(offset);
                for (int released = 0; released < length; released++) {
                    COMPARISON.copyPutsOnDataIn(random.nextInt(256));
                    cycle(true, false);
                }
                runPast(HIGH_RAM_LOOP);
            }
        }
        for (int cycle = 0; cycle < 2 * cyclesOfTheLoop; cycle++) {
            COMPARISON.copyPutsOnDataIn(random.nextInt(256));
            cycle(cycle % 2 == 0, false);
        }
        assertThat(COMPARISON.state().busDuringDmaAddress()).isNotEqualTo(Sm83State.NO_ADDRESS);
        assertThat(mode()).isEqualTo(Sm83State.Mode.RUNNING);
        assertThat(COMPARISON.sameMemories()).isTrue();
    }

    /** As the video does it: DMA rises and falls after an edge, with CLK still 1. */
    @Test
    void theDmaRisingAndFallingWhileTheClockIsHigh() {
        loadRoutineInHighRam();
        Random random = new Random(161);
        int cyclesOfTheLoop = cyclesUntilPast(HIGH_RAM_LOOP);
        for (int offset = 0; offset < cyclesOfTheLoop; offset++) {
            COMPARISON.copyPutsOnDataIn(random.nextInt(256));
            cycles(offset);
            COMPARISON.cycleWithDmaChangingWhileTheClockIsHigh(pending, false, true);
            noteWhatWasTaken();
            for (int released = 1; released < LENGTHS[offset % LENGTHS.length]; released++) {
                cycle(true, false);
            }
            COMPARISON.cycleWithDmaChangingWhileTheClockIsHigh(pending, true, false);
            noteWhatWasTaken();
            runPast(HIGH_RAM_LOOP);
        }
        assertThat(COMPARISON.state().busDuringDmaAddress()).isNotEqualTo(Sm83State.NO_ADDRESS);
        assertThat(mode()).isEqualTo(Sm83State.Mode.RUNNING);
        assertThat(COMPARISON.sameMemories()).isTrue();
    }

    private int cyclesUntilPast(int address) {
        int count = 0;
        do {
            cycle(false, false);
            count++;
        } while (COMPARISON.state().instruction().address() != address
                || COMPARISON.state().instruction().cycle() != COMPARISON.state().instruction().cycles());
        return count;
    }

    /**
     * A loop that reads only what it wrote since the reset: it calls, counts in the high RAM, writes outside, halts for
     * the LCD and stops for the buttons, with interrupts enabled.
     */
    private Loop loadLoopToReset() {
        ProgramImage image = ProgramImage.withVectors().emit(0x31).word(0xFFF0).emit(0xAF, 0xE0, 0x90);
        image.emit(0x3E, LCD | BUTTONS, 0xE0, 0xFF, ENABLE_INTERRUPTS);
        int start = image.address();
        int subroutine = start + 16;
        image.emit(NOP, CALL).word(subroutine);
        image.emit(0x21).word(0xFF90);
        image.emit(0x34, 0x7E, 0xEA).word(0xC000);
        image.emit(HALT, STOP);
        image.emit(0x18, 0xF0, RET);
        COMPARISON.load(image.memory());
        return new Loop(start, start + 4, subroutine);
    }

    private void reset(int cyclesHeld, boolean busReleased) {
        for (int cycle = 0; cycle < cyclesHeld; cycle++) {
            cycle(busReleased, true);
            assertThat(COMPARISON.state().registers().pc()).isZero();
        }
    }

    /** The requests that keep the loop to reset going. */
    private void cycleOfTheLoopToReset() {
        Sm83State.Mode mode = mode();
        pending |= mode == Sm83State.Mode.HALTED ? LCD : 0;
        pending |= mode == Sm83State.Mode.STOPPED ? BUTTONS : 0;
        cycle(false, false);
    }

    /** Held for one to four cycles from every cycle of the loop, dispatches, HALT and STOP included. */
    @Test
    void resetAtEveryCycleStartsAgainAlike() {
        Loop loop = loadLoopToReset();
        Set<Sm83State.Mode> resetIn = new LinkedHashSet<>();
        int servedWhenReset = 0;
        int cyclesOfTheLoop = 45;
        for (int offset = 0; offset < cyclesOfTheLoop; offset++) {
            for (int length : FULL ? LENGTHS : new int[] {LENGTHS[offset % LENGTHS.length]}) {
                pending = 0;
                while (COMPARISON.state().instruction().address() != loop.start()) {
                    cycleOfTheLoopToReset();
                }
                for (int cycle = 0; cycle < offset; cycle++) {
                    cycleOfTheLoopToReset();
                }
                resetIn.add(mode());
                servedWhenReset += COMPARISON.state().servedInterrupt() == 0 ? 0 : 1;
                pending = 0;
                reset(length, offset % 7 == 0);
            }
        }
        assertThat(resetIn).contains(Sm83State.Mode.RUNNING, Sm83State.Mode.HALTED, Sm83State.Mode.STOPPED);
        assertThat(servedWhenReset).isPositive();
        assertThat(taken).isNotEmpty();
        assertThat(COMPARISON.sameMemories()).isTrue();
    }

    /**
     * The one accepted difference in when RST acts (decided by the user, 2026-12-24): CLR is RST AND CLK, a single gate
     * to look at, so a press while CLK is 1 clears the parts at once; the Java core takes RST only at an edge and a
     * press that ends before the next one does nothing to it. A press that lasts past an edge leaves both the same.
     */
    @Test
    void resetPressedWhileTheClockIsHighClearsThePartsAtOnceAndTheJavaCoreAtTheEdge() {
        CoreComparison comparison = new CoreComparison(ProgramImage.of());
        comparison.run(4);
        comparison.cycleWithResetPressedWhileTheClockIsHigh();
        assertThat(comparison.output(Net.ADDRESS_PINS)).isEqualTo(5);
        assertThat(comparison.partsOutput(Net.ADDRESS_PINS)).isZero();
    }
}
