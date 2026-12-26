package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Bus;
import cl.almejo.vsim.core.computer.sm83.Sm83Flags;
import cl.almejo.vsim.core.computer.sm83.Sm83HighRam;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.core.memory.MemoryContents;

/**
 * Runs the control ROMs in plain Java, one machine cycle at a time, doing only what the fields of each word say:
 * the paper version of the circuit, to prove the table before any wire is drawn. It reads the ROMs' words, not the
 * table, so it proves their coding too.
 */
final class MicrocodeInterpreter {

    private static final int BYTE = 0xFF;
    private static final int WORD = 0xFFFF;
    private static final int NIBBLE = 0x0F;
    private static final int HIGH_PAGE = 0xFF00;
    private static final int INTERRUPT_LINES = 0b11111;
    private static final int BUTTONS_INTERRUPT = 0b10000;
    private static final int FIRST_INTERRUPT_VECTOR = 0x40;
    private static final int RESTART_MASK = 0x38;
    /** The code of a pair of the opcode whose place SP or AF takes. */
    private static final int LAST_PAIR = 3;
    private static final int COMPARE = 7;
    /** The value of {@link #row} when the next cycle starts something new. */
    private static final int BEGIN = -1;

    private static final MemoryContents MAP = MicrocodeRoms.map();
    private static final MemoryContents COMPUTE = MicrocodeRoms.compute();
    private static final MemoryContents STORE = MicrocodeRoms.store();

    /** B C D E H L, nothing at 6, A at 7: the codes of the opcodes. */
    private final int[] bytes = new int[8];
    private int flags;
    private int stackPointer;
    private int programCounter;
    private int latchLow;
    private int latchHigh;
    private boolean keptCarry;

    private int opcode;
    private int row = BEGIN;
    private boolean prefixPage;
    private boolean interruptsEnabled;
    private boolean enableScheduled;
    private boolean haltBug;
    private Sm83State.Mode mode = Sm83State.Mode.RUNNING;
    private int servedInterrupt;
    private int interruptTaken;
    private int requests;
    private Sm83HighRam highRam = Sm83HighRam.empty();
    private Sm83Access lastAccess = Sm83Access.none(0);

    /** What the ALU gives: the carries are the raw ones of the adder, before turning them into borrows. */
    private record Result(int value, boolean carryFromBitThree, boolean carry) {
    }

    /** Between two instructions with {@code registers} and {@code inside}, everything else as after a reset. */
    void start(Sm83State.Registers registers, boolean interrupts, Sm83HighRam inside) {
        highRam = inside;
        bytes[0] = registers.b();
        bytes[1] = registers.c();
        bytes[2] = registers.d();
        bytes[3] = registers.e();
        bytes[4] = registers.h();
        bytes[5] = registers.l();
        bytes[7] = registers.a();
        flags = registers.f();
        stackPointer = registers.sp();
        programCounter = registers.pc();
        interruptsEnabled = interrupts;
        lastAccess = Sm83Access.none(programCounter);
    }

    Sm83State.Registers registers() {
        return new Sm83State.Registers(bytes[7], flags, bytes[0], bytes[1], bytes[2], bytes[3], bytes[4], bytes[5],
                stackPointer, programCounter);
    }

    boolean interruptsEnabled() {
        return interruptsEnabled;
    }

    Sm83State.Mode mode() {
        return mode;
    }

    int interruptTaken() {
        return interruptTaken;
    }

    Sm83HighRam highRam() {
        return highRam;
    }

    Sm83Access lastAccess() {
        return lastAccess;
    }

