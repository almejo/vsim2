package cl.almejo.vsim.core.computer.sm83;

import static cl.almejo.vsim.core.computer.sm83.Sm83StartState.FLAG_C;
import static cl.almejo.vsim.core.computer.sm83.Sm83StartState.FLAG_H;
import static cl.almejo.vsim.core.computer.sm83.Sm83StartState.FLAG_N;
import static cl.almejo.vsim.core.computer.sm83.Sm83StartState.FLAG_Z;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * The cases of the Spock specifications of OSOM, the user's emulator the core comes from (ALU, DAA, rotations, CB on
 * memory, SWAP, the stack pointer additions, SCF and CCF), rewritten here: one instruction at C000 with HL at D000.
 */
class Sm83OsomCasesTest {

    private static final int START = 0xC000;
    private static final int MEMORY = 0xD000;

    /** The registers and memory after one instruction, asserted in a chain. */
    private record Outcome(String name, Sm83State state, Sm83TestBus bus) {

        Outcome a(int expected) {
            assertThat(state.a()).as("%s: A", name).isEqualTo(expected);
            return this;
        }

        Outcome b(int expected) {
            assertThat(state.b()).as("%s: B", name).isEqualTo(expected);
            return this;
        }

        Outcome memory(int expected) {
            assertThat(bus.at(MEMORY)).as("%s: (HL)", name).isEqualTo(expected);
            return this;
        }

        Outcome set(int flags) {
            assertThat(state.f() & flags).as("%s: flags set", name).isEqualTo(flags);
            return this;
        }

        Outcome clear(int flags) {
            assertThat(state.f() & flags).as("%s: flags clear", name).isZero();
            return this;
        }
    }

