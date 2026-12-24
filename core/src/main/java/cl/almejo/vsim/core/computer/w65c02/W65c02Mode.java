package cl.almejo.vsim.core.computer.w65c02;

/** The addressing modes: where an instruction finds what it works on, and how many bytes it takes. */
public enum W65c02Mode {
    /** Nothing to address, or the stack: {@code INX}, {@code PHA}, {@code RTS}. */
    IMPLIED(1),
    /** The accumulator: {@code ASL A}. */
    ACCUMULATOR(1),
    /** The byte after the opcode: {@code LDA #$48}. */
    IMMEDIATE(2),
    /** An address in 0000–00FF: {@code LDA $10}. */
    ZERO_PAGE(2),
    /** Page zero plus X, staying in page zero: {@code LDA $10,X}. */
    ZERO_PAGE_X(2),
    /** Page zero plus Y, staying in page zero: {@code LDX $10,Y}. */
    ZERO_PAGE_Y(2),
    /** The address kept in page zero: {@code LDA ($10)}. */
    ZERO_PAGE_INDIRECT(2),
    /** The address kept in page zero at the operand plus X: {@code LDA ($10,X)}. */
    ZERO_PAGE_X_INDIRECT(2),
    /** The address kept in page zero, plus Y: {@code LDA ($10),Y}. */
    ZERO_PAGE_INDIRECT_Y(2),
    /** A whole address: {@code STA $6000}. */
    ABSOLUTE(3),
    /** A whole address plus X: {@code STA $6000,X}. */
    ABSOLUTE_X(3),
    /** A whole address plus Y: {@code STA $6000,Y}. */
    ABSOLUTE_Y(3),
    /** The address kept at a whole address: {@code JMP ($6000)}. */
    ABSOLUTE_INDIRECT(3),
    /** The address kept at a whole address plus X: {@code JMP ($6000,X)}. */
    ABSOLUTE_X_INDIRECT(3),
    /** From here, a signed byte away: {@code BNE $8010}. */
    RELATIVE(2),
    /** An address in page zero and a branch: {@code BBR3 $10,$8010}. */
    ZERO_PAGE_RELATIVE(3);

    private final int bytes;

    W65c02Mode(int bytes) {
        this.bytes = bytes;
    }

    /** How many bytes an instruction of this mode takes, with its opcode. */
    public int bytes() {
        return bytes;
    }
}