    void cycle(Sm83Bus bus, int interruptRequests, boolean busReleased) {
        requests = interruptRequests & highRam.interruptEnable() & INTERRUPT_LINES;
        interruptTaken = 0;
        boolean fetching = chooseRow();
        boolean enabledNow = fetching && !prefixPage && enableScheduled;
        if (enabledNow) {
            interruptsEnabled = true;
            enableScheduled = false;
        }
        int data = fetching ? read(bus, programCounter, busReleased) : BYTE;
        if (fetching) {
            opcode = data;
            row = (int) MAP.word((prefixPage ? 256 : 0) + opcode);
        }
        MicroRow signals = MicroRow.decode(COMPUTE.word(row), STORE.word(row));
        int base = fetching ? programCounter : base(signals);
        int sum = base + (fetching ? 1 : step(signals)) & WORD;
        int address = address(signals, base, sum);
        if (signals.get(MicroField.BUS) == MicroSignals.Bus.READ) {
            data = read(bus, address, busReleased);
        } else if (!fetching) {
            lastAccess = Sm83Access.none(address);
        }
        Result result = operate(signals, data);
        if (signals.get(MicroField.BUS) == MicroSignals.Bus.WRITE) {
            write(bus, address, result.value(), busReleased);
        }
        boolean holdProgramCounter = takeProgramCounterHold(signals, fetching, enabledNow);
        boolean condition = condition();
        store(signals, result, sum, fetching, holdProgramCounter);
        applyEffect(signals);
        advance(signals, fetching, condition);
    }

    /** At the start of something new: the wait, an interrupt or a fetch. Returns whether this cycle fetches. */
    private boolean chooseRow() {
        if (row != BEGIN) {
            return false;
        }
        if (mode != Sm83State.Mode.RUNNING) {
            row = Microcode.WAIT;
            boolean wakes = (requests & (mode == Sm83State.Mode.STOPPED ? BUTTONS_INTERRUPT : INTERRUPT_LINES)) != 0;
            mode = wakes ? Sm83State.Mode.RUNNING : mode;
            return false;
        }
        if (!prefixPage && interruptsEnabled && requests != 0) {
            row = Microcode.INTERRUPT;
            return false;
        }
        return true;
    }

    /**
     * The HALT bug, and a HALT right after EI with a request waiting: the fetch does not add one to PC. A JP HL read
     * that way still jumps.
     */
    private boolean takeProgramCounterHold(MicroRow signals, boolean fetching, boolean enabledNow) {
        boolean bug = fetching && haltBug;
        if (fetching) {
            haltBug = false;
        }
        return bug || enabledNow && requests != 0 && signals.get(MicroField.EFFECT) == MicroSignals.Effect.HALT;
    }

    private void advance(MicroRow signals, boolean fetching, boolean condition) {
        MicroSignals.Next next = (MicroSignals.Next) signals.get(MicroField.NEXT);
        if (fetching) {
            prefixPage = next == MicroSignals.Next.PREFIXED_FETCH;
        }
        row = switch (next) {
            case CONTINUE -> row + 1;
            case STAY -> row;
            case END, PREFIXED_FETCH -> BEGIN;
            case END_UNLESS_CONDITION -> condition ? row + 1 : BEGIN;
        };
    }

    /** NZ, Z, NC or C, in bits 4–3 of the opcode, with the flags before this cycle changes them. */
    private boolean condition() {
        int code = opcode >> 3 & 3;
        return Sm83Flags.isSet(flags, code < 2 ? Sm83Flags.ZERO : Sm83Flags.CARRY) == ((code & 1) == 1);
    }

    private int read(Sm83Bus bus, int address, boolean busReleased) {
        boolean inside = isInside(address, busReleased);
        int value = BYTE;
        if (inside) {
            value = highRam.at(address);
        } else if (!busReleased) {
            int answer = bus.read(address);
            value = answer == Sm83Bus.UNANSWERED ? BYTE : answer;
        }
        lastAccess = new Sm83Access(address, value, Sm83Access.Kind.READ, inside);
        return value;
    }

    private void write(Sm83Bus bus, int address, int value, boolean busReleased) {
        boolean inside = isInside(address, busReleased);
        if (inside) {
            highRam = highRam.with(address, value);
        } else if (!busReleased) {
            bus.write(address, value);
        }
        lastAccess = new Sm83Access(address, value, Sm83Access.Kind.WRITE, inside);
    }

    /** FF80–FFFE always, and IE at FFFF unless the bus is released: there it counts as the bus. */
    private static boolean isInside(int address, boolean busReleased) {
        return Sm83HighRam.covers(address)
                && !(busReleased && address == Sm83HighRam.INTERRUPT_ENABLE_ADDRESS);
    }

