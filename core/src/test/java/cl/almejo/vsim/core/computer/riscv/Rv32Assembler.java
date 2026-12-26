package cl.almejo.vsim.core.computer.riscv;

/**
 * The encodings of the manual for the tests, written on their own so they do not borrow the core's decoder: each
 * method gives the bits of one instruction. Offsets of jumps and branches are relative to the instruction.
 */
public final class Rv32Assembler {

    public static final int ZERO = 0;
    public static final int RA = 1;
    public static final int SP = 2;
    public static final int T0 = 5;
    public static final int S0 = 8;
    public static final int A0 = 10;
    public static final int A1 = 11;
    public static final int A2 = 12;
    public static final int A3 = 13;
    public static final int A4 = 14;
    public static final int A5 = 15;

    public static final int NOP = 0x00000013;
    public static final int ECALL = 0x00000073;
    public static final int EBREAK = 0x00100073;
    public static final int MRET = 0x30200073;
    public static final int WFI = 0x10500073;
    public static final int FENCE_I = 0x0000100F;
    public static final int C_NOP = 0x0001;
    public static final int C_EBREAK = 0x9002;

    private Rv32Assembler() {
    }

    public static int registers(int function7, int source2, int source1, int function3, int target, int opcode) {
        return function7 << 25 | source2 << 20 | source1 << 15 | function3 << 12 | target << 7 | opcode;
    }

    /** An instruction of the opcode OP: {@code function7} 0, 0x20 (SUB, SRA) or 1 (the M extension). */
    public static int operation(int function7, int function3, int target, int source1, int source2) {
        return registers(function7, source2, source1, function3, target, 0x33);
    }

    public static int add(int target, int source1, int source2) {
        return operation(0, 0, target, source1, source2);
    }

    public static int immediate(int immediate, int source, int function3, int target, int opcode) {
        return (immediate & 0xFFF) << 20 | source << 15 | function3 << 12 | target << 7 | opcode;
    }

    /** An instruction of the opcode OP-IMM. */
    public static int operationImmediate(int function3, int target, int source, int immediate) {
        return immediate(immediate, source, function3, target, 0x13);
    }

    public static int addi(int target, int source, int immediate) {
        return operationImmediate(0, target, source, immediate);
    }

    public static int lui(int target, int upper20) {
        return upper20 << 12 | target << 7 | 0x37;
    }

    public static int auipc(int target, int upper20) {
        return upper20 << 12 | target << 7 | 0x17;
    }

    public static int load(int function3, int target, int offset, int base) {
        return immediate(offset, base, function3, target, 0x03);
    }

    public static int lb(int target, int offset, int base) {
        return load(0, target, offset, base);
    }

    public static int lh(int target, int offset, int base) {
        return load(1, target, offset, base);
    }

    public static int lw(int target, int offset, int base) {
        return load(2, target, offset, base);
    }

    public static int lbu(int target, int offset, int base) {
        return load(4, target, offset, base);
    }

    public static int lhu(int target, int offset, int base) {
        return load(5, target, offset, base);
    }

    public static int store(int function3, int source, int offset, int base) {
        return registers(offset >> 5 & 0x7F, source, base, function3, offset & 0x1F, 0x23);
    }

    public static int sb(int source, int offset, int base) {
        return store(0, source, offset, base);
    }

    public static int sh(int source, int offset, int base) {
        return store(1, source, offset, base);
    }

    public static int sw(int source, int offset, int base) {
        return store(2, source, offset, base);
    }

    public static int branch(int function3, int source1, int source2, int offset) {
        return scatter(offset, 12, 10, 9, 8, 7, 6, 5) << 25 | source2 << 20 | source1 << 15 | function3 << 12
                | scatter(offset, 4, 3, 2, 1, 11) << 7 | 0x63;
    }

    public static int beq(int source1, int source2, int offset) {
        return branch(0, source1, source2, offset);
    }

    public static int bne(int source1, int source2, int offset) {
        return branch(1, source1, source2, offset);
    }

    public static int jal(int target, int offset) {
        return scatter(offset, 20, 10, 9, 8, 7, 6, 5, 4, 3, 2, 1, 11, 19, 18, 17, 16, 15, 14, 13, 12) << 12
                | target << 7 | 0x6F;
    }

    public static int jalr(int target, int offset, int base) {
        return immediate(offset, base, 0, target, 0x67);
    }

    /** An atomic instruction with the acquire and release bits as given (they change nothing with one hart). */
    public static int atomic(int function5, int order, int target, int source, int address) {
        return registers(function5 << 2 | order, source, address, 2, target, 0x2F);
    }

    public static int lr(int target, int address) {
        return atomic(2, 0, target, 0, address);
    }

    public static int sc(int target, int source, int address) {
        return atomic(3, 0, target, source, address);
    }

