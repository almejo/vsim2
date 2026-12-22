package cl.almejo.vsim.core.computer.sm83;

/** A test's registers before an instruction: a state between two instructions, with interrupts off. */
final class Sm83StartState {

    private int accumulator;
    private int flags;
    private int registerB;
    private int registerC;
    private int registerD;
    private int registerE;
    private int registerH;
    private int registerL;
    private int stackPointer;
    private int programCounter;
    private boolean interruptsEnabled;
    private Sm83HighRam highRam;

    static Sm83StartState at(int programCounter) {
        Sm83StartState state = new Sm83StartState();
        state.programCounter = programCounter;
        return state;
    }

    Sm83StartState a(int value) {
        accumulator = value;
        return this;
    }

    Sm83StartState f(int value) {
        flags = value;
        return this;
    }

    Sm83StartState bc(int value) {
        registerB = value >> 8;
        registerC = value & 0xFF;
        return this;
    }

    Sm83StartState de(int value) {
        registerD = value >> 8;
        registerE = value & 0xFF;
        return this;
    }

    Sm83StartState hl(int value) {
        registerH = value >> 8;
        registerL = value & 0xFF;
        return this;
    }

    Sm83StartState sp(int value) {
        stackPointer = value;
        return this;
    }

    Sm83StartState ime(boolean enabled) {
        interruptsEnabled = enabled;
        return this;
    }

    /** The high RAM the core starts with (it has one only when its options say so). */
    Sm83StartState highRam(Sm83HighRam contents) {
        highRam = contents;
        return this;
    }

    Sm83State build() {
        Sm83State.Progress progress = new Sm83State.Progress(false, false, -1, -1, 0, 0,
                Sm83Access.none(programCounter), 0);
        Sm83State.Registers registers = new Sm83State.Registers(accumulator, flags, registerB, registerC, registerD,
                registerE, registerH, registerL, stackPointer, programCounter);
        Sm83State.Instruction instruction = new Sm83State.Instruction(programCounter, 0, false, 0, 0);
        return new Sm83State(registers, interruptsEnabled, Sm83State.Mode.RUNNING, null, instruction, progress,
                highRam, Sm83State.NO_ADDRESS);
    }
}
