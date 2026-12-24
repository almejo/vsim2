package cl.almejo.vsim.core.computer.w65c02;

/** The steps where the operations work on a byte, a register or a flag. */
final class W65c02Execution {

    private static final int BYTE = 0xFF;
    private static final int SIGN = 0x80;
    private static final int LOWEST_BIT = 0x01;

    private W65c02Execution() {
    }

    static void readImmediate(W65c02Machine machine) {
        machine.first = machine.readImmediate();
        work(machine, machine.first);
    }

    static void readAndWork(W65c02Machine machine) {
        work(machine, machine.read(machine.address));
    }

    private static void work(W65c02Machine machine, int value) {
        switch (machine.opcode().operation()) {
            case LDA -> machine.a = machine.result(value);
            case LDX -> machine.x = machine.result(value);
            case LDY -> machine.y = machine.result(value);
            case AND -> machine.a = machine.result(machine.a & value);
            case ORA -> machine.a = machine.result(machine.a | value);
            case EOR -> machine.a = machine.result(machine.a ^ value);
            case CMP -> compare(machine, machine.a, value);
            case CPX -> compare(machine, machine.x, value);
            case CPY -> compare(machine, machine.y, value);
            case ADC -> accumulate(machine, W65c02Alu.add(machine.a, value, machine.flag(W65c02Flags.CARRY),
                    machine.flag(W65c02Flags.DECIMAL)));
            case SBC -> accumulate(machine, W65c02Alu.subtract(machine.a, value, machine.flag(W65c02Flags.CARRY),
                    machine.flag(W65c02Flags.DECIMAL)));
            case BIT -> testBits(machine, value);
            default -> throw notHere(machine);
        }
    }

    private static void accumulate(W65c02Machine machine, W65c02Alu.Result sum) {
        machine.a = machine.result(sum.value());
        machine.setFlag(W65c02Flags.CARRY, sum.carry());
        machine.setFlag(W65c02Flags.OVERFLOW, sum.overflow());
    }

    private static void compare(W65c02Machine machine, int register, int value) {
        machine.result(register - value & BYTE);
        machine.setFlag(W65c02Flags.CARRY, register >= value);
    }

    /** BIT copies bits 7 and 6 of memory to N and V; with an immediate byte it only tells Z. */
    private static void testBits(W65c02Machine machine, int value) {
        machine.setFlag(W65c02Flags.ZERO, (machine.a & value) == 0);
        if (machine.opcode().mode() != W65c02Mode.IMMEDIATE) {
            machine.setFlag(W65c02Flags.NEGATIVE, W65c02Flags.isSet(value, W65c02Flags.NEGATIVE));
            machine.setFlag(W65c02Flags.OVERFLOW, W65c02Flags.isSet(value, W65c02Flags.OVERFLOW));
        }
    }

    static void writeRegister(W65c02Machine machine) {
        machine.write(machine.address, switch (machine.opcode().operation()) {
            case STA -> machine.a;
            case STX -> machine.x;
            case STY -> machine.y;
            case STZ -> 0;
            default -> throw notHere(machine);
        });
    }

    static void readToModify(W65c02Machine machine) {
        lock(machine);
        machine.data = machine.read(machine.address);
    }

    static void modify(W65c02Machine machine) {
        lock(machine);
        machine.readUnused(machine.address);
        machine.data = modified(machine, machine.data);
    }

    static void writeModified(W65c02Machine machine) {
        lock(machine);
        machine.write(machine.address, machine.data);
    }

    /** MLB tells the instructions the datasheet lists (3.5): RMB and SMB are not among them. */
    private static void lock(W65c02Machine machine) {
        W65c02Operation operation = machine.opcode().operation();
        if (operation != W65c02Operation.RMB && operation != W65c02Operation.SMB) {
            machine.signal = W65c02Access.Signal.MEMORY_LOCK;
        }
    }