    private static Outcome run(String name, int accumulator, int flags, int registerB, int memory, int... program) {
        Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START).a(accumulator).f(flags).bc(registerB << 8)
                .hl(MEMORY)).load(START, program).load(MEMORY, memory);
        bench.instruction();
        return new Outcome(name, bench.state(), bench.bus);
    }

    @Test
    void decimalAdjustCasesOfDaaSpec() {
        run("0x15 + 0x27 = BCD 0x42", 0x3C, FLAG_H, 0, 0, 0x27).a(0x42).clear(FLAG_Z);
        run("lower nibble > 9 triggers correction", 0x0A, 0, 0, 0, 0x27).a(0x10);
        run("upper nibble > 9 triggers carry", 0xA0, 0, 0, 0, 0x27).a(0x00).set(FLAG_C | FLAG_Z);
        run("after subtraction: half-carry correction", 0xFA, FLAG_N | FLAG_H, 0, 0, 0x27).a(0xF4);
        run("after subtraction: carry correction", 0x60, FLAG_N | FLAG_C, 0, 0, 0x27).a(0x00).set(FLAG_Z);
        run("always clears half-carry", 0x00, FLAG_H, 0, 0, 0x27).clear(FLAG_H);
        run("carry-only input sets carry in output", 0x00, FLAG_C, 0, 0, 0x27).a(0x60).set(FLAG_C);
    }

    @Test
    void addWithCarryAndSubtractWithCarryCasesOfAluCarryAwareSpec() {
        run("ADC carry=0", 0x10, 0, 0x05, 0, 0x88).a(0x15).clear(FLAG_Z | FLAG_N | FLAG_H | FLAG_C);
        run("ADC carry=1", 0x10, FLAG_C, 0x05, 0, 0x88).a(0x16).clear(FLAG_Z | FLAG_N | FLAG_H | FLAG_C);
        run("ADC to zero", 0xFF, FLAG_C, 0x00, 0, 0x88).a(0x00).set(FLAG_Z | FLAG_H | FLAG_C).clear(FLAG_N);
        run("ADC half carry", 0x0F, 0, 0x01, 0, 0x88).a(0x10).set(FLAG_H).clear(FLAG_C);
        run("ADC carry", 0xF0, 0, 0x20, 0, 0x88).a(0x10).set(FLAG_C);
        run("ADC clears N", 0x10, FLAG_N, 0x05, 0, 0x88).clear(FLAG_N);
        run("SBC carry=0", 0x10, 0, 0x05, 0, 0x98).a(0x0B).set(FLAG_N | FLAG_H).clear(FLAG_Z | FLAG_C);
        run("SBC carry=1", 0x10, FLAG_C, 0x05, 0, 0x98).a(0x0A).set(FLAG_N | FLAG_H).clear(FLAG_Z | FLAG_C);
        run("SBC to zero", 0x01, 0, 0x01, 0, 0x98).a(0x00).set(FLAG_Z);
        run("SBC half borrow", 0x10, 0, 0x01, 0, 0x98).set(FLAG_H);
        run("SBC borrow", 0x00, 0, 0x01, 0, 0x98).a(0xFF).set(FLAG_C);
        run("SBC sets N", 0x10, 0, 0x05, 0, 0x98).set(FLAG_N);
        run("XOR B", 0xFF, 0, 0x0F, 0, 0xA8).a(0xF0).clear(FLAG_Z | FLAG_N | FLAG_H | FLAG_C);
        run("CP B equal", 0x10, 0, 0x10, 0, 0xB8).a(0x10).set(FLAG_Z | FLAG_N).clear(FLAG_C);
    }

    @Test
    void immediateAndMemoryCasesOfImmediateAluSpecAndMemoryAluSpec() {
        run("ADD A,n", 0x10, 0, 0, 0, 0xC6, 0x05).a(0x15).clear(FLAG_N | FLAG_Z);
        run("ADD A,n overflow", 0xFF, 0, 0, 0, 0xC6, 0x01).a(0x00).set(FLAG_Z | FLAG_H | FLAG_C);
        run("ADC A,n", 0x10, FLAG_C, 0, 0, 0xCE, 0x05).a(0x16);
        run("SUB n", 0x10, 0, 0, 0, 0xD6, 0x05).a(0x0B).set(FLAG_N);
        run("SUB n underflow", 0x00, 0, 0, 0, 0xD6, 0x01).a(0xFF).set(FLAG_C);
        run("SBC A,n", 0x10, FLAG_C, 0, 0, 0xDE, 0x05).a(0x0A).set(FLAG_N);
        run("XOR n", 0xFF, 0, 0, 0, 0xEE, 0x0F).a(0xF0).clear(FLAG_Z | FLAG_C);
        run("OR n", 0xF0, 0, 0, 0, 0xF6, 0x0F).a(0xFF).clear(FLAG_Z | FLAG_C);
        run("ADC A,(HL)", 0x10, FLAG_C, 0, 0x05, 0x8E).a(0x16).clear(FLAG_N);
        run("SUB (HL)", 0x10, 0, 0, 0x05, 0x96).a(0x0B).set(FLAG_N).clear(FLAG_Z | FLAG_C);
        run("SBC A,(HL)", 0x10, FLAG_C, 0, 0x05, 0x9E).a(0x0A).set(FLAG_N);
        run("AND (HL)", 0xFF, 0, 0, 0x0F, 0xA6).a(0x0F).set(FLAG_H).clear(FLAG_Z | FLAG_C | FLAG_N);
        run("XOR (HL)", 0xFF, 0, 0, 0xFF, 0xAE).a(0x00).set(FLAG_Z).clear(FLAG_N);
    }

    @Test
    void accumulatorRotationCasesOfRotateASpec() {
        run("RLCA", 0x85, 0, 0, 0, 0x07).a(0x0B).set(FLAG_C).clear(FLAG_Z | FLAG_N | FLAG_H);
        run("RLCA bit 7 clear", 0x01, 0, 0, 0, 0x07).a(0x02).clear(FLAG_C);
        run("RLCA never sets zero", 0x00, FLAG_Z, 0, 0, 0x07).clear(FLAG_Z);
        run("RRCA", 0x01, 0, 0, 0, 0x0F).a(0x80).set(FLAG_C).clear(FLAG_Z | FLAG_N | FLAG_H);
        run("RRCA bit 0 clear", 0x02, 0, 0, 0, 0x0F).a(0x01).clear(FLAG_C);
        run("RRA through carry", 0x01, 0, 0, 0, 0x1F).a(0x00).set(FLAG_C).clear(FLAG_Z);
        run("RRA carry into bit 7", 0x00, FLAG_C, 0, 0, 0x1F).a(0x80).clear(FLAG_C | FLAG_Z);
        run("RRA clears Z N H", 0x01, FLAG_Z | FLAG_N | FLAG_H, 0, 0, 0x1F).clear(FLAG_Z | FLAG_N | FLAG_H);
    }

    @Test
    void cbOnMemoryCasesOfCbAhlSpec() {
        run("RLC (HL)", 0, 0, 0, 0x85, 0xCB, 0x06).memory(0x0B).set(FLAG_C).clear(FLAG_Z);
        run("RRC (HL)", 0, 0, 0, 0x01, 0xCB, 0x0E).memory(0x80).set(FLAG_C);
        run("RL (HL)", 0, FLAG_C, 0, 0x80, 0xCB, 0x16).memory(0x01).set(FLAG_C);
        run("RR (HL)", 0, FLAG_C, 0, 0x01, 0xCB, 0x1E).memory(0x80).set(FLAG_C);
        run("SLA (HL)", 0, 0, 0, 0x81, 0xCB, 0x26).memory(0x02).set(FLAG_C).clear(FLAG_Z);
        run("SRA (HL)", 0, 0, 0, 0x82, 0xCB, 0x2E).memory(0xC1).clear(FLAG_C);
        run("SWAP (HL)", 0, 0, 0, 0xF1, 0xCB, 0x36).memory(0x1F).clear(FLAG_Z | FLAG_C);
        run("SWAP (HL) zero", 0, 0, 0, 0x00, 0xCB, 0x36).memory(0x00).set(FLAG_Z);
        run("SRL (HL)", 0, 0, 0, 0x81, 0xCB, 0x3E).memory(0x40).set(FLAG_C);
        run("BIT 0,(HL) clear", 0, 0, 0, 0xFE, 0xCB, 0x46).set(FLAG_Z | FLAG_H).clear(FLAG_N);
        run("BIT 0,(HL) set", 0, 0, 0, 0x01, 0xCB, 0x46).clear(FLAG_Z);
        run("RES 0,(HL)", 0, 0, 0, 0xFF, 0xCB, 0x86).memory(0xFE);
        run("SET 0,(HL)", 0, 0, 0, 0x00, 0xCB, 0xC6).memory(0x01);
        run("SET 7,(HL)", 0, 0, 0, 0x00, 0xCB, 0xFE).memory(0x80);
    }

    @Test
    void cbOnRegistersCasesOfSwapSpecAndParameterizedOpsSpec() {
        run("SWAP A", 0xF1, 0, 0, 0, 0xCB, 0x37).a(0x1F).clear(FLAG_Z | FLAG_N | FLAG_H | FLAG_C);
        run("SWAP A zero", 0x00, 0xF0, 0, 0, 0xCB, 0x37).a(0x00).set(FLAG_Z).clear(FLAG_N | FLAG_H | FLAG_C);
        run("SWAP A clears flags", 0x12, 0xF0, 0, 0, 0xCB, 0x37).a(0x21).clear(FLAG_Z | FLAG_N | FLAG_H | FLAG_C);
        run("SWAP A symmetric", 0xAA, 0, 0, 0, 0xCB, 0x37).a(0xAA).clear(FLAG_Z);
        run("SWAP A leaves B", 0x12, 0, 0xFF, 0, 0xCB, 0x37).a(0x21).b(0xFF);
        run("RLC B", 0, 0, 0x85, 0, 0xCB, 0x00).b(0x0B).set(FLAG_C);
        run("RRC B", 0, 0, 0x01, 0, 0xCB, 0x08).b(0x80).set(FLAG_C);
        run("RR B", 0, FLAG_C, 0x01, 0, 0xCB, 0x18).b(0x80).set(FLAG_C);
        run("SRA B", 0, 0, 0x82, 0, 0xCB, 0x28).b(0xC1).clear(FLAG_C);
        run("SRL B", 0, 0, 0x81, 0, 0xCB, 0x38).b(0x40).set(FLAG_C);
        run("SET 0,B", 0, 0, 0x00, 0, 0xCB, 0xC0).b(0x01);
        run("SLA B", 0, 0, 0x81, 0, 0xCB, 0x20).b(0x02).set(FLAG_C);
        run("LD (HL),B", 0, 0, 0x42, 0, 0x70).memory(0x42);
    }

    @Test
    void carryFlagCasesOfScfCcfSpec() {
        run("SCF", 0, FLAG_N | FLAG_H, 0, 0, 0x37).set(FLAG_C).clear(FLAG_N | FLAG_H);
        run("SCF keeps Z", 0, FLAG_Z, 0, 0, 0x37).set(FLAG_Z | FLAG_C);
        run("CCF 0 to 1", 0, 0, 0, 0, 0x3F).set(FLAG_C);
        run("CCF 1 to 0", 0, FLAG_C, 0, 0, 0x3F).clear(FLAG_C);
        run("CCF keeps Z", 0, FLAG_Z, 0, 0, 0x3F).set(FLAG_Z);
    }

    @Test
    void stackPointerAdditionCasesOfAddSpnAndLdHlSpnSpec() {
        assertThat(stackAddition(0xE8, 0xFFF0, 0x05)).extracting(Sm83State::sp, Sm83State::f)
                .containsExactly(0xFFF5, 0);
        assertThat(stackAddition(0xE8, 0xFFF0, 0xFB).sp()).isEqualTo(0xFFEB);
        assertThat(stackAddition(0xE8, 0x00FF, 0x01)).extracting(Sm83State::sp, Sm83State::f)
                .containsExactly(0x0100, FLAG_H | FLAG_C);
        assertThat(stackAddition(0xE8, 0x0000, 0x00).f() & FLAG_Z).isZero();
        assertThat(stackAddition(0xF8, 0xFFF0, 0x05)).extracting(Sm83State::h, Sm83State::l, Sm83State::sp)
                .containsExactly(0xFF, 0xF5, 0xFFF0);
        assertThat(stackAddition(0xF8, 0xFFF0, 0xFB)).extracting(Sm83State::h, Sm83State::l)
                .containsExactly(0xFF, 0xEB);
        assertThat(stackAddition(0xF8, 0x00FF, 0x01)).extracting(Sm83State::h, Sm83State::l, Sm83State::f)
                .containsExactly(0x01, 0x00, FLAG_H | FLAG_C);
    }

    private static Sm83State stackAddition(int opcode, int stackPointer, int offset) {
        Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START).sp(stackPointer).f(FLAG_Z))
                .load(START, opcode, offset);
        bench.instruction();
        return bench.state();
    }
}