    public static int amoadd(int target, int source, int address) {
        return atomic(0, 0, target, source, address);
    }

    /** CSRRW (1), CSRRS (2), CSRRC (3) and, with a constant of 5 bits as the source, the same plus 4. */
    public static int csr(int function3, int target, int address, int source) {
        return immediate(address, source, function3, target, 0x73);
    }

    public static int csrWrite(int address, int source) {
        return csr(1, ZERO, address, source);
    }

    public static int csrRead(int target, int address) {
        return csr(2, target, address, ZERO);
    }

    public static int cAddi4spn(int target, int immediate) {
        return scatter(immediate, 5, 4, 9, 8, 7, 6, 2, 3) << 5 | small(target) << 2;
    }

    public static int cLw(int target, int offset, int base) {
        return 0b010 << 13 | smallMemory(target, offset, base);
    }

    public static int cSw(int source, int offset, int base) {
        return 0b110 << 13 | smallMemory(source, offset, base);
    }

    private static int smallMemory(int data, int offset, int base) {
        return scatter(offset, 5, 4, 3) << 10 | small(base) << 7 | scatter(offset, 2, 6) << 5 | small(data) << 2;
    }

    /** The forms with a register and an immediate (or shift) of 6 bits. */
    public static int cImmediate(int function3, int quadrant, int register, int immediate) {
        return function3 << 13 | scatter(immediate, 5) << 12 | register << 7 | (immediate & 0x1F) << 2 | quadrant;
    }

    public static int cAddi(int register, int immediate) {
        return cImmediate(0b000, 1, register, immediate);
    }

    public static int cLi(int register, int immediate) {
        return cImmediate(0b010, 1, register, immediate);
    }

    public static int cLui(int register, int upper) {
        return cImmediate(0b011, 1, register, upper);
    }

    public static int cSlli(int register, int amount) {
        return cImmediate(0b000, 2, register, amount);
    }

    /** C.SRLI (0), C.SRAI (1) and C.ANDI (2). */
    public static int cSmallImmediate(int function2, int register, int immediate) {
        return cImmediate(0b100, 1, function2 << 3 | small(register), immediate);
    }

    public static int cAddi16sp(int immediate) {
        return 0b011 << 13 | scatter(immediate, 9) << 12 | SP << 7 | scatter(immediate, 4, 6, 8, 7, 5) << 2 | 1;
    }

    /** C.SUB (0), C.XOR (1), C.OR (2) and C.AND (3). */
    public static int cSmallRegisters(int function2, int target, int source) {
        return 0b100011 << 10 | small(target) << 7 | function2 << 5 | small(source) << 2 | 1;
    }

    public static int cJ(int offset) {
        return 0b101 << 13 | farJump(offset);
    }

    public static int cJal(int offset) {
        return 0b001 << 13 | farJump(offset);
    }

    private static int farJump(int offset) {
        return scatter(offset, 11, 4, 9, 8, 10, 6, 7, 3, 2, 1, 5) << 2 | 1;
    }

    public static int cBeqz(int source, int offset) {
        return 0b110 << 13 | smallBranch(source, offset);
    }

    public static int cBnez(int source, int offset) {
        return 0b111 << 13 | smallBranch(source, offset);
    }

    private static int smallBranch(int source, int offset) {
        return scatter(offset, 8, 4, 3) << 10 | small(source) << 7 | scatter(offset, 7, 6, 2, 1, 5) << 2 | 1;
    }

    public static int cLwsp(int target, int offset) {
        return 0b010 << 13 | scatter(offset, 5) << 12 | target << 7 | scatter(offset, 4, 3, 2, 7, 6) << 2 | 2;
    }

    public static int cSwsp(int source, int offset) {
        return 0b110 << 13 | scatter(offset, 5, 4, 3, 2, 7, 6) << 7 | source << 2 | 2;
    }

    public static int cMv(int target, int source) {
        return 0b1000 << 12 | target << 7 | source << 2 | 2;
    }

    public static int cAdd(int target, int source) {
        return 0b1001 << 12 | target << 7 | source << 2 | 2;
    }

    public static int cJr(int source) {
        return cMv(source, 0);
    }

    public static int cJalr(int source) {
        return cAdd(source, 0);
    }

    /** Two halves in one word, {@code low} at the lower address. */
    public static int pair(int low, int high) {
        return high << 16 | low;
    }

    /** The number of one of the eight registers x8–x15 of the short forms. */
    private static int small(int register) {
        if (register < 8 || register > 15) {
            throw new IllegalArgumentException("x" + register + " has no short number");
        }
        return register - 8;
    }

    /** The bits of {@code value} named in {@code positions}, the first one the highest, as the manual's tables do. */
    private static int scatter(int value, int... positions) {
        int bits = 0;
        for (int position : positions) {
            bits = bits << 1 | value >> position & 1;
        }
        return bits;
    }
}
