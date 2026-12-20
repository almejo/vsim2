package cl.almejo.vsim.core.computer.sm83;

import static cl.almejo.vsim.core.computer.sm83.Sm83Registers.BYTE;
import static cl.almejo.vsim.core.computer.sm83.Sm83Registers.BYTE_BITS;
import static cl.almejo.vsim.core.computer.sm83.Sm83Registers.WORD;

/**
 * The loads: register to register, immediates, through BC, DE and HL, the high page (LDH), absolute addresses, the
 * 16-bit loads, PUSH and POP. One bus access per cycle; the first cycle is the opcode's fetch.
 */
final class Sm83Loads {

    private static final int CODE_MEMORY = Sm83Registers.CODE_MEMORY;
    private static final int STORE_STACK_POINTER = 0x08;
    private static final int STORE_HIGH = 0xE0;
    private static final int LOAD_HIGH = 0xF0;
    private static final int STORE_HIGH_C = 0xE2;
    private static final int LOAD_HIGH_C = 0xF2;
    private static final int STORE_ABSOLUTE = 0xEA;
    private static final int LOAD_ABSOLUTE = 0xFA;
    private static final int LOAD_STACK_POINTER_FROM_HL = 0xF9;
    private static final int LOAD_PAIR_COLUMN = 1;
    private static final int THROUGH_PAIR_COLUMN = 2;
    private static final int POP_COLUMN = 1;
    /** The codes of the pairs of column 2: BC and DE, then HL+ and HL- (both through HL). */
    private static final int HL_INCREMENT_PAIR = 2;
    private static final int HL_DECREMENT_PAIR = 3;

    private Sm83Loads() {
    }

    static int cycles(int opcode) {
        int low = Sm83Opcode.low(opcode);
        return switch (Sm83Opcode.block(opcode)) {
            case 0 -> blockZeroCycles(opcode, low);
            case 1 -> low == CODE_MEMORY || Sm83Opcode.middle(opcode) == CODE_MEMORY ? 2 : 1;
            default -> blockThreeCycles(opcode, low);
        };
    }

    private static int blockZeroCycles(int opcode, int low) {
        if (opcode == STORE_STACK_POINTER) {
            return 5;
        }
        return switch (low) {
            case LOAD_PAIR_COLUMN -> 3;
            case THROUGH_PAIR_COLUMN -> 2;
            default -> Sm83Opcode.middle(opcode) == CODE_MEMORY ? 3 : 2;
        };
    }

    private static int blockThreeCycles(int opcode, int low) {
        return switch (opcode) {
            case STORE_HIGH, LOAD_HIGH -> 3;
            case STORE_HIGH_C, LOAD_HIGH_C, LOAD_STACK_POINTER_FROM_HL -> 2;
            case STORE_ABSOLUTE, LOAD_ABSOLUTE -> 4;
            default -> low == POP_COLUMN ? 3 : 4;
        };
    }

    static void step(Sm83Machine machine, int opcode, int cycle) {
        switch (Sm83Opcode.block(opcode)) {
            case 0 -> blockZero(machine, opcode, cycle);
            case 1 -> registerToRegister(machine, opcode, cycle);
            default -> blockThree(machine, opcode, cycle);
        }
    }

    private static void blockZero(Sm83Machine machine, int opcode, int cycle) {
        if (opcode == STORE_STACK_POINTER) {
            storeStackPointer(machine, cycle);
            return;
        }
        switch (Sm83Opcode.low(opcode)) {
            case LOAD_PAIR_COLUMN -> loadPair(machine, opcode, cycle);
            case THROUGH_PAIR_COLUMN -> throughPair(machine, opcode, cycle);
            default -> loadImmediate(machine, opcode, cycle);
        }
    }

    /** LD (nn),SP: the two bytes of the address, then SP low byte first. */
    private static void storeStackPointer(Sm83Machine machine, int cycle) {
        machine.readWordOperand(cycle);
        if (cycle == 4) {
            machine.write(machine.operandAddress(), machine.registers.sp);
        } else if (cycle == 5) {
            machine.write(machine.operandAddress() + 1 & WORD, machine.registers.sp >> BYTE_BITS);
        }
    }

    /** LD rr,nn. */
    private static void loadPair(Sm83Machine machine, int opcode, int cycle) {
        machine.readWordOperand(cycle);
        if (cycle == 3) {
            machine.registers.setPair(Sm83Opcode.pair(opcode), machine.operandAddress());
        }
    }

