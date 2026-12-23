package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.Address;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.Base;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.Bus;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.ByteStore;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.CarryFlag;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.Effect;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.HalfCarryFlag;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.LatchStore;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.Next;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.OperandA;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.OperandB;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.Operation;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSelect;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSource;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairStore;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.ProgramCounter;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.StackPointer;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.Step;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.SubtractFlag;
import static cl.almejo.vsim.core.bundled.sm83.MicroSignals.ZeroFlag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The microcode of the SM83 made of parts: for every family of instructions, one {@link MicroRow} per machine cycle.
 * This table is the source of the two control ROMs ({@link MicrocodeRoms}); nobody writes them by hand.
 *
 * <p>The first row of an instruction runs in the cycle that reads its opcode. That cycle always puts PC on the address
 * pins, reads and adds one to PC, whatever its row says, so its row only tells what else happens.
 */
final class Microcode {

    private static final int OPCODE_BITS = 8;
    private static final int PAGE_SIZE = 1 << OPCODE_BITS;
    /** The page of a family that no opcode reaches. */
    private static final int NO_PAGE = -1;

    private static final MicroRow OPERAND_LOW = readOperand().with(LatchStore.LOW);
    private static final MicroRow OPERAND_HIGH = readOperand().with(LatchStore.HIGH);
    private static final MicroRow IDLE = MicroRow.of();
    private static final MicroRow PUSH = MicroRow.of(Base.STACK_POINTER, Step.MINUS_ONE, Address.SUM, Bus.WRITE,
            StackPointer.SUM);
    private static final MicroRow POP = MicroRow.of(Base.STACK_POINTER, Step.PLUS_ONE, Address.BASE, Bus.READ,
            StackPointer.SUM);
    private static final MicroRow PUSH_PROGRAM_COUNTER_HIGH = PUSH.with(OperandB.PROGRAM_COUNTER_HIGH);
    private static final MicroRow PUSH_PROGRAM_COUNTER_LOW = PUSH.with(OperandB.PROGRAM_COUNTER_LOW);
    private static final MicroRow JUMP = MicroRow.of(ProgramCounter.LATCHES, Next.END);
    private static final MicroRow JUMP_RELATIVE = MicroRow.of(Step.OFFSET, ProgramCounter.SUM, Next.END);
    private static final MicroRow READ_HL = access(PairSelect.HL, Bus.READ);
    private static final MicroRow WRITE_HL = access(PairSelect.HL, Bus.WRITE);

    private static final List<Family> FAMILIES = new ArrayList<>();
    private static final List<MicroRow> ROWS = new ArrayList<>();

    /** The first row of serving an interrupt. */
    static final int INTERRUPT;
    /** The row of a cycle in HALT or STOP. */
    static final int WAIT;
    /** The row of an opcode that does not exist. */
    static final int ILLEGAL;

    static {
        addControl();
        addSixteenBits();
        addBlockZeroBytes();
        addLoadsAndAlu();
        addHighPageAndDirect();
        addStackAndJumps();
        addPrefixed();
        INTERRUPT = add("Interrupción", NO_PAGE, "", MicroRow.of(Effect.ACKNOWLEDGE), IDLE,
                PUSH_PROGRAM_COUNTER_HIGH, PUSH_PROGRAM_COUNTER_LOW, MicroRow.of(ProgramCounter.INTERRUPT, Next.END));
        WAIT = add("Espera (HALT, STOP)", NO_PAGE, "", MicroRow.of(Next.END));
        ILLEGAL = add("Instrucción ilegal", NO_PAGE, "", MicroRow.of(Effect.ILLEGAL, Next.STAY));
    }

    /**
     * Instructions that run alike.
     *
     * @param name     what the readable table calls it, as an assembler writes it
     * @param page     0 for the base opcodes, 1 for the ones after CB, −1 when no opcode reaches it
     * @param pattern  its opcode's eight bits, highest first: 0, 1, or a letter for «any»
     * @param firstRow its first row in the microcode
     * @param rows     one per cycle
     */
    record Family(String name, int page, String pattern, int firstRow, List<MicroRow> rows) {

        Family {
            rows = List.copyOf(rows);
        }

        boolean hasOpcode() {
            return page != NO_PAGE;
        }

        private boolean covers(int askedPage, int opcode) {
            if (page != askedPage) {
                return false;
            }
            for (int index = 0; index < OPCODE_BITS; index++) {
                char wanted = pattern.charAt(index);
                char actual = (opcode >> OPCODE_BITS - 1 - index & 1) == 1 ? '1' : '0';
                if (Character.isDigit(wanted) && wanted != actual) {
                    return false;
                }
            }
            return true;
        }
    }

    private Microcode() {
    }