    private int base(MicroRow signals) {
        return switch ((MicroSignals.Base) signals.get(MicroField.BASE)) {
            case PROGRAM_COUNTER -> programCounter;
            case STACK_POINTER -> stackPointer;
            case LATCHES -> latches();
            case PAIR -> pair(signals);
            case HIGH_PAGE_LATCH -> HIGH_PAGE | latchLow;
            case HIGH_PAGE_C -> HIGH_PAGE | bytes[1];
        };
    }

    private int step(MicroRow signals) {
        return switch ((MicroSignals.Step) signals.get(MicroField.STEP)) {
            case ZERO -> 0;
            case PLUS_ONE -> 1;
            case MINUS_ONE -> -1;
            case OFFSET -> (byte) latchLow;
        };
    }

    private int address(MicroRow signals, int base, int sum) {
        return switch ((MicroSignals.Address) signals.get(MicroField.ADDRESS)) {
            case LAST -> lastAccess.address();
            case BASE -> base;
            case SUM -> sum;
        };
    }

    private int latches() {
        return latchHigh << 8 | latchLow;
    }

    private int registerPair(int code) {
        return bytes[2 * code] << 8 | bytes[2 * code + 1];
    }

    private int opcodePair() {
        return opcode >> 4 & 3;
    }

    private int pair(MicroRow signals) {
        return switch ((MicroSignals.PairSelect) signals.get(MicroField.PAIR_SELECT)) {
            case OPCODE -> opcodePair() == LAST_PAIR ? stackPointer : registerPair(opcodePair());
            case STACK -> opcodePair() == LAST_PAIR ? bytes[7] << 8 | flags : registerPair(opcodePair());
            case HL -> registerPair(2);
            case SP -> stackPointer;
        };
    }

    private int operandA(MicroRow signals) {
        return switch ((MicroSignals.OperandA) signals.get(MicroField.OPERAND_A)) {
            case ZERO -> 0;
            case ONES -> BYTE;
            case ACCUMULATOR -> bytes[7];
            case H -> bytes[4];
            case L -> bytes[5];
            case STACK_POINTER_LOW -> stackPointer & BYTE;
        };
    }

    private int operandB(MicroRow signals, int data) {
        return switch ((MicroSignals.OperandB) signals.get(MicroField.OPERAND_B)) {
            case DATA -> data;
            case LATCH -> latchLow;
            case REGISTER_LOW -> bytes[opcode & 7];
            case REGISTER_MIDDLE -> bytes[opcode >> 3 & 7];
            case ACCUMULATOR -> bytes[7];
            case PAIR_LOW -> pair(signals) & BYTE;
            case PAIR_HIGH -> pair(signals) >> 8;
            case PROGRAM_COUNTER_LOW -> programCounter & BYTE;
            case PROGRAM_COUNTER_HIGH -> programCounter >> 8;
            case DECIMAL_CORRECTION -> decimalCorrection();
        };
    }

    private boolean carryFlag() {
        return Sm83Flags.isSet(flags, Sm83Flags.CARRY);
    }

    private boolean subtractFlag() {
        return Sm83Flags.isSet(flags, Sm83Flags.SUBTRACT);
    }

    /** 06 for the low digit and 60 for the high one: by H and C, and after an addition also by the digits. */
    private int decimalCorrection() {
        int accumulator = bytes[7];
        boolean low = Sm83Flags.isSet(flags, Sm83Flags.HALF_CARRY) || !subtractFlag() && (accumulator & NIBBLE) > 9;
        boolean high = carryFlag() || !subtractFlag() && accumulator > 0x99;
        return (low ? 0x06 : 0) | (high ? 0x60 : 0);
    }

    private Result operate(MicroRow signals, int data) {
        int left = operandA(signals);
        int right = operandB(signals, data);
        return switch ((MicroSignals.Operation) signals.get(MicroField.OPERATION)) {
            case ADD -> add(left, right, false);
            case ADD_ONE -> add(left, right, true);
            case ADD_KEPT_CARRY -> add(left, right, keptCarry);
            case XOR -> new Result(left ^ right, false, false);
            case DECIMAL -> new Result((subtractFlag() ? subtract(left, right, false) : add(left, right, false))
                    .value(), false, right >= 0x60);
            case OPCODE -> operateByOpcode(left, right);
            case ROTATE -> rotate(right);
            case BITS -> changeBit(right);
        };
    }