    /** LD (BC),A / LD A,(BC) and the same with DE, HL+ and HL-. */
    private static void throughPair(Sm83Machine machine, int opcode, int cycle) {
        if (cycle != 2) {
            return;
        }
        Sm83Registers registers = machine.registers;
        int pair = Sm83Opcode.pair(opcode);
        int address = pair < HL_INCREMENT_PAIR ? registers.pair(pair) : registers.hl();
        if (Sm83Opcode.odd(opcode)) {
            registers.a = machine.read(address);
        } else {
            machine.write(address, registers.a);
        }
        if (pair == HL_INCREMENT_PAIR) {
            registers.setHl(address + 1 & WORD);
        } else if (pair == HL_DECREMENT_PAIR) {
            registers.setHl(address - 1 & WORD);
        }
    }

    /** LD r,n and LD (HL),n. */
    private static void loadImmediate(Sm83Machine machine, int opcode, int cycle) {
        int target = Sm83Opcode.middle(opcode);
        if (cycle == 2) {
            machine.operand1 = machine.readImmediate();
            if (target != CODE_MEMORY) {
                machine.registers.set(target, machine.operand1);
            }
        } else if (cycle == 3) {
            machine.write(machine.registers.hl(), machine.operand1);
        }
    }

    /** LD r,r', LD r,(HL) and LD (HL),r. */
    private static void registerToRegister(Sm83Machine machine, int opcode, int cycle) {
        Sm83Registers registers = machine.registers;
        int target = Sm83Opcode.middle(opcode);
        int source = Sm83Opcode.low(opcode);
        if (source == CODE_MEMORY) {
            if (cycle == 2) {
                registers.set(target, machine.read(registers.hl()));
            }
        } else if (target == CODE_MEMORY) {
            if (cycle == 2) {
                machine.write(registers.hl(), registers.get(source));
            }
        } else {
            registers.set(target, registers.get(source));
        }
    }

    private static void blockThree(Sm83Machine machine, int opcode, int cycle) {
        switch (opcode) {
            case STORE_HIGH, LOAD_HIGH -> highPage(machine, opcode == LOAD_HIGH, cycle);
            case STORE_HIGH_C, LOAD_HIGH_C -> highPageThroughC(machine, opcode == LOAD_HIGH_C, cycle);
            case STORE_ABSOLUTE, LOAD_ABSOLUTE -> absolute(machine, opcode == LOAD_ABSOLUTE, cycle);
            case LOAD_STACK_POINTER_FROM_HL -> stackPointerFromHl(machine, cycle);
            default -> pushOrPop(machine, opcode, cycle);
        }
    }

    /** LDH (n),A and LDH A,(n): the byte n, then FF00+n. */
    private static void highPage(Sm83Machine machine, boolean load, int cycle) {
        if (cycle == 2) {
            machine.operand1 = machine.readImmediate();
        } else if (cycle == 3) {
            accumulatorAt(machine, Sm83Machine.highPage(machine.operand1), load);
        }
    }

    /** LDH (C),A and LDH A,(C): FF00+C. */
    private static void highPageThroughC(Sm83Machine machine, boolean load, int cycle) {
        if (cycle == 2) {
            accumulatorAt(machine, Sm83Machine.highPage(machine.registers.c), load);
        }
    }

    /** LD (nn),A and LD A,(nn). */
    private static void absolute(Sm83Machine machine, boolean load, int cycle) {
        machine.readWordOperand(cycle);
        if (cycle == 4) {
            accumulatorAt(machine, machine.operandAddress(), load);
        }
    }

    private static void accumulatorAt(Sm83Machine machine, int address, boolean load) {
        if (load) {
            machine.registers.a = machine.read(address);
        } else {
            machine.write(address, machine.registers.a);
        }
    }

    private static void stackPointerFromHl(Sm83Machine machine, int cycle) {
        if (cycle == 2) {
            machine.registers.sp = machine.registers.hl();
        }
    }

    /** POP rr (low byte first) and PUSH rr (a wait, then high byte first). */
    private static void pushOrPop(Sm83Machine machine, int opcode, int cycle) {
        int pair = Sm83Opcode.pair(opcode);
        Sm83Registers registers = machine.registers;
        if (Sm83Opcode.low(opcode) == POP_COLUMN) {
            if (cycle == 2) {
                machine.operand1 = machine.pop();
            } else if (cycle == 3) {
                machine.operand2 = machine.pop();
                registers.setStackPair(pair, machine.operandAddress());
            }
            return;
        }
        if (cycle == 3) {
            machine.push(registers.stackPair(pair) >> BYTE_BITS);
        } else if (cycle == 4) {
            machine.push(registers.stackPair(pair) & BYTE);
        }
    }
}
