package cl.almejo.vsim.core.computer.sm83;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Resets, and saving and restoring the whole state at any cycle, in the middle of an instruction too. */
class Sm83StateTest {

    /**
     * A program that touches every kind of cycle: calls, pushes, memory changes, CB, conditional jumps, an EI that
     * acts later, and a loop. It counts in the memory at D000 and calls a subroutine that rotates it.
     */
    private static final int[] PROGRAM = {
        0x31, 0x00, 0xE0,       // 0000 LD SP,E000
        0x21, 0x00, 0xD0,       // 0003 LD HL,D000
        0xFB,                   // 0006 EI
        0x34,                   // 0007 INC (HL)
        0xCD, 0x20, 0x00,       // 0008 CALL 0020
        0xCB, 0x46,             // 000B BIT 0,(HL)
        0x28, 0xF8,             // 000D JR Z,0007
        0xC5,                   // 000F PUSH BC
        0xF1,                   // 0010 POP AF
        0x27,                   // 0011 DAA
        0x08, 0x10, 0xD0,       // 0012 LD (D010),SP
        0xC3, 0x07, 0x00,       // 0015 JP 0007
        0, 0, 0, 0, 0, 0, 0, 0, // 0018
        0x7E,                   // 0020 LD A,(HL)
        0xCB, 0x0F,             // 0021 RRC A
        0x47,                   // 0023 LD B,A
        0xE8, 0xFE,             // 0024 ADD SP,-2
        0xE8, 0x02,             // 0026 ADD SP,2
        0xC9,                   // 0028 RET
    };
    private static final int CYCLES = 600;
    /** The timer interrupt (bit 2) is asked for in the cycles between these two, in the middle of the program. */
    private static final int TIMER_INTERRUPT = 0b00100;
    private static final int TIMER_REQUEST_AFTER = 300;
    private static final int TIMER_REQUEST_BEFORE = 320;
    /** The seeded rewinding run goes back one cycle in this many, from 1 up to this many cycles. */
    private static final int REWIND_ONE_IN = 7;
    private static final int MOST_CYCLES_BACK = 12;
    private static final long SEED = 83;

    private static final int INTERRUPT_HANDLER = 0x50;
    private static final int RETI = 0xD9;
    /** Where the program writes: its counter, the stack pointer it stores and the stack. */
    private static final int DATA = 0xD000;
    private static final int DATA_SIZE = 0x1000;

    private static Sm83Bench programBench() {
        Sm83Bench bench = new Sm83Bench();
        loadProgram(bench.bus);
        return bench;
    }

    private static void loadProgram(Sm83TestBus bus) {
        bus.load(0, PROGRAM);
        bus.load(INTERRUPT_HANDLER, RETI);
    }

    private static int requestsAt(int cycle) {
        return cycle > TIMER_REQUEST_AFTER && cycle < TIMER_REQUEST_BEFORE ? TIMER_INTERRUPT : 0;
    }

    @Test
    void aResetWithRegistersAtZeroStartsAtTheStartAddress() {
        Sm83Core core = new Sm83Core(new Sm83Options(0x0150, Sm83Options.StartRegisters.ZERO, false));
        core.reset();
        Sm83State state = core.state();
        assertThat(state.registers()).extracting(Sm83State.Registers::a, Sm83State.Registers::f,
                Sm83State.Registers::sp, Sm83State.Registers::pc).containsExactly(0, 0, 0, 0x0150);
        assertThat(state.ime()).isFalse();
        assertThat(state.mode()).isEqualTo(Sm83State.Mode.RUNNING);
        assertThat(state.instruction().cycle()).isZero();
    }

    @Test
    void aResetLikeAGameBoyLeavesItsRegisters() {
        Sm83Core core = new Sm83Core(new Sm83Options(0x0100, Sm83Options.StartRegisters.GAME_BOY, false));
        core.reset();
        assertThat(core.state().registers()).isEqualTo(new Sm83State.Registers(0x01, 0xB0, 0x00, 0x13, 0x00, 0xD8,
                0x01, 0x4D, 0xFFFE, 0x0100));
    }