    private static Result add(int left, int right, boolean carry) {
        int carryIn = carry ? 1 : 0;
        int total = left + right + carryIn;
        return new Result(total & BYTE, (left & NIBBLE) + (right & NIBBLE) + carryIn > NIBBLE, total > BYTE);
    }

    /** As the circuit does it: adding the inverted operand and the inverted borrow. */
    private static Result subtract(int left, int right, boolean borrow) {
        return add(left, right ^ BYTE, !borrow);
    }

    private Result operateByOpcode(int left, int right) {
        return switch (opcode >> 3 & 7) {
            case 0 -> add(left, right, false);
            case 1 -> add(left, right, carryFlag());
            case 2, COMPARE -> subtract(left, right, false);
            case 3 -> subtract(left, right, carryFlag());
            case 4 -> new Result(left & right, true, false);
            case 5 -> new Result(left ^ right, false, false);
            default -> new Result(left | right, false, false);
        };
    }

    private Result rotate(int value) {
        int carryIn = carryFlag() ? 1 : 0;
        int top = value >> 7;
        int bottom = value & 1;
        return switch (opcode >> 3 & 7) {
            case 0 -> new Result(value << 1 & BYTE | top, false, top == 1);
            case 1 -> new Result(value >> 1 | bottom << 7, false, bottom == 1);
            case 2 -> new Result(value << 1 & BYTE | carryIn, false, top == 1);
            case 3 -> new Result(value >> 1 | carryIn << 7, false, bottom == 1);
            case 4 -> new Result(value << 1 & BYTE, false, top == 1);
            case 5 -> new Result(value >> 1 | top << 7, false, bottom == 1);
            case 6 -> new Result(value << 4 & BYTE | value >> 4, false, false);
            default -> new Result(value >> 1, false, bottom == 1);
        };
    }

    private Result changeBit(int value) {
        int mask = 1 << (opcode >> 3 & 7);
        int changed = switch (opcode >> 6) {
            case 1 -> value & mask;
            case 2 -> value & ~mask;
            default -> value | mask;
        };
        return new Result(changed, false, false);
    }

    private void store(MicroRow signals, Result result, int sum, boolean fetching, boolean holdProgramCounter) {
        int pairHl = registerPair(2);
        int newFlags = newFlags(signals, result);
        storeProgramCounter(signals, sum, pairHl, fetching, holdProgramCounter);
        storePair(signals, result, sum);
        if (signals.get(MicroField.STACK_POINTER) == MicroSignals.StackPointer.SUM) {
            stackPointer = sum;
        }
        flags = popsFlags(signals) ? latchLow & Sm83Flags.ALL : newFlags;
        storeByte(signals, result.value());
        switch ((MicroSignals.LatchStore) signals.get(MicroField.LATCH_STORE)) {
            case LOW -> {
                latchLow = result.value();
                keptCarry = result.carry();
            }
            case HIGH -> latchHigh = result.value();
            case NONE -> { }
        }
    }

    private void storeProgramCounter(MicroRow signals, int sum, int pairHl, boolean fetching, boolean hold) {
        programCounter = switch ((MicroSignals.ProgramCounter) signals.get(MicroField.PROGRAM_COUNTER)) {
            case KEEP -> fetching && !hold ? sum : programCounter;
            case SUM -> sum;
            case LATCHES -> latches();
            case HL -> pairHl;
            case RESTART -> opcode & RESTART_MASK;
            case INTERRUPT -> FIRST_INTERRUPT_VECTOR + 8 * Integer.numberOfTrailingZeros(servedInterrupt);
        };
    }

    private boolean popsFlags(MicroRow signals) {
        return signals.get(MicroField.PAIR_STORE) == MicroSignals.PairStore.SELECTED
                && signals.get(MicroField.PAIR_SELECT) == MicroSignals.PairSelect.STACK
                && opcodePair() == LAST_PAIR;
    }

