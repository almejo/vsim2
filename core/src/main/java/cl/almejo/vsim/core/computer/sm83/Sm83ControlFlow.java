package cl.almejo.vsim.core.computer.sm83;

import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.CALL;
import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.JUMP;
import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.JUMP_TO_HL;
import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.RETURN;
import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.RETURN_FROM_INTERRUPT;
import static cl.almejo.vsim.core.computer.sm83.Sm83Registers.BYTE;
import static cl.almejo.vsim.core.computer.sm83.Sm83Registers.BYTE_BITS;
import static cl.almejo.vsim.core.computer.sm83.Sm83Registers.WORD;

/**
 * What moves the program counter: JR, JP, CALL, RET, RETI, RST, each with or without a condition, and the five cycles
 * of serving an interrupt. A jump to its own address stays there (OSOM took «PC did not move» for «add the length»).
 */
final class Sm83ControlFlow {

    private static final int JUMP_RELATIVE = 0x18;
    private static final int CONDITIONAL_RETURN_COLUMN = 0;
    private static final int CONDITIONAL_JUMP_COLUMN = 2;
    private static final int CONDITIONAL_CALL_COLUMN = 4;
    private static final int RESTART_COLUMN = 7;
    private static final int RESTART_VECTOR_MASK = 0x38;
    private static final int FIRST_INTERRUPT_VECTOR = 0x40;
    /** The five cycles of serving an interrupt: two waits, the two bytes of PC pushed, the jump. */
    static final int INTERRUPT_CYCLES = 5;

    private Sm83ControlFlow() {
    }

    static int cycles(Sm83Registers registers, int opcode) {
        if (Sm83Opcode.block(opcode) == 0) {
            return opcode == JUMP_RELATIVE || registers.condition(Sm83Opcode.condition(opcode)) ? 3 : 2;
        }
        return switch (opcode) {
            case RETURN, RETURN_FROM_INTERRUPT, JUMP -> 4;
            case JUMP_TO_HL -> 1;
            case CALL -> 6;
            default -> conditionalCycles(registers, opcode);
        };
    }

    private static int conditionalCycles(Sm83Registers registers, int opcode) {
        boolean taken = registers.condition(Sm83Opcode.condition(opcode));
        return switch (Sm83Opcode.low(opcode)) {
            case CONDITIONAL_RETURN_COLUMN -> taken ? 5 : 2;
            case CONDITIONAL_JUMP_COLUMN -> taken ? 4 : 3;
            case CONDITIONAL_CALL_COLUMN -> taken ? 6 : 3;
            default -> 4;
        };
    }

    static void step(Sm83Machine machine, int opcode, int cycle) {
        if (Sm83Opcode.block(opcode) == 0) {
            jumpRelative(machine, cycle);
            return;
        }
        switch (opcode) {
            case RETURN, RETURN_FROM_INTERRUPT -> returnFrom(machine, opcode == RETURN_FROM_INTERRUPT, cycle);
            case JUMP_TO_HL -> machine.registers.pc = machine.registers.hl();
            case JUMP -> jump(machine, cycle);
            case CALL -> call(machine, cycle);
            default -> conditionalOrRestart(machine, opcode, cycle);
        }
    }

    private static void conditionalOrRestart(Sm83Machine machine, int opcode, int cycle) {
        switch (Sm83Opcode.low(opcode)) {
            case CONDITIONAL_RETURN_COLUMN -> {
                if (cycle > 2) {
                    returnFrom(machine, false, cycle - 1);
                }
            }
            case CONDITIONAL_JUMP_COLUMN -> jump(machine, cycle);
            case CONDITIONAL_CALL_COLUMN -> call(machine, cycle);
            case RESTART_COLUMN -> pushProgramCounterAndJump(machine, cycle, opcode & RESTART_VECTOR_MASK);
            default -> throw new IllegalArgumentException("Not a control flow opcode: " + opcode);
        }
    }

    /** JR e and JR cc,e: the offset, then a wait while PC moves; without the condition it ends after the offset. */
    private static void jumpRelative(Sm83Machine machine, int cycle) {
        if (cycle == 2) {
            machine.operand1 = machine.readImmediate();
        } else if (cycle == 3) {
            machine.registers.pc = machine.registers.pc + (byte) machine.operand1 & WORD;
        }
    }

    /** JP nn and JP cc,nn: the address, then a wait while PC moves. */
    private static void jump(Sm83Machine machine, int cycle) {
        machine.readWordOperand(cycle);
        if (cycle == 4) {
            machine.registers.pc = machine.operandAddress();
        }
    }

    /** CALL nn and CALL cc,nn: the address, a wait, then the return address pushed high byte first. */
    private static void call(Sm83Machine machine, int cycle) {
        machine.readWordOperand(cycle);
        if (cycle == 5) {
            machine.push(machine.registers.pc >> BYTE_BITS);
        } else if (cycle == 6) {
            machine.push(machine.registers.pc & BYTE);
            machine.registers.pc = machine.operandAddress();
        }
    }

    /** RET and RETI: the address popped low byte first, then a wait while PC moves. RETI enables interrupts at once. */
    private static void returnFrom(Sm83Machine machine, boolean enableInterrupts, int cycle) {
        switch (cycle) {
            case 2 -> machine.operand1 = machine.pop();
            case 3 -> machine.operand2 = machine.pop();
            case 4 -> {
                machine.registers.pc = machine.operandAddress();
                if (enableInterrupts) {
                    machine.ime = true;
                }
            }
            default -> { }
        }
    }

    /**
     * RST and the last cycles of an interrupt: after the waits, PC pushed high byte first (cycles 3 and 4), and in the
     * last cycle the jump to {@code vector}.
     */
    private static void pushProgramCounterAndJump(Sm83Machine machine, int cycle, int vector) {
        if (cycle == 3) {
            machine.push(machine.registers.pc >> BYTE_BITS);
        } else if (cycle == 4) {
            machine.push(machine.registers.pc & BYTE);
        }
        if (cycle == machine.cyclesOfInstruction) {
            machine.registers.pc = vector;
        }
    }

    /**
     * The first of the five cycles of an interrupt: the lowest bit asked for wins (bit 0, V-blank, first), interrupts
     * are disabled and IACK says which one was taken. Nothing is read: the opcode at PC is not fetched.
     */
    static void beginInterrupt(Sm83Machine machine) {
        int bit = Integer.lowestOneBit(machine.interruptsRequested);
        machine.ime = false;
        machine.imeScheduled = false;
        machine.beginInstruction();
        machine.servedInterrupt = bit;
        machine.interruptTaken = bit;
        machine.cyclesOfInstruction = INTERRUPT_CYCLES;
    }

    static void interruptStep(Sm83Machine machine, int cycle) {
        pushProgramCounterAndJump(machine, cycle, interruptVector(machine.servedInterrupt));
    }

    /** Where the interrupt of {@code bit} (1, 2, 4, 8 or 16) jumps: 40, 48, 50, 58 or 60. */
    static int interruptVector(int bit) {
        return FIRST_INTERRUPT_VECTOR + Sm83Opcode.VECTOR_SPACING * Integer.numberOfTrailingZeros(bit);
    }
}
