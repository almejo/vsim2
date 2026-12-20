package cl.almejo.vsim.core.computer.sm83;

import static cl.almejo.vsim.core.computer.sm83.Sm83Flags.CARRY;
import static cl.almejo.vsim.core.computer.sm83.Sm83Flags.ZERO;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Each family of instructions does what its name says, on registers, memory and the stack. */
class Sm83InstructionsTest {

    private static final int START = 0xC000;
    private static final int[] REGISTER_CODES = {0, 1, 2, 3, 4, 5, 7};

    private static int register(Sm83State state, int code) {
        return switch (code) {
            case 0 -> state.registers().b();
            case 1 -> state.registers().c();
            case 2 -> state.registers().d();
            case 3 -> state.registers().e();
            case 4 -> state.registers().h();
            case 5 -> state.registers().l();
            case 7 -> state.registers().a();
            default -> throw new IllegalArgumentException("code " + code);
        };
    }

    private static Sm83StartState distinctRegisters() {
        return Sm83StartState.at(START).a(0x77).bc(0x1122).de(0x3344).hl(0x5566).sp(0xD000);
    }

    private static Sm83Bench runOne(Sm83StartState start, int... program) {
        return runOne(new Sm83Bench().start(start).load(START, program));
    }

    /** One instruction of a bench that is already loaded (with memory too). */
    private static Sm83Bench runOne(Sm83Bench loaded) {
        loaded.instruction();
        return loaded;
    }

    @Test
    void everyRegisterToRegisterLoadCopiesItsSource() {
        for (int target : REGISTER_CODES) {
            for (int source : REGISTER_CODES) {
                Sm83State before = distinctRegisters().build();
                Sm83State after = runOne(distinctRegisters(), 0x40 | target << 3 | source).state();
                assertThat(register(after, target)).as("LD %d,%d", target, source).isEqualTo(register(before, source));
                assertThat(after.registers().pc()).isEqualTo(START + 1);
            }
        }
    }

    @Test
    void loadsOfAnImmediateByteAndThroughHlReachEveryRegister() {
        for (int target : REGISTER_CODES) {
            assertThat(register(runOne(distinctRegisters(), 0x06 | target << 3, 0xA5).state(), target)).isEqualTo(0xA5);
            Sm83Bench fromMemory = runOne(new Sm83Bench().start(distinctRegisters()).load(START, 0x46 | target << 3)
                    .load(0x5566, 0x5A));
            assertThat(register(fromMemory.state(), target)).isEqualTo(0x5A);
        }
        for (int source : REGISTER_CODES) {
            Sm83Bench stored = runOne(distinctRegisters(), 0x70 | source);
            assertThat(stored.bus.at(0x5566)).isEqualTo(register(distinctRegisters().build(), source));
        }
        assertThat(runOne(distinctRegisters(), 0x36, 0x99).bus.at(0x5566)).isEqualTo(0x99);
    }

    @Test
    void theAccumulatorGoesToAndFromBcDeAndHlWithHlMovingAfterwards() {
        assertThat(runOne(distinctRegisters(), 0x02).bus.at(0x1122)).isEqualTo(0x77);
        assertThat(runOne(distinctRegisters(), 0x12).bus.at(0x3344)).isEqualTo(0x77);
        Sm83Bench increment = runOne(distinctRegisters(), 0x22);
        assertThat(increment.bus.at(0x5566)).isEqualTo(0x77);
        assertThat(increment.state().registers().l()).isEqualTo(0x67);
        Sm83Bench decrement = runOne(distinctRegisters().hl(0x5600), 0x32);
        assertThat(decrement.bus.at(0x5600)).isEqualTo(0x77);
        assertThat(decrement.state().registers()).extracting(Sm83State.Registers::h,
                Sm83State.Registers::l).containsExactly(0x55, 0xFF);
        Sm83Bench loaded = runOne(new Sm83Bench().start(distinctRegisters()).load(START, 0x2A).load(0x5566, 0x31));
        assertThat(loaded.state().registers()).extracting(Sm83State.Registers::a,
                Sm83State.Registers::l).containsExactly(0x31, 0x67);
    }

