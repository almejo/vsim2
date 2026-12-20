package cl.almejo.vsim.core.computer.sm83;

import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.ADD_STACK_POINTER;
import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.LOAD_HL_STACK_POINTER;
import static cl.almejo.vsim.core.computer.sm83.Sm83Registers.BYTE;
import static cl.almejo.vsim.core.computer.sm83.Sm83Registers.WORD;

/**
 * The arithmetic instructions: the ALU rows on registers, (HL) and immediates, INC and DEC of bytes and pairs,
 * ADD HL,rr, the stack pointer additions, the accumulator rotations, DAA, CPL, SCF and CCF. The sums themselves are in
 * {@link Sm83Alu}.
 */
final class Sm83Arithmetic {

    private static final int CODE_MEMORY = Sm83Registers.CODE_MEMORY;
    private static final int ADD_HL_COLUMN = 1;
    private static final int INCREMENT_PAIR_COLUMN = 3;
    private static final int INCREMENT_COLUMN = 4;
    private static final int DECREMENT_COLUMN = 5;
    private static final int ACCUMULATOR_COLUMN = 7;
    private static final int DECIMAL_ADJUST = 4;
    private static final int COMPLEMENT = 5;
    private static final int SET_CARRY = 6;
    private static final int COMPLEMENT_CARRY = 7;

    private Sm83Arithmetic() {
    }

    static int cycles(int opcode) {
        int low = Sm83Opcode.low(opcode);
        return switch (Sm83Opcode.block(opcode)) {
            case 0 -> blockZeroCycles(opcode, low);
            case 2 -> low == CODE_MEMORY ? 2 : 1;
            default -> switch (opcode) {
                case ADD_STACK_POINTER -> 4;
                case LOAD_HL_STACK_POINTER -> 3;
                default -> 2;
            };
        };
    }

    private static int blockZeroCycles(int opcode, int low) {
        return switch (low) {
            case ADD_HL_COLUMN, INCREMENT_PAIR_COLUMN -> 2;
            case INCREMENT_COLUMN, DECREMENT_COLUMN -> Sm83Opcode.middle(opcode) == CODE_MEMORY ? 3 : 1;
            default -> 1;
        };
    }

    static void step(Sm83Machine machine, int opcode, int cycle) {
        switch (Sm83Opcode.block(opcode)) {
            case 0 -> blockZero(machine, opcode, cycle);
            case 2 -> aluOnRegister(machine, opcode, cycle);
            default -> blockThree(machine, opcode, cycle);
        }
    }

    private static void blockZero(Sm83Machine machine, int opcode, int cycle) {
        Sm83Registers registers = machine.registers;
        switch (Sm83Opcode.low(opcode)) {
            case ADD_HL_COLUMN -> {
                if (cycle == 2) {
                    Sm83Alu.addToHl(registers, registers.pair(Sm83Opcode.pair(opcode)));
                }
            }
            case INCREMENT_PAIR_COLUMN -> {
                if (cycle == 2) {
                    int pair = Sm83Opcode.pair(opcode);
                    registers.setPair(pair, registers.pair(pair) + (Sm83Opcode.odd(opcode) ? -1 : 1) & WORD);
                }
            }
            case INCREMENT_COLUMN, DECREMENT_COLUMN -> incrementOrDecrement(machine, opcode, cycle);
            case ACCUMULATOR_COLUMN -> accumulator(registers, Sm83Opcode.middle(opcode));
            default -> throw new IllegalArgumentException("Not an arithmetic opcode: " + opcode);
        }
    }

    /** INC r, DEC r, and on (HL) a read and a write. */
    private static void incrementOrDecrement(Sm83Machine machine, int opcode, int cycle) {
        Sm83Registers registers = machine.registers;
        int target = Sm83Opcode.middle(opcode);
        boolean increment = Sm83Opcode.low(opcode) == INCREMENT_COLUMN;
        if (target != CODE_MEMORY) {
            registers.set(target, changeByOne(registers, registers.get(target), increment));
        } else if (cycle == 2) {
            machine.data = machine.read(registers.hl());
        } else if (cycle == 3) {
            machine.write(registers.hl(), changeByOne(registers, machine.data, increment));
        }
    }

    private static int changeByOne(Sm83Registers registers, int value, boolean increment) {
        return increment ? Sm83Alu.increment(registers, value) : Sm83Alu.decrement(registers, value);
    }

    /** RLCA RRCA RLA RRA DAA CPL SCF CCF, by bits 5–3. */
    private static void accumulator(Sm83Registers registers, int operation) {
        boolean zero = registers.flag(Sm83Registers.FLAG_ZERO);
        switch (operation) {
            case DECIMAL_ADJUST -> Sm83Alu.decimalAdjust(registers);
            case COMPLEMENT -> {
                registers.a = ~registers.a & BYTE;
                registers.f |= Sm83Registers.FLAG_SUBTRACT | Sm83Registers.FLAG_HALF_CARRY;
            }
            case SET_CARRY -> registers.setFlags(zero, false, false, true);
            case COMPLEMENT_CARRY -> registers.setFlags(zero, false, false,
                    !registers.flag(Sm83Registers.FLAG_CARRY));
            default -> Sm83Alu.rotateAccumulator(registers, operation);
        }
    }

    /** ADD ADC SUB SBC AND XOR OR CP with a register, or with (HL) in the second cycle. */
    private static void aluOnRegister(Sm83Machine machine, int opcode, int cycle) {
        Sm83Registers registers = machine.registers;
        int source = Sm83Opcode.low(opcode);
        if (source != CODE_MEMORY) {
            Sm83Alu.operate(registers, Sm83Opcode.middle(opcode), registers.get(source));
        } else if (cycle == 2) {
            Sm83Alu.operate(registers, Sm83Opcode.middle(opcode), machine.read(registers.hl()));
        }
    }

    private static void blockThree(Sm83Machine machine, int opcode, int cycle) {
        Sm83Registers registers = machine.registers;
        if (cycle == 2) {
            machine.operand1 = machine.readImmediate();
            if (opcode != ADD_STACK_POINTER && opcode != LOAD_HL_STACK_POINTER) {
                Sm83Alu.operate(registers, Sm83Opcode.middle(opcode), machine.operand1);
            }
        } else if (cycle == 3 && opcode == LOAD_HL_STACK_POINTER) {
            registers.setHl(Sm83Alu.addSignedToStackPointer(registers, machine.operand1));
        } else if (cycle == 4) {
            registers.sp = Sm83Alu.addSignedToStackPointer(registers, machine.operand1);
        }
    }
}
