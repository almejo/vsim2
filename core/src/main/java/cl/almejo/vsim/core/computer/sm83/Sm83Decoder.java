package cl.almejo.vsim.core.computer.sm83;

import java.util.Set;

import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.ADD_STACK_POINTER;
import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.CALL;
import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.HALT;
import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.JUMP;
import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.JUMP_TO_HL;
import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.LOAD_HL_STACK_POINTER;
import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.RETURN;
import static cl.almejo.vsim.core.computer.sm83.Sm83Opcode.RETURN_FROM_INTERRUPT;


/**
 * Which family runs each base opcode, how many cycles it takes and what each of its cycles does. The families go by
 * the fields of the opcode ({@link Sm83Opcode}); the few one-cycle system instructions (NOP, STOP, HALT, DI, EI) are
 * here.
 */
final class Sm83Decoder {

    private static final int NOP = 0x00;
    private static final int STOP = 0x10;
    private static final int DISABLE_INTERRUPTS = 0xF3;
    private static final int ENABLE_INTERRUPTS = 0xFB;
    private static final int OPCODES = 256;
    /** CB and the opcode after it: the fetch of each. */
    private static final int PREFIX_CYCLES = 2;
    /** The columns of block 3 that jump conditionally: RET cc, JP cc and CALL cc. */
    private static final Set<Integer> CONDITIONAL_COLUMNS = Set.of(0, 2, 4);
    /** The first row of the conditions (NZ Z NC C) in the columns above; the next four rows are the other opcodes. */
    private static final int CONDITION_ROWS = 4;
    /** The column of RST in block 3. */
    private static final int RESTART_COLUMN = 7;
    /** RET, RETI, JP HL, JP nn and CALL nn: the control flow of block 3 outside the conditional and RST columns. */
    private static final Set<Integer> UNCONDITIONAL_CONTROL_FLOW = Set.of(RETURN,
            RETURN_FROM_INTERRUPT, JUMP_TO_HL, JUMP, CALL);
    private static final Set<Integer> SYSTEM_OPCODES = Set.of(NOP, STOP, HALT, DISABLE_INTERRUPTS,
            ENABLE_INTERRUPTS);
    private static final Set<Integer> ILLEGAL = Set.of(0xD3, 0xDB, 0xDD, 0xE3, 0xE4, 0xEB, 0xEC, 0xED, 0xF4, 0xFC,
            0xFD);
    private static final Family[] FAMILIES = new Family[OPCODES];

    static {
        for (int opcode = 0; opcode < OPCODES; opcode++) {
            FAMILIES[opcode] = classify(opcode);
        }
    }

    /** The family of a base opcode. */
    enum Family {
        LOAD,
        ARITHMETIC,
        CONTROL_FLOW,
        SYSTEM,
        PREFIX,
        ILLEGAL
    }

    private Sm83Decoder() {
    }

    static Family family(int opcode) {
        return FAMILIES[opcode];
    }

    private static Family classify(int opcode) {
        if (ILLEGAL.contains(opcode)) {
            return Family.ILLEGAL;
        }
        if (opcode == Sm83Opcode.PREFIX) {
            return Family.PREFIX;
        }
        if (SYSTEM_OPCODES.contains(opcode)) {
            return Family.SYSTEM;
        }
        if (isControlFlow(opcode)) {
            return Family.CONTROL_FLOW;
        }
        return isArithmetic(opcode) ? Family.ARITHMETIC : Family.LOAD;
    }

    /** JR in block 0 (column 0, rows 3–7); in block 3 the returns, jumps, calls and restarts. */
    private static boolean isControlFlow(int opcode) {
        int low = Sm83Opcode.low(opcode);
        int middle = Sm83Opcode.middle(opcode);
        if (Sm83Opcode.block(opcode) == 0) {
            return low == 0 && middle >= 3;
        }
        if (Sm83Opcode.block(opcode) != 3) {
            return false;
        }
        boolean conditional = middle < CONDITION_ROWS && CONDITIONAL_COLUMNS.contains(low);
        return conditional || low == RESTART_COLUMN || UNCONDITIONAL_CONTROL_FLOW.contains(opcode);
    }

    /** Block 2, the ALU immediates, ADD SP and LD HL,SP+e, and in block 0 the columns of INC, DEC, ADD HL and A. */
    private static boolean isArithmetic(int opcode) {
        int low = Sm83Opcode.low(opcode);
        return switch (Sm83Opcode.block(opcode)) {
            case 0 -> low >= 3 && low != 6 || low == 1 && Sm83Opcode.odd(opcode);
            case 2 -> true;
            case 3 -> low == 6 || opcode == ADD_STACK_POINTER || opcode == LOAD_HL_STACK_POINTER;
            default -> false;
        };
    }

    /** The cycles of a base opcode, with its condition as the flags are now; 1 for an illegal one and for CB. */
    static int cycles(Sm83Registers registers, int opcode) {
        return switch (family(opcode)) {
            case LOAD -> Sm83Loads.cycles(opcode);
            case ARITHMETIC -> Sm83Arithmetic.cycles(opcode);
            case CONTROL_FLOW -> Sm83ControlFlow.cycles(registers, opcode);
            case PREFIX -> PREFIX_CYCLES;
            case SYSTEM, ILLEGAL -> 1;
        };
    }

    /** Cycle {@code cycle} (1 is the fetch, already done) of a legal base opcode other than CB. */
    static void step(Sm83Machine machine, int opcode, int cycle) {
        switch (family(opcode)) {
            case LOAD -> Sm83Loads.step(machine, opcode, cycle);
            case ARITHMETIC -> Sm83Arithmetic.step(machine, opcode, cycle);
            case CONTROL_FLOW -> Sm83ControlFlow.step(machine, opcode, cycle);
            case SYSTEM -> system(machine, opcode);
            case PREFIX, ILLEGAL -> throw new IllegalArgumentException("Not run by step: " + opcode);
        }
    }

    private static void system(Sm83Machine machine, int opcode) {
        switch (opcode) {
            case STOP -> machine.mode = Sm83State.Mode.STOPPED;
            case HALT -> halt(machine);
            case DISABLE_INTERRUPTS -> {
                machine.ime = false;
                machine.imeScheduled = false;
            }
            case ENABLE_INTERRUPTS -> machine.imeScheduled = true;
            default -> { }
        }
    }

    /**
     * HALT waits for an interrupt. If one is already asked for, it does not wait: with interrupts enabled the interrupt
     * is served next; with them disabled the processor reads the next opcode without moving PC (the HALT bug).
     */
    private static void halt(Sm83Machine machine) {
        if (machine.interruptsRequested == 0) {
            machine.mode = Sm83State.Mode.HALTED;
        } else if (!machine.ime) {
            machine.haltBug = true;
        }
    }
}
