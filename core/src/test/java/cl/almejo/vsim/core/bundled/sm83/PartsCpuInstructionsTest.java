package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.EdgeValues.EDGES;
import static cl.almejo.vsim.core.bundled.sm83.EdgeValues.edge;
import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.computer.sm83.Sm83State;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * Every legal opcode, base and after CB, run in the circuit and compared with the Java core at every cycle. A program
 * is a row of blocks: one block loads the registers with POP, sets SP and runs one instruction. The conditional ones
 * run with all the flags at 0 and at 1, and the test fails if an opcode, or one outcome of a condition, did not run.
 * The normal run is a short set; with the environment variable {@code VSIM_SM83_FULL} set, every opcode runs with twice
 * as many register values and the arithmetic cases with every edge value (with Gradle's {@code --rerun}: the variable
 * alone does not make it run the tests again).
 */
class PartsCpuInstructionsTest {

    private static final int OPCODES = 256;
    private static final int PREFIX = 0xCB;
    private static final boolean FULL = System.getenv("VSIM_SM83_FULL") != null;
    /** Each opcode runs this many times with other registers, half with the flags at 0 and half with them at F0. */
    private static final int ROUNDS = FULL ? 4 : 2;
    /** The values the operands of ADC, SBC and the offsets added to SP go through. */
    private static final int[] OPERANDS = FULL ? EDGES : new int[] {0x00, 0x0F, 0x80, 0xFF};
    private static final List<Integer> ILLEGAL = List.of(
            0xD3, 0xDB, 0xDD, 0xE3, 0xE4, 0xEB, 0xEC, 0xED, 0xF4, 0xFC, 0xFD);
    /** The base opcodes that read or write at the address in a pair: their high byte is kept in free memory. */
    private static final Set<Integer> THROUGH_BC = Set.of(0x02, 0x0A);
    private static final Set<Integer> THROUGH_DE = Set.of(0x12, 0x1A);
    private static final Set<Integer> THROUGH_HL = Set.of(0x22, 0x2A, 0x32, 0x3A, 0x34, 0x35, 0x36, 0x46, 0x4E,
            0x56, 0x5E, 0x66, 0x6E, 0x7E, 0x70, 0x71, 0x72, 0x73, 0x74, 0x75, 0x77, 0x86, 0x8E, 0x96, 0x9E, 0xA6,
            0xAE, 0xB6, 0xBE);
    private static final Set<Integer> ONE_OPERAND = Set.of(0x06, 0x0E, 0x16, 0x1E, 0x26, 0x2E, 0x36, 0x3E, 0xC6,
            0xCE, 0xD6, 0xDE, 0xE6, 0xEE, 0xF6, 0xFE, 0xE0, 0xF0, 0xE8, 0xF8);
    private static final Set<Integer> ADDRESS_OPERAND = Set.of(0x08, 0xEA, 0xFA);
    private static final Set<Integer> WORD_OPERAND = Set.of(0x01, 0x11, 0x21, 0x31);
    /** Cycles of each conditional instruction when it does not jump and when it does. */
    private static final Map<Integer, Set<Integer>> CONDITIONAL = conditionals();
    private static final Set<Integer> RELATIVE = Set.of(0x18, 0x20, 0x28, 0x30, 0x38);
    private static final Set<Integer> ABSOLUTE = Set.of(0xC2, 0xC3, 0xCA, 0xD2, 0xDA, 0xC4, 0xCC, 0xCD, 0xD4, 0xDC);
    private static final Set<Integer> RETURNS = Set.of(0xC0, 0xC8, 0xD0, 0xD8, 0xC9, 0xD9);
    private static final int JUMP_HL = 0xE9;
    private static final int HALT = 0x76;
    private static final int STOP = 0x10;
    /** A stack slot of each block, with room under it for a push. */
    private static final int STACKS = 0xA004;
    private static final int STACK_SPACING = 8;
    /** The values each block pops into AF, BC, DE and HL. */
    private static final int REGISTER_DATA = 0x8000;
    private static final int REGISTER_BYTES = 8;
    private static final int MOST_CYCLES_PER_BLOCK = 40;

    /** What the registers of a block start with. */
    private record Start(int af, int bc, int de, int hl, int sp) {
    }

    /** One program being written, and where each block's instruction under test begins. */
    private static final class Blocks {

        private final ProgramImage image = ProgramImage.withClearedMemory();
        private final Map<Integer, Integer> tested = new HashMap<>();
        private final Random random;
        private int count;

        Blocks(Random random) {
            this.random = random;
        }