    /** The families in the order of their rows. When two cover an opcode, the first one wins: HALT is not a LD. */
    static List<Family> families() {
        return Collections.unmodifiableList(FAMILIES);
    }

    /** Every row, each at its address in the microcode ROM. */
    static List<MicroRow> rows() {
        return Collections.unmodifiableList(ROWS);
    }

    /** The first row of {@code opcode} ({@code prefixed}: after CB), or {@link #ILLEGAL} when nobody has it. */
    static int rowOf(boolean prefixed, int opcode) {
        if (opcode < 0 || opcode >= PAGE_SIZE) {
            throw new IllegalArgumentException("Not an opcode: " + opcode);
        }
        for (Family family : FAMILIES) {
            if (family.covers(prefixed ? 1 : 0, opcode)) {
                return family.firstRow();
            }
        }
        return ILLEGAL;
    }

    private static int add(String name, int page, String pattern, MicroRow... rows) {
        int firstRow = ROWS.size();
        FAMILIES.add(new Family(name, page, pattern, firstRow, List.of(rows)));
        ROWS.addAll(List.of(rows));
        return firstRow;
    }

    private static void base(String name, String pattern, MicroRow... rows) {
        add(name, 0, pattern, rows);
    }

    private static void prefixed(String name, String pattern, MicroRow... rows) {
        add(name, 1, pattern, rows);
    }

    /** An instruction of one cycle: all of it happens while its opcode is read. */
    private static MicroRow whole(MicroSignals.Signal... said) {
        return MicroRow.of(said).with(Next.END);
    }

    private static MicroRow readOperand() {
        return MicroRow.of(Step.PLUS_ONE, Address.BASE, Bus.READ, ProgramCounter.SUM);
    }

    private static MicroRow access(PairSelect pair, Bus bus) {
        return MicroRow.of(Base.PAIR, pair, Address.BASE, bus);
    }

    private static MicroRow end(MicroRow row, MicroSignals.Signal... said) {
        return row.with(said).with(Next.END);
    }

    private static MicroRow endUnlessCondition(MicroRow row) {
        return row.with(Next.END_UNLESS_CONDITION);
    }

    /**
     * {@code row} with its flags changed as the published tables write them: Z N H C, each {@code -} (kept), 0, 1,
     * {@code *} (from the result) or, for C, {@code ~} (inverted).
     */
    private static MicroRow flags(MicroRow row, String changes) {
        return row.with(change(changes.charAt(0), ZeroFlag.KEEP, ZeroFlag.CLEAR, null, ZeroFlag.RESULT),
                change(changes.charAt(1), SubtractFlag.KEEP, SubtractFlag.CLEAR, SubtractFlag.SET,
                        SubtractFlag.RESULT),
                change(changes.charAt(2), HalfCarryFlag.KEEP, HalfCarryFlag.CLEAR, HalfCarryFlag.SET,
                        HalfCarryFlag.RESULT),
                changes.charAt(3) == '~' ? CarryFlag.FLIP
                        : change(changes.charAt(3), CarryFlag.KEEP, null, CarryFlag.SET, CarryFlag.RESULT));
    }

    private static MicroSignals.Signal change(char symbol, MicroSignals.Signal keep, MicroSignals.Signal clear,
                                              MicroSignals.Signal set, MicroSignals.Signal result) {
        return switch (symbol) {
            case '-' -> keep;
            case '0' -> clear;
            case '1' -> set;
            case '*' -> result;
            default -> throw new IllegalArgumentException("Not a flag change: " + symbol);
        };
    }

    private static void addControl() {
        base("NOP", "00000000", whole());
        base("STOP", "00010000", whole(Effect.STOP));
        base("HALT", "01110110", whole(Effect.HALT));
        base("DI", "11110011", whole(Effect.DISABLE_INTERRUPTS));
        base("EI", "11111011", whole(Effect.ENABLE_INTERRUPTS_LATER));
        base("Prefijo CB", "11001011", MicroRow.of(Next.PREFIXED_FETCH));
    }

