package cl.almejo.vsim.core.computer.sm83;

/**
 * The 256 instructions after CB: rotations and shifts, BIT, RES and SET, on a register or on (HL). Adapted from OSOM's
 * {@code OperationCB_aHL}. Cycle 1 fetched CB and cycle 2 the second opcode; on (HL) the byte is read in cycle 3 and,
 * except for BIT, written back in cycle 4.
 */
final class Sm83Prefixed {

    private static final int ROTATE_BLOCK = 0;
    private static final int BIT_BLOCK = 1;
    private static final int RESET_BLOCK = 2;

    private Sm83Prefixed() {
    }

    static int cycles(int opcode) {
        if (Sm83Opcode.low(opcode) != Sm83Registers.CODE_MEMORY) {
            return 2;
        }
        return Sm83Opcode.block(opcode) == BIT_BLOCK ? 3 : 4;
    }

    static void step(Sm83Machine machine, int opcode, int cycle) {
        Sm83Registers registers = machine.registers;
        int target = Sm83Opcode.low(opcode);
        if (target != Sm83Registers.CODE_MEMORY) {
            if (cycle == 2) {
                registers.set(target, apply(registers, opcode, registers.get(target)));
            }
        } else if (cycle == 3) {
            machine.data = machine.read(registers.hl());
            if (Sm83Opcode.block(opcode) == BIT_BLOCK) {
                apply(registers, opcode, machine.data);
            }
        } else if (cycle == 4) {
            machine.write(registers.hl(), apply(registers, opcode, machine.data));
        }
    }

    /** The new value of the register or byte (BIT leaves it as it was and only sets the flags). */
    private static int apply(Sm83Registers registers, int opcode, int value) {
        int bit = Sm83Opcode.middle(opcode);
        return switch (Sm83Opcode.block(opcode)) {
            case ROTATE_BLOCK -> Sm83Alu.rotateOrShift(registers, bit, value);
            case BIT_BLOCK -> {
                Sm83Alu.testBit(registers, bit, value);
                yield value;
            }
            case RESET_BLOCK -> value & ~(1 << bit);
            default -> value | 1 << bit;
        };
    }
}