        /** The block loads {@code start}, then runs the instruction made of {@code code} and goes on to the next. */
        void add(boolean prefixed, int opcode, Start start) {
            int data = REGISTER_DATA + REGISTER_BYTES * count;
            int stack = STACKS + STACK_SPACING * count;
            count++;
            boolean usesStack = !prefixed && (RETURNS.contains(opcode) || (opcode & 0xCB) == 0xC1
                    || (opcode & 0xC7) == 0xC4 || (opcode & 0xC7) == 0xC7 || opcode == 0xCD);
            image.emit(0x31).word(data).emit(0xF1, 0xC1, 0xD1, 0xE1);
            image.emit(0x31).word(usesStack ? stack : start.sp());
            int target = instruction(prefixed, opcode, stack);
            word(data, start.af());
            word(data + 2, start.bc());
            word(data + 4, start.de());
            word(data + 6, !prefixed && opcode == JUMP_HL ? target : start.hl());
        }

        private void word(int address, int value) {
            ProgramImage.write(image.memory(), address, value & 0xFF, value >> 8);
        }

        /**
         * The instruction, and for a jump two bytes of INC A before where it lands, so that jumping and not jumping
         * can be told apart. Returns where it lands.
         */
        private int instruction(boolean prefixed, int opcode, int stack) {
            if (!prefixed && (opcode == HALT || opcode == STOP)) {
                image.emit(0xF3, 0x3E, 0x11, 0xE0, 0xFF);
            }
            tested.put(image.address(), prefixed ? OPCODES + opcode : opcode);
            if (prefixed) {
                image.emit(PREFIX, opcode);
            } else if (RELATIVE.contains(opcode)) {
                image.emit(opcode, 2, 0x3C, 0x3C);
            } else if (ABSOLUTE.contains(opcode)) {
                image.emit(opcode).word(image.address() + 4).emit(0x3C, 0x3C);
            } else if (RETURNS.contains(opcode) || opcode == JUMP_HL) {
                image.emit(opcode, 0x3C, 0x3C);
                word(stack, image.address());
            } else {
                plain(opcode);
                word(stack, random.nextInt(0x10000));
            }
            return image.address();
        }

        private void plain(int opcode) {
            image.emit(opcode);
            if (ONE_OPERAND.contains(opcode)) {
                image.emit(edge(random));
            } else if (ADDRESS_OPERAND.contains(opcode)) {
                image.word(0xC000 + random.nextInt(0x1000));
            } else if (WORD_OPERAND.contains(opcode)) {
                image.word(edge(random) << 8 | edge(random));
            }
        }
    }

    private static Map<Integer, Set<Integer>> conditionals() {
        Map<Integer, Set<Integer>> cycles = new HashMap<>();
        for (int condition = 0; condition < 4; condition++) {
            cycles.put(0x20 | condition << 3, Set.of(2, 3));
            cycles.put(0xC0 | condition << 3, Set.of(2, 5));
            cycles.put(0xC2 | condition << 3, Set.of(3, 4));
            cycles.put(0xC4 | condition << 3, Set.of(3, 6));
        }
        return cycles;
    }

    private static List<Integer> legalInstructions() {
        List<Integer> legal = new ArrayList<>();
        for (int opcode = 0; opcode < OPCODES; opcode++) {
            if (!ILLEGAL.contains(opcode) && opcode != PREFIX) {
                legal.add(opcode);
            }
        }
        for (int opcode = 0; opcode < OPCODES; opcode++) {
            legal.add(OPCODES + opcode);
        }
        return legal;
    }

    private static Start randomStart(Random random, int instruction, int flags) {
        boolean prefixed = instruction >= OPCODES;
        boolean throughHl = prefixed ? (instruction & 7) == 6 : THROUGH_HL.contains(instruction);
        int bc = edge(random) << 8 | edge(random);
        int de = edge(random) << 8 | edge(random);
        int hl = edge(random) << 8 | edge(random);
        if (THROUGH_BC.contains(instruction)) {
            bc = 0xD800 | bc & 0x7FF;
        }
        if (THROUGH_DE.contains(instruction)) {
            de = 0xD000 | de & 0x7FF;
        }
        if (throughHl) {
            hl = 0xC000 | hl & 0xFFF;
        }
        return new Start(edge(random) << 8 | flags, bc, de, hl, edge(random) << 8 | edge(random));
    }

    /** Every opcode once, in a shuffled order, with the flags all at 0 or all at 1. */
    private static Blocks everyOpcode(Random random, int flags) {
        Blocks blocks = new Blocks(random);
        List<Integer> instructions = legalInstructions();
        Collections.shuffle(instructions, random);
        for (int instruction : instructions) {
            blocks.add(instruction >= OPCODES, instruction % OPCODES, randomStart(random, instruction, flags));
        }
        return blocks;
    }