    @Test
    void sixteenBitLoadsIncrementsAndDecrementsWorkOnTheirPair() {
        Sm83State loaded = runOne(distinctRegisters(), 0x11, 0xCD, 0xAB).state();
        assertThat(loaded.registers()).extracting(Sm83State.Registers::d, Sm83State.Registers::e,
                Sm83State.Registers::pc).containsExactly(0xAB, 0xCD, START + 3);
        assertThat(runOne(distinctRegisters(), 0x31, 0xFE, 0xFF).state().registers().sp()).isEqualTo(0xFFFE);
        assertThat(runOne(distinctRegisters().bc(0x00FF), 0x03).state().registers())
                .extracting(Sm83State.Registers::b, Sm83State.Registers::c).containsExactly(0x01, 0x00);
        assertThat(runOne(distinctRegisters().sp(0), 0x3B).state().registers().sp()).isEqualTo(0xFFFF);
        assertThat(runOne(distinctRegisters().f(0xF0), 0x23).state().registers().f()).isEqualTo(0xF0);
        assertThat(runOne(distinctRegisters(), 0xF9).state().registers().sp()).isEqualTo(0x5566);
    }

    @Test
    void highPageLoadsAddFf00ToTheirByte() {
        assertThat(runOne(distinctRegisters(), 0xE0, 0x80).bus.at(0xFF80)).isEqualTo(0x77);
        assertThat(runOne(distinctRegisters(), 0xE2).bus.at(0xFF22)).isEqualTo(0x77);
        Sm83Bench fromHighPage = runOne(new Sm83Bench().start(distinctRegisters()).load(START, 0xF0, 0x44)
                .load(0xFF44, 0x90));
        assertThat(fromHighPage.state().registers().a()).isEqualTo(0x90);
        Sm83Bench throughC = runOne(new Sm83Bench().start(distinctRegisters()).load(START, 0xF2).load(0xFF22, 0x12));
        assertThat(throughC.state().registers().a()).isEqualTo(0x12);
        assertThat(runOne(distinctRegisters(), 0xEA, 0x00, 0xD8).bus.at(0xD800)).isEqualTo(0x77);
        Sm83Bench absolute = runOne(new Sm83Bench().start(distinctRegisters()).load(START, 0xFA, 0x00, 0xD8)
                .load(0xD800, 0x3C));
        assertThat(absolute.state().registers().a()).isEqualTo(0x3C);
    }

    @Test
    void pushThenPopGivesThePairBackAndPopAfClearsTheLowFlagBits() {
        Sm83Bench bench = new Sm83Bench().start(distinctRegisters()).load(START, 0xD5, 0xC1, 0xC5, 0xF1);
        bench.instructions(4);
        assertThat(bench.state().registers()).extracting(Sm83State.Registers::b, Sm83State.Registers::c,
                Sm83State.Registers::a, Sm83State.Registers::f,
                Sm83State.Registers::sp).containsExactly(0x33, 0x44, 0x33, 0x40, 0xD000);
        Sm83Bench pushAf = runOne(distinctRegisters().f(0xB0), 0xF5);
        assertThat(new int[] {pushAf.bus.at(0xCFFF), pushAf.bus.at(0xCFFE)}).containsExactly(0x77, 0xB0);
    }

    @Test
    void jumpsGoWhereTheySayAndAJumpToItselfStaysThere() {
        assertThat(runOne(distinctRegisters(), 0xC3, 0x50, 0x01).state().registers().pc()).isEqualTo(0x0150);
        assertThat(runOne(distinctRegisters(), 0xE9).state().registers().pc()).isEqualTo(0x5566);
        assertThat(runOne(distinctRegisters(), 0x18, 0x05).state().registers().pc()).isEqualTo(START + 7);
        assertThat(runOne(distinctRegisters(), 0x18, 0xFE).state().registers().pc()).isEqualTo(START);
        assertThat(runOne(distinctRegisters(), 0xC3, 0x00, 0xC0).state().registers().pc()).isEqualTo(START);
        Sm83Bench loop = new Sm83Bench().start(distinctRegisters()).load(START, 0x18, 0xFE);
        loop.instructions(10);
        assertThat(loop.state().registers().pc()).isEqualTo(START);
    }

