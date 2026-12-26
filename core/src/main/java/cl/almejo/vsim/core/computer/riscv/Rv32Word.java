package cl.almejo.vsim.core.computer.riscv;

/** The fields of an instruction of 32 bits, and the instructions made from their fields. */
final class Rv32Word {

    static final int OPCODE_LOAD = 0x03;
    static final int OPCODE_FENCE = 0x0F;
    static final int OPCODE_IMMEDIATE = 0x13;
    static final int OPCODE_AUIPC = 0x17;
    static final int OPCODE_STORE = 0x23;
    static final int OPCODE_ATOMIC = 0x2F;
    static final int OPCODE_REGISTERS = 0x33;
    static final int OPCODE_LUI = 0x37;
    static final int OPCODE_BRANCH = 0x63;
    static final int OPCODE_JALR = 0x67;
    static final int OPCODE_JAL = 0x6F;
    static final int OPCODE_SYSTEM = 0x73;

    private static final int REGISTER_MASK = 0x1F;

    private Rv32Word() {
    }

    static int opcode(int word) {
        return word & 0x7F;
    }

    /** The register an instruction writes. */
    static int target(int word) {
        return word >>> 7 & REGISTER_MASK;
    }

    static int function3(int word) {
        return word >>> 12 & 7;
    }

    static int source1(int word) {
        return word >>> 15 & REGISTER_MASK;
    }

    static int source2(int word) {
        return word >>> 20 & REGISTER_MASK;
    }

    static int function7(int word) {
        return word >>> 25;
    }

    /** The immediate of 12 bits of the loads, JALR and the operations with a constant. */
    static int immediate(int word) {
        return word >> 20;
    }

    /** The address of the control register, the same bits without sign. */
    static int control(int word) {
        return word >>> 20;
    }

    static int storeOffset(int word) {
        return word >> 25 << 5 | target(word);
    }

    static int branchOffset(int word) {
        return word >> 31 << 12 | (word >>> 7 & 1) << 11 | (word >>> 25 & 0x3F) << 5 | (word >>> 8 & 0xF) << 1;
    }

    static int jumpOffset(int word) {
        return word >> 31 << 20 | word & 0xFF000 | (word >>> 20 & 1) << 11 | (word >>> 21 & 0x3FF) << 1;
    }

    /** The upper 20 bits of LUI and AUIPC, in their place. */
    static int upper(int word) {
        return word & 0xFFFFF000;
    }

    static int ofRegisters(int function7, int source2, int source1, int function3, int target) {
        return function7 << 25 | source2 << 20 | source1 << 15 | function3 << 12 | target << 7 | OPCODE_REGISTERS;
    }

    static int ofImmediate(int immediate, int source, int function3, int target, int opcode) {
        return immediate << 20 | source << 15 | function3 << 12 | target << 7 | opcode;
    }

    static int ofStoreWord(int offset, int source, int base) {
        return offset >> 5 << 25 | source << 20 | base << 15 | 2 << 12 | (offset & REGISTER_MASK) << 7
                | OPCODE_STORE;
    }

    /** A branch that compares {@code source} with 0. */
    static int ofBranchOnZero(int offset, int source, int function3) {
        return (offset >>> 12 & 1) << 31 | (offset >>> 5 & 0x3F) << 25 | source << 15 | function3 << 12
                | (offset >>> 1 & 0xF) << 8 | (offset >>> 11 & 1) << 7 | OPCODE_BRANCH;
    }

    static int ofJump(int offset, int target) {
        return (offset >>> 20 & 1) << 31 | (offset >>> 1 & 0x3FF) << 21 | (offset >>> 11 & 1) << 20
                | offset & 0xFF000 | target << 7 | OPCODE_JAL;
    }
}