    /** DAA after every way of leaving the flags, ADC and SBC with every carry, and the signed additions to SP. */
    private static List<Blocks> arithmeticCases(Random random) {
        Blocks decimal = new Blocks(random);
        for (int accumulator : new int[] {0x00, 0x01, 0x09, 0x0A, 0x0F, 0x10, 0x19, 0x66, 0x90, 0x99, 0x9A, 0x9F,
                0xA0, 0xF9, 0xFA, 0xFF}) {
            for (int flags = 0; flags < 16; flags++) {
                decimal.add(false, 0x27, new Start(accumulator << 8 | flags << 4, 0, 0, 0, 0));
            }
        }
        Blocks carried = new Blocks(random);
        for (int opcode : new int[] {0x88, 0x98}) {
            for (int accumulator : OPERANDS) {
                for (int operand : OPERANDS) {
                    for (int flags : new int[] {0x00, 0x10}) {
                        carried.add(false, opcode, new Start(accumulator << 8 | flags, operand << 8, 0, 0, 0));
                    }
                }
            }
        }
        return List.of(decimal, carried, stackPointerCases(random));
    }

    private static Blocks stackPointerCases(Random random) {
        Blocks blocks = new Blocks(random);
        int[] stackPointers = FULL ? new int[] {0x0000, 0x0008, 0x00FF, 0x0F0F, 0x0FFF, 0x7FFF, 0x8000, 0xE0F8,
                0xFFF8, 0xFFFF} : new int[] {0x0000, 0x00FF, 0x7FFF, 0xFFF8};
        for (int opcode : new int[] {0xE8, 0xF8}) {
            for (int stackPointer : stackPointers) {
                for (int offset : OPERANDS) {
                    blocks.add(false, opcode, new Start(random.nextInt(16) << 4, 0, 0, 0, stackPointer));
                    blocks.image.memory()[blocks.image.address() - 1] = offset;
                }
            }
        }
        return blocks;
    }

    /**
     * Runs the program to its end, waking HALT with V-blank and STOP with the buttons, and notes how many cycles each
     * instruction under test took.
     */
    private static void run(CoreComparison comparison, Blocks blocks, Map<Integer, Set<Integer>> ran) {
        int end = blocks.image.end();
        comparison.load(blocks.image.memory());
        long limit = ProgramImage.CLEARING_CYCLES + (long) MOST_CYCLES_PER_BLOCK * blocks.count;
        Sm83State state = comparison.state();
        for (long cycle = 0; state.instruction().address() != end; cycle++) {
            assertThat(cycle).as("cycles without reaching the end, at %s", state.instruction()).isLessThan(limit);
            int requests = switch (state.mode()) {
                case HALTED -> 0x01;
                case STOPPED -> 0x10;
                default -> 0;
            };
            comparison.cycle(requests, false, false);
            state = comparison.state();
            assertThat(comparison.stoppedByProblem()).as("stopped at %s", state.instruction()).isFalse();
            note(blocks, state, ran);
        }
        assertThat(comparison.sameMemories()).as("memory").isTrue();
    }

    private static void note(Blocks blocks, Sm83State state, Map<Integer, Set<Integer>> ran) {
        Sm83State.Instruction instruction = state.instruction();
        Integer expected = blocks.tested.get(instruction.address());
        if (expected == null || state.servedInterrupt() != 0 || instruction.cycle() != instruction.cycles()) {
            return;
        }
        int actual = instruction.prefixed() ? OPCODES + instruction.opcode() : instruction.opcode();
        assertThat(actual).isEqualTo(expected);
        ran.computeIfAbsent(actual, ignored -> new TreeSet<>()).add(instruction.cycles());
    }

    @Test
    void everyLegalOpcodeRunsLikeTheJavaCoreWithBothOutcomesOfEveryCondition() {
        Random random = new Random(20261224);
        CoreComparison comparison = new CoreComparison(ProgramImage.of());
        Map<Integer, Set<Integer>> ran = new TreeMap<>();
        for (int round = 0; round < ROUNDS; round++) {
            run(comparison, everyOpcode(random, round % 2 == 0 ? 0x00 : 0xF0), ran);
        }
        arithmeticCases(random).forEach(blocks -> run(comparison, blocks, ran));
        assertThat(ran.keySet()).containsExactlyInAnyOrderElementsOf(legalInstructions());
        CONDITIONAL.forEach((opcode, cycles) -> assertThat(ran.get(opcode))
                .as("outcomes of %s", Integer.toHexString(opcode)).containsExactlyInAnyOrderElementsOf(cycles));
    }
}