    @Test
    void theStartAddressMustFitSixteenBits() {
        assertThatThrownBy(() -> new Sm83Options(0x10000, Sm83Options.StartRegisters.ZERO, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Sm83Options(-1, Sm83Options.StartRegisters.ZERO, false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aNewCoreIsAlreadyReset() {
        Sm83Core core = new Sm83Core(new Sm83Options(0x0100, Sm83Options.StartRegisters.GAME_BOY, false));
        assertThat(core.state().registers().pc()).isEqualTo(0x0100);
        assertThat(core.lastAccess().kind()).isEqualTo(Sm83Access.Kind.NONE);
    }

    @Test
    void aResetInTheMiddleOfAnInstructionStartsCleanly() {
        Sm83Bench bench = programBench();
        bench.core.reset();
        for (int index = 0; index < 10; index++) {
            bench.cycle();
        }
        bench.core.reset();
        Sm83Bench straight = programBench();
        straight.core.reset();
        assertThat(bench.state()).isEqualTo(straight.state());
    }

    @Test
    void restoringTheStateOfAnyCycleGoesOnExactlyAsTheStraightRun() {
        Sm83Bench straight = programBench();
        straight.core.reset();
        List<Sm83State> states = new ArrayList<>();
        for (int cycle = 0; cycle < CYCLES; cycle++) {
            straight.interruptsRequested = requestsAt(cycle);
            straight.cycle();
            states.add(straight.state());
        }
        for (int cycle = 0; cycle < CYCLES - 1; cycle++) {
            Sm83Core restored = new Sm83Core(Sm83Options.defaults());
            restored.restore(states.get(cycle));
            assertThat(restored.state()).isEqualTo(states.get(cycle));
            restored.cycle(replayMemory(cycle, states), requestsAt(cycle + 1));
            assertThat(restored.state()).as("cycle %d", cycle + 1).isEqualTo(states.get(cycle + 1));
        }
    }

    /** The memory after {@code cycles + 1} cycles of the straight run, rebuilt from its writes. */
    private static Sm83TestBus replayMemory(int cycle, List<Sm83State> states) {
        Sm83TestBus bus = new Sm83TestBus();
        loadProgram(bus);
        for (int index = 0; index <= cycle; index++) {
            Sm83Access access = states.get(index).progress().lastAccess();
            if (access.kind() == Sm83Access.Kind.WRITE) {
                bus.load(access.address(), access.value());
            }
        }
        return bus;
    }

    @Test
    void aRunThatGoesBackAndRedoesCyclesEndsLikeAStraightRun() {
        Sm83Bench straight = programBench();
        straight.core.reset();
        for (int cycle = 0; cycle < CYCLES; cycle++) {
            straight.interruptsRequested = requestsAt(cycle);
            straight.cycle();
        }
        Sm83Bench rewinding = programBench();
        rewinding.core.reset();
        Random random = new Random(SEED);
        List<Sm83State> history = new ArrayList<>();
        List<int[]> memories = new ArrayList<>();
        while (history.size() < CYCLES) {
            history.add(rewinding.state());
            memories.add(snapshot(rewinding.bus));
            rewinding.interruptsRequested = requestsAt(history.size() - 1);
            rewinding.cycle();
            if (random.nextInt(REWIND_ONE_IN) == 0) {
                int back = Math.min(history.size(), 1 + random.nextInt(MOST_CYCLES_BACK));
                int target = history.size() - back;
                rewinding.core.restore(history.get(target));
                rewinding.bus.load(DATA, memories.get(target));
                history.subList(target, history.size()).clear();
                memories.subList(target, memories.size()).clear();
            }
        }
        assertThat(rewinding.state()).isEqualTo(straight.state());
        assertThat(snapshot(rewinding.bus)).isEqualTo(snapshot(straight.bus));
    }

    private static int[] snapshot(Sm83TestBus bus) {
        int[] memory = new int[DATA_SIZE];
        for (int index = 0; index < memory.length; index++) {
            memory[index] = bus.at(DATA + index);
        }
        return memory;
    }
}
