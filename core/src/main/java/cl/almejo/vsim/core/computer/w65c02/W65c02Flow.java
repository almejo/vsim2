package cl.almejo.vsim.core.computer.w65c02;

/** The steps that move the program counter: branches, jumps, calls, returns, interrupts and the reset. */
final class W65c02Flow {

    private static final int WORD = 0xFFFF;
    private static final int BYTE = 0xFF;
    private static final int PAGE = 0xFF00;
    private static final int BYTE_BITS = 8;
    private static final int NON_MASKABLE_VECTOR = 0xFFFA;
    private static final int RESET_VECTOR = 0xFFFC;
    /** IRQB and BRK share it. */
    private static final int INTERRUPT_VECTOR = 0xFFFE;

    private W65c02Flow() {
    }

    /** Whether the branch {@code opcode} jumps with the flags as they are; the ones on a bit know it later. */
    static boolean isTaken(W65c02Machine machine, W65c02Opcode opcode) {
        return switch (opcode.operation()) {
            case BRA -> true;
            case BCC -> !machine.flag(W65c02Flags.CARRY);
            case BCS -> machine.flag(W65c02Flags.CARRY);
            case BNE -> !machine.flag(W65c02Flags.ZERO);
            case BEQ -> machine.flag(W65c02Flags.ZERO);
            case BPL -> !machine.flag(W65c02Flags.NEGATIVE);
            case BMI -> machine.flag(W65c02Flags.NEGATIVE);
            case BVC -> !machine.flag(W65c02Flags.OVERFLOW);
            case BVS -> machine.flag(W65c02Flags.OVERFLOW);
            default -> false;
        };
    }

    /** The signed distance, the last byte of every branch: from the next instruction to where it goes. */
    static void branchOffset(W65c02Machine machine) {
        int offset = machine.readImmediate();
        if (machine.opcode().mode() == W65c02Mode.RELATIVE) {
            machine.first = offset;
        } else {
            machine.second = offset;
        }
        machine.setAddress(machine.pc + (byte) offset & WORD);
        machine.crossed = W65c02Addressing.isOtherPage(machine.pc, machine.address);
    }

    /** One cycle to add the distance; across a page the program counter needs another. */
    static void branch(W65c02Machine machine) {
        machine.idle();
        if (!machine.crossed || machine.isLastStep()) {
            machine.pc = machine.address;
        }
    }

    /** Before the high byte is right the chip reads at the old page. */
    static void branchToOtherPage(W65c02Machine machine) {
        machine.readUnused(machine.pc & PAGE | machine.address & BYTE);
        machine.pc = machine.address;
    }

    /** BBR and BBS: the bit in page zero decides. */
    static void readBit(W65c02Machine machine) {
        W65c02Opcode opcode = machine.opcode();
        boolean set = (machine.read(machine.address) & opcode.bitMask()) != 0;
        machine.taken = set == (opcode.operation() == W65c02Operation.BBS);
    }

    static void pushProgramCounterHigh(W65c02Machine machine) {
        machine.push(machine.pc >> BYTE_BITS);
    }

    static void pushProgramCounterLow(W65c02Machine machine) {
        machine.push(machine.pc & BYTE);
    }

    static void pushStatus(W65c02Machine machine, int breakFlag) {
        machine.push(machine.status | W65c02Flags.ALWAYS_ONE | breakFlag);
    }

    static void pushNothing(W65c02Machine machine) {
        machine.readUnused(machine.stackAddress());
        machine.s = machine.s - 1 & BYTE;
    }

    static void pullStatus(W65c02Machine machine) {
        machine.status = machine.pull() & W65c02Flags.KEPT;
    }

    static void pullProgramCounterLow(W65c02Machine machine) {
        machine.data = machine.pull();
        machine.address = machine.data;
        machine.addressBytes = 1;
    }

    static void pullProgramCounterHigh(W65c02Machine machine) {
        goTo(machine, W65c02Addressing.word(machine.pull(), machine.data));
    }

    static void stepOverCall(W65c02Machine machine) {
        machine.skipByte();
        machine.setAddress(machine.pc);
    }

    static void vectorLow(W65c02Machine machine) {
        machine.signal = W65c02Access.Signal.VECTOR_PULL;
        machine.data = machine.read(vector(machine));
        machine.address = machine.data;
        machine.addressBytes = 1;
    }

    /** The interrupts, BRK and the reset all leave I = 1 and D = 0. */
    static void vectorHigh(W65c02Machine machine) {
        machine.signal = W65c02Access.Signal.VECTOR_PULL;
        goTo(machine, W65c02Addressing.word(machine.read(vector(machine) + 1), machine.data));
        machine.setFlag(W65c02Flags.INTERRUPTS_DISABLED, true);
        machine.setFlag(W65c02Flags.DECIMAL, false);
    }

    private static int vector(W65c02Machine machine) {
        return switch (machine.kind) {
            case RESET -> RESET_VECTOR;
            case NON_MASKABLE_INTERRUPT -> NON_MASKABLE_VECTOR;
            case INTERRUPT, INSTRUCTION -> INTERRUPT_VECTOR;
        };
    }

    static void jump(W65c02Machine machine) {
        machine.second = machine.readImmediate();
        goTo(machine, W65c02Addressing.word(machine.second, machine.first));
    }

    static void jumpPointerHigh(W65c02Machine machine) {
        goTo(machine, W65c02Addressing.word(machine.read(machine.address + 1 & WORD), machine.data));
    }

    static void jumpPointerInPage(W65c02Machine machine) {
        machine.readUnused(machine.address & PAGE | machine.address + 1 & BYTE);
    }

    private static void goTo(W65c02Machine machine, int destination) {
        machine.setAddress(destination);
        machine.pc = destination;
    }
}