    private static void addSixteenBits() {
        MicroRow writeStackPointer = MicroRow.of(Base.LATCHES, PairSelect.SP, Bus.WRITE);
        base("LD (nn),SP", "00001000", IDLE, OPERAND_LOW, OPERAND_HIGH,
                writeStackPointer.with(Address.BASE, OperandB.PAIR_LOW),
                end(writeStackPointer, Step.PLUS_ONE, Address.SUM, OperandB.PAIR_HIGH));
        base("LD rr,nn", "00rr0001", IDLE, OPERAND_LOW,
                end(readOperand(), PairStore.SELECTED, PairSource.RESULT_AND_LATCH));
        base("ADD HL,rr", "00rr1001", MicroRow.of(OperandA.L, OperandB.PAIR_LOW, LatchStore.LOW),
                flags(whole(OperandA.H, OperandB.PAIR_HIGH, Operation.ADD_KEPT_CARRY, PairStore.HL,
                        PairSource.RESULT_AND_LATCH), "-0**"));
        MicroRow move = MicroRow.of(Base.PAIR, PairStore.SELECTED);
        base("INC rr", "00rr0011", IDLE, end(move, Step.PLUS_ONE));
        base("DEC rr", "00rr1011", IDLE, end(move, Step.MINUS_ONE));
        MicroRow store = WRITE_HL.with(OperandB.ACCUMULATOR, PairStore.HL);
        MicroRow load = READ_HL.with(ByteStore.ACCUMULATOR, PairStore.HL);
        base("LD (HL+),A", "00100010", IDLE, end(store, Step.PLUS_ONE));
        base("LD (HL−),A", "00110010", IDLE, end(store, Step.MINUS_ONE));
        base("LD A,(HL+)", "00101010", IDLE, end(load, Step.PLUS_ONE));
        base("LD A,(HL−)", "00111010", IDLE, end(load, Step.MINUS_ONE));
        base("LD (rr),A", "000r0010", IDLE, end(access(PairSelect.OPCODE, Bus.WRITE), OperandB.ACCUMULATOR));
        base("LD A,(rr)", "000r1010", IDLE, end(access(PairSelect.OPCODE, Bus.READ), ByteStore.ACCUMULATOR));
        MicroRow stackPointerPlusOffset = flags(whole(Base.STACK_POINTER, Step.OFFSET, OperandA.STACK_POINTER_LOW,
                OperandB.LATCH), "00**");
        base("ADD SP,e", "11101000", IDLE, OPERAND_LOW, IDLE, stackPointerPlusOffset.with(StackPointer.SUM));
        base("LD HL,SP+e", "11111000", IDLE, OPERAND_LOW, stackPointerPlusOffset.with(PairStore.HL));
        base("LD SP,HL", "11111001", IDLE, whole(Base.PAIR, PairSelect.HL, StackPointer.SUM));
    }

    private static void addBlockZeroBytes() {
        base("INC (HL)", "00110100", IDLE, READ_HL.with(LatchStore.LOW),
                flags(end(WRITE_HL, OperandB.LATCH, Operation.ADD_ONE), "*0*-"));
        base("DEC (HL)", "00110101", IDLE, READ_HL.with(LatchStore.LOW),
                flags(end(WRITE_HL, OperandA.ONES, OperandB.LATCH), "*1*-"));
        MicroRow change = whole(OperandB.REGISTER_MIDDLE, ByteStore.REGISTER_MIDDLE);
        base("INC r", "00ddd100", flags(change.with(Operation.ADD_ONE), "*0*-"));
        base("DEC r", "00ddd101", flags(change.with(OperandA.ONES), "*1*-"));
        base("LD (HL),n", "00110110", IDLE, OPERAND_LOW, end(WRITE_HL, OperandB.LATCH));
        base("LD r,n", "00ddd110", IDLE, end(readOperand(), ByteStore.REGISTER_MIDDLE));
        base("RLCA RRCA RLA RRA", "000oo111",
                flags(whole(OperandB.ACCUMULATOR, Operation.ROTATE, ByteStore.ACCUMULATOR), "000*"));
        base("DAA", "00100111", flags(whole(OperandA.ACCUMULATOR, OperandB.DECIMAL_CORRECTION, Operation.DECIMAL,
                ByteStore.ACCUMULATOR), "*-0*"));
        base("CPL", "00101111",
                flags(whole(OperandA.ONES, OperandB.ACCUMULATOR, Operation.XOR, ByteStore.ACCUMULATOR), "-11-"));
        base("SCF", "00110111", flags(whole(), "-001"));
        base("CCF", "00111111", flags(whole(), "-00~"));
    }

    private static void addLoadsAndAlu() {
        base("LD r′,(HL)", "01ddd110", IDLE, end(READ_HL, ByteStore.REGISTER_MIDDLE));
        base("LD (HL),r", "01110sss", IDLE, end(WRITE_HL, OperandB.REGISTER_LOW));
        base("LD r′,r", "01dddsss", whole(OperandB.REGISTER_LOW, ByteStore.REGISTER_MIDDLE));
        MicroRow operate = flags(whole(OperandA.ACCUMULATOR, Operation.OPCODE,
                ByteStore.ACCUMULATOR_UNLESS_COMPARE), "****");
        base("ALU A,(HL)", "10ooo110", IDLE,
                operate.with(Base.PAIR, PairSelect.HL, Address.BASE, Bus.READ));
        base("ALU A,r", "10ooosss", operate.with(OperandB.REGISTER_LOW));
        base("ALU A,n", "11ooo110", IDLE,
                operate.with(Step.PLUS_ONE, Address.BASE, Bus.READ, ProgramCounter.SUM));
    }