    private static int modified(W65c02Machine machine, int value) {
        return switch (machine.opcode().operation()) {
            case ASL -> shiftLeft(machine, value, false);
            case ROL -> shiftLeft(machine, value, machine.flag(W65c02Flags.CARRY));
            case LSR -> shiftRight(machine, value, false);
            case ROR -> shiftRight(machine, value, machine.flag(W65c02Flags.CARRY));
            case INC -> machine.result(value + 1 & BYTE);
            case DEC -> machine.result(value - 1 & BYTE);
            case RMB -> value & ~machine.opcode().bitMask();
            case SMB -> value | machine.opcode().bitMask();
            case TRB -> {
                machine.setFlag(W65c02Flags.ZERO, (machine.a & value) == 0);
                yield value & ~machine.a;
            }
            case TSB -> {
                machine.setFlag(W65c02Flags.ZERO, (machine.a & value) == 0);
                yield value | machine.a;
            }
            default -> throw notHere(machine);
        };
    }

    private static int shiftLeft(W65c02Machine machine, int value, boolean entering) {
        machine.setFlag(W65c02Flags.CARRY, (value & SIGN) != 0);
        return machine.result(value << 1 & BYTE | (entering ? LOWEST_BIT : 0));
    }

    private static int shiftRight(W65c02Machine machine, int value, boolean entering) {
        machine.setFlag(W65c02Flags.CARRY, (value & LOWEST_BIT) != 0);
        return machine.result(value >> 1 | (entering ? SIGN : 0));
    }

    /** One cycle inside, while the bus reads the next byte for nothing. */
    static void workInside(W65c02Machine machine) {
        machine.idle();
        if (machine.opcode().mode() == W65c02Mode.ACCUMULATOR) {
            machine.a = modified(machine, machine.a);
            return;
        }
        switch (machine.opcode().operation()) {
            case INX -> machine.x = machine.result(machine.x + 1 & BYTE);
            case INY -> machine.y = machine.result(machine.y + 1 & BYTE);
            case DEX -> machine.x = machine.result(machine.x - 1 & BYTE);
            case DEY -> machine.y = machine.result(machine.y - 1 & BYTE);
            case TAX -> machine.x = machine.result(machine.a);
            case TAY -> machine.y = machine.result(machine.a);
            case TSX -> machine.x = machine.result(machine.s);
            case TXA -> machine.a = machine.result(machine.x);
            case TYA -> machine.a = machine.result(machine.y);
            case TXS -> machine.s = machine.x;
            case NOP -> { }
            default -> changeFlag(machine);
        }
    }

    private static void changeFlag(W65c02Machine machine) {
        switch (machine.opcode().operation()) {
            case CLC -> machine.setFlag(W65c02Flags.CARRY, false);
            case SEC -> machine.setFlag(W65c02Flags.CARRY, true);
            case CLD -> machine.setFlag(W65c02Flags.DECIMAL, false);
            case SED -> machine.setFlag(W65c02Flags.DECIMAL, true);
            case CLI -> machine.setFlag(W65c02Flags.INTERRUPTS_DISABLED, false);
            case SEI -> machine.setFlag(W65c02Flags.INTERRUPTS_DISABLED, true);
            case CLV -> machine.setFlag(W65c02Flags.OVERFLOW, false);
            default -> throw notHere(machine);
        }
    }

    static void pushRegister(W65c02Machine machine) {
        machine.push(switch (machine.opcode().operation()) {
            case PHA -> machine.a;
            case PHX -> machine.x;
            case PHY -> machine.y;
            case PHP -> machine.status | W65c02Flags.ALWAYS_ONE | W65c02Flags.BREAK;
            default -> throw notHere(machine);
        });
    }

    static void pullRegister(W65c02Machine machine) {
        int value = machine.pull();
        switch (machine.opcode().operation()) {
            case PLA -> machine.a = machine.result(value);
            case PLX -> machine.x = machine.result(value);
            case PLY -> machine.y = machine.result(value);
            case PLP -> machine.status = value & W65c02Flags.KEPT;
            default -> throw notHere(machine);
        }
    }

    private static IllegalStateException notHere(W65c02Machine machine) {
        return new IllegalStateException("Not a step of " + machine.opcode());
    }
}