    @Test
    void conditionalJumpsFollowTheirFlag() {
        int[][] cases = {
            {0x20, 0, 1}, {0x20, ZERO, 0}, {0x28, ZERO, 1}, {0x28, 0, 0},
            {0x30, 0, 1}, {0x30, CARRY, 0}, {0x38, CARRY, 1}, {0x38, 0, 0},
        };
        for (int[] jump : cases) {
            int relative = runOne(distinctRegisters().f(jump[1]), jump[0], 0x10).state().registers().pc();
            assertThat(relative).as("JR %02X", jump[0]).isEqualTo(jump[2] == 1 ? START + 0x12 : START + 2);
            int absolute = runOne(distinctRegisters().f(jump[1]), jump[0] + 0xA2, 0x00, 0x20).state().registers().pc();
            assertThat(absolute).as("JP %02X", jump[0] + 0xA2).isEqualTo(jump[2] == 1 ? 0x2000 : START + 3);
        }
    }

    @Test
    void callsAndReturnsUseTheStackAndConditionalOnesFollowTheirFlag() {
        Sm83Bench bench = runOne(new Sm83Bench().start(distinctRegisters()).load(START, 0xCD, 0x00, 0xC1)
                .load(0xC100, 0xC9));
        assertThat(bench.state().registers()).extracting(Sm83State.Registers::pc,
                Sm83State.Registers::sp).containsExactly(0xC100, 0xCFFE);
        bench.instruction();
        assertThat(bench.state().registers()).extracting(Sm83State.Registers::pc,
                Sm83State.Registers::sp).containsExactly(START + 3, 0xD000);
        assertThat(runOne(distinctRegisters().f(ZERO), 0xC4, 0x00, 0xC1).state().registers())
                .extracting(Sm83State.Registers::pc, Sm83State.Registers::sp).containsExactly(START + 3, 0xD000);
        assertThat(runOne(distinctRegisters().f(CARRY), 0xDC, 0x00, 0xC1).state().registers().pc()).isEqualTo(0xC100);
        Sm83Bench conditionalReturn = runOne(new Sm83Bench().start(distinctRegisters().f(CARRY)).load(START, 0xD8)
                .load(0xD000, 0x34, 0x12));
        assertThat(conditionalReturn.state().registers()).extracting(Sm83State.Registers::pc,
                Sm83State.Registers::sp).containsExactly(0x1234, 0xD002);
    }

    @Test
    void restartsPushTheNextAddressAndJumpToTheirVector() {
        for (int vector = 0; vector < 8; vector++) {
            Sm83Bench bench = runOne(distinctRegisters(), 0xC7 | vector << 3);
            assertThat(bench.state().registers()).extracting(Sm83State.Registers::pc,
                    Sm83State.Registers::sp).containsExactly(vector * 8, 0xCFFE);
            assertThat(new int[] {bench.bus.at(0xCFFF), bench.bus.at(0xCFFE)}).containsExactly(0xC0, 0x01);
        }
    }

    @Test
    void storingTheStackPointerAtAnAddressWritesBothBytes() {
        Sm83Bench bench = runOne(distinctRegisters().sp(0xFFF8), 0x08, 0x00, 0xD8);
        assertThat(new int[] {bench.bus.at(0xD800), bench.bus.at(0xD801)}).containsExactly(0xF8, 0xFF);
    }

    @Test
    void cbInstructionsReachEveryRegisterAndMemory() {
        for (int code : REGISTER_CODES) {
            Sm83State after = runOne(distinctRegisters(), 0xCB, 0xC0 | 7 << 3 | code).state();
            assertThat(register(after, code)).isEqualTo(register(distinctRegisters().build(), code) | 0x80);
            assertThat(after.registers().pc()).isEqualTo(START + 2);
        }
        Sm83Bench memory = runOne(new Sm83Bench().start(distinctRegisters()).load(START, 0xCB, 0x86)
                .load(0x5566, 0xFF));
        assertThat(memory.bus.at(0x5566)).isEqualTo(0xFE);
    }

    @Test
    void incrementingAndDecrementingMemoryChangesTheByteAtHl() {
        Sm83Bench incremented = runOne(new Sm83Bench().start(distinctRegisters()).load(START, 0x34).load(0x5566, 0xFF));
        assertThat(incremented.bus.at(0x5566)).isZero();
        assertThat(incremented.state().registers().f()).isEqualTo(ZERO | Sm83Flags.HALF_CARRY);
        Sm83Bench decremented = runOne(new Sm83Bench().start(distinctRegisters()).load(START, 0x35).load(0x5566, 0x01));
        assertThat(decremented.bus.at(0x5566)).isZero();
    }
}