    private static void addHighPageAndDirect() {
        MicroRow store = whole(Address.BASE, Bus.WRITE, OperandB.ACCUMULATOR);
        MicroRow load = whole(Address.BASE, Bus.READ, ByteStore.ACCUMULATOR);
        base("LDH (n),A", "11100000", IDLE, OPERAND_LOW, store.with(Base.HIGH_PAGE_LATCH));
        base("LDH A,(n)", "11110000", IDLE, OPERAND_LOW, load.with(Base.HIGH_PAGE_LATCH));
        base("LDH (C),A", "11100010", IDLE, store.with(Base.HIGH_PAGE_C));
        base("LDH A,(C)", "11110010", IDLE, load.with(Base.HIGH_PAGE_C));
        base("LD (nn),A", "11101010", IDLE, OPERAND_LOW, OPERAND_HIGH, store.with(Base.LATCHES));
        base("LD A,(nn)", "11111010", IDLE, OPERAND_LOW, OPERAND_HIGH, load.with(Base.LATCHES));
    }

    private static void addStackAndJumps() {
        MicroRow popLow = POP.with(LatchStore.LOW);
        MicroRow popHigh = POP.with(LatchStore.HIGH);
        base("JR e", "00011000", IDLE, OPERAND_LOW, JUMP_RELATIVE);
        base("JR cc,e", "001cc000", IDLE, endUnlessCondition(OPERAND_LOW), JUMP_RELATIVE);
        base("RET cc", "110cc000", IDLE, endUnlessCondition(IDLE), popLow, popHigh, JUMP);
        base("RET", "11001001", IDLE, popLow, popHigh, JUMP);
        base("RETI", "11011001", IDLE, popLow, popHigh, JUMP.with(Effect.ENABLE_INTERRUPTS));
        base("POP rr", "11rr0001", IDLE, popLow,
                end(POP, PairSelect.STACK, PairStore.SELECTED, PairSource.RESULT_AND_LATCH));
        MicroRow pushPair = PUSH.with(PairSelect.STACK);
        base("PUSH rr", "11rr0101", IDLE, IDLE, pushPair.with(OperandB.PAIR_HIGH),
                end(pushPair, OperandB.PAIR_LOW));
        base("JP nn", "11000011", IDLE, OPERAND_LOW, OPERAND_HIGH, JUMP);
        base("JP cc,nn", "110cc010", IDLE, OPERAND_LOW, endUnlessCondition(OPERAND_HIGH), JUMP);
        base("JP HL", "11101001", whole(ProgramCounter.HL));
        MicroRow pushAndJump = end(PUSH_PROGRAM_COUNTER_LOW, ProgramCounter.LATCHES);
        base("CALL nn", "11001101", IDLE, OPERAND_LOW, OPERAND_HIGH, IDLE, PUSH_PROGRAM_COUNTER_HIGH, pushAndJump);
        base("CALL cc,nn", "110cc100", IDLE, OPERAND_LOW, endUnlessCondition(OPERAND_HIGH), IDLE,
                PUSH_PROGRAM_COUNTER_HIGH, pushAndJump);
        base("RST", "11vvv111", IDLE, IDLE, PUSH_PROGRAM_COUNTER_HIGH,
                end(PUSH_PROGRAM_COUNTER_LOW, ProgramCounter.RESTART));
    }

    private static void addPrefixed() {
        MicroRow readLatch = READ_HL.with(LatchStore.LOW);
        MicroRow changeMemory = end(WRITE_HL, OperandB.LATCH);
        MicroRow changeRegister = whole(OperandB.REGISTER_LOW, ByteStore.REGISTER_LOW);
        prefixed("Giros y SWAP (HL)", "00ooo110", IDLE, readLatch,
                flags(changeMemory.with(Operation.ROTATE), "*00*"));
        prefixed("Giros y SWAP r", "00ooosss", flags(changeRegister.with(Operation.ROTATE), "*00*"));
        prefixed("BIT b,(HL)", "01bbb110", IDLE, flags(end(READ_HL, Operation.BITS), "*01-"));
        prefixed("BIT b,r", "01bbbsss", flags(whole(OperandB.REGISTER_LOW, Operation.BITS), "*01-"));
        prefixed("RES / SET b,(HL)", "1obbb110", IDLE, readLatch, changeMemory.with(Operation.BITS));
        prefixed("RES / SET b,r", "1obbbsss", changeRegister.with(Operation.BITS));
    }
}
