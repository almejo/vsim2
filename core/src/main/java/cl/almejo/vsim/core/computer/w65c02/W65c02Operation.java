package cl.almejo.vsim.core.computer.w65c02;

/** What the instructions do, by their usual names, and how each one uses its operand. */
public enum W65c02Operation {
    ADC(Use.READ), AND(Use.READ), BIT(Use.READ), CMP(Use.READ), CPX(Use.READ), CPY(Use.READ), EOR(Use.READ),
    LDA(Use.READ), LDX(Use.READ), LDY(Use.READ), ORA(Use.READ), SBC(Use.READ),
    STA(Use.WRITE), STX(Use.WRITE), STY(Use.WRITE), STZ(Use.WRITE),
    ASL(Use.MODIFY), DEC(Use.MODIFY), INC(Use.MODIFY), LSR(Use.MODIFY), RMB(Use.MODIFY), ROL(Use.MODIFY),
    ROR(Use.MODIFY), SMB(Use.MODIFY), TRB(Use.MODIFY), TSB(Use.MODIFY),
    CLC(Use.INSIDE), CLD(Use.INSIDE), CLI(Use.INSIDE), CLV(Use.INSIDE), DEX(Use.INSIDE), DEY(Use.INSIDE),
    INX(Use.INSIDE), INY(Use.INSIDE), NOP(Use.INSIDE), SEC(Use.INSIDE), SED(Use.INSIDE), SEI(Use.INSIDE),
    TAX(Use.INSIDE), TAY(Use.INSIDE), TSX(Use.INSIDE), TXA(Use.INSIDE), TXS(Use.INSIDE), TYA(Use.INSIDE),
    PHA(Use.PUSH), PHP(Use.PUSH), PHX(Use.PUSH), PHY(Use.PUSH),
    PLA(Use.PULL), PLP(Use.PULL), PLX(Use.PULL), PLY(Use.PULL),
    BCC(Use.BRANCH), BCS(Use.BRANCH), BEQ(Use.BRANCH), BMI(Use.BRANCH), BNE(Use.BRANCH), BPL(Use.BRANCH),
    BRA(Use.BRANCH), BVC(Use.BRANCH), BVS(Use.BRANCH),
    BBR(Use.BIT_BRANCH), BBS(Use.BIT_BRANCH),
    BRK(Use.FLOW), JMP(Use.FLOW), JSR(Use.FLOW), RTI(Use.FLOW), RTS(Use.FLOW), STP(Use.FLOW), WAI(Use.FLOW),
    /** The opcodes the chip keeps for later: they do nothing, each with its own length and cycles. */
    RESERVED(Use.RESERVED);

    /** How an operation uses its operand, which decides the cycles after the address is known. */
    enum Use {
        /** Reads a byte and works with it. */
        READ,
        /** Writes a register. */
        WRITE,
        /** Reads a byte, changes it and writes it back; or changes the accumulator. */
        MODIFY,
        /** Works inside, in one cycle after the fetch. */
        INSIDE,
        PUSH,
        PULL,
        /** Jumps nearby if a flag says so. */
        BRANCH,
        /** Jumps nearby if a bit of page zero says so. */
        BIT_BRANCH,
        /** Jumps, returns and stops, each with its own cycles. */
        FLOW,
        RESERVED
    }

    private final Use use;

    W65c02Operation(Use use) {
        this.use = use;
    }

    /** Whether it has no operand and works on the stack: a push, a pull or a return. */
    public boolean usesOnlyTheStack() {
        return use == Use.PUSH || use == Use.PULL || this == RTS || this == RTI;
    }

    Use use() {
        return use;
    }

    /** Whether it is ADC or SBC, the two that work in decimal with D = 1. */
    boolean isDecimalWithFlag() {
        return this == ADC || this == SBC;
    }
}