    private void storePair(MicroRow signals, Result result, int sum) {
        MicroSignals.Signal target = signals.get(MicroField.PAIR_STORE);
        if (target == MicroSignals.PairStore.NONE) {
            return;
        }
        int value = signals.get(MicroField.PAIR_SOURCE) == MicroSignals.PairSource.SUM ? sum
                : result.value() << 8 | latchLow;
        int code = target == MicroSignals.PairStore.HL ? 2 : opcodePair();
        if (popsFlags(signals)) {
            bytes[7] = value >> 8;
        } else if (code == LAST_PAIR) {
            stackPointer = value;
        } else {
            bytes[2 * code] = value >> 8;
            bytes[2 * code + 1] = value & BYTE;
        }
    }

    private void storeByte(MicroRow signals, int value) {
        switch ((MicroSignals.ByteStore) signals.get(MicroField.BYTE_STORE)) {
            case ACCUMULATOR -> bytes[7] = value;
            case ACCUMULATOR_UNLESS_COMPARE -> bytes[7] = (opcode >> 3 & 7) == COMPARE ? bytes[7] : value;
            case REGISTER_LOW -> bytes[opcode & 7] = value;
            case REGISTER_MIDDLE -> bytes[opcode >> 3 & 7] = value;
            case NONE -> { }
        }
    }

    private int newFlags(MicroRow signals, Result result) {
        boolean zero = switch ((MicroSignals.ZeroFlag) signals.get(MicroField.ZERO_FLAG)) {
            case KEEP -> Sm83Flags.isSet(flags, Sm83Flags.ZERO);
            case CLEAR -> false;
            case RESULT -> result.value() == 0;
        };
        int operation = opcode >> 3 & 7;
        boolean subtract = switch ((MicroSignals.SubtractFlag) signals.get(MicroField.SUBTRACT_FLAG)) {
            case KEEP -> subtractFlag();
            case CLEAR -> false;
            case SET -> true;
            case RESULT -> operation == 2 || operation == 3 || operation == COMPARE;
        };
        boolean halfCarry = switch ((MicroSignals.HalfCarryFlag) signals.get(MicroField.HALF_CARRY_FLAG)) {
            case KEEP -> Sm83Flags.isSet(flags, Sm83Flags.HALF_CARRY);
            case CLEAR -> false;
            case SET -> true;
            case RESULT -> result.carryFromBitThree() ^ subtract;
        };
        boolean borrows = signals.get(MicroField.SUBTRACT_FLAG) == MicroSignals.SubtractFlag.RESULT && subtract;
        boolean carry = switch ((MicroSignals.CarryFlag) signals.get(MicroField.CARRY_FLAG)) {
            case KEEP -> carryFlag();
            case SET -> true;
            case FLIP -> !carryFlag();
            case RESULT -> result.carry() ^ borrows;
        };
        return (zero ? Sm83Flags.ZERO : 0) | (subtract ? Sm83Flags.SUBTRACT : 0)
                | (halfCarry ? Sm83Flags.HALF_CARRY : 0) | (carry ? Sm83Flags.CARRY : 0);
    }

    private void applyEffect(MicroRow signals) {
        switch ((MicroSignals.Effect) signals.get(MicroField.EFFECT)) {
            case NONE -> { }
            case HALT -> halt();
            case STOP -> mode = Sm83State.Mode.STOPPED;
            case DISABLE_INTERRUPTS -> interruptsEnabled = false;
            case ENABLE_INTERRUPTS_LATER -> enableScheduled = true;
            case ENABLE_INTERRUPTS -> interruptsEnabled = true;
            case ACKNOWLEDGE -> {
                servedInterrupt = Integer.lowestOneBit(requests);
                interruptTaken = servedInterrupt;
                interruptsEnabled = false;
                enableScheduled = false;
            }
            case ILLEGAL -> mode = Sm83State.Mode.STOPPED_BY_PROBLEM;
        }
    }

    private void halt() {
        if (requests == 0) {
            mode = Sm83State.Mode.HALTED;
        } else if (!interruptsEnabled) {
            haltBug = true;
        }
    }
}
